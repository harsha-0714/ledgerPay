package com.ledgerpay.ledger;

import io.micrometer.core.instrument.MeterRegistry;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** Recomputes the books from scratch and reports every way they fail to add up. */
@Service
public class LedgerAuditService {
    private static final int PAGE = 500;
    private static final int MAX_VIOLATIONS = 50;

    private final LedgerEntryRepository entries;
    private final JdbcTemplate jdbc;
    private final EntityManager em;
    private final Clock clock;
    private final AtomicInteger lastOk = new AtomicInteger(1);

    public LedgerAuditService(LedgerEntryRepository entries, JdbcTemplate jdbc, EntityManager em,
                              Clock clock, MeterRegistry metrics) {
        this.entries = entries;
        this.jdbc = jdbc;
        this.em = em;
        this.clock = clock;
        metrics.gauge("ledgerpay.audit.last_ok", lastOk);   // alert when this drops to 0
    }

    /**
     * REPEATABLE READ gives one consistent snapshot for the whole audit, so transfers committing while we
     * scan can't make healthy books look broken.
     */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public AuditReport verify() {
        List<String> violations = new ArrayList<>();
        long entryCount = 0;

        List<long[]> accounts = jdbc.query("SELECT id, balance FROM accounts ORDER BY id",
                (rs, i) -> new long[]{rs.getLong(1), rs.getLong(2)});
        for (long[] a : accounts) {
            entryCount += verifyChain(a[0], a[1], violations);
        }

        Long net = jdbc.queryForObject(
                "SELECT COALESCE(SUM(CASE direction WHEN 'CREDIT' THEN amount ELSE -amount END), 0) FROM ledger_entries",
                Long.class);
        if (net != null && net != 0) {
            add(violations, "debits and credits differ by " + net);
        }

        Long total = jdbc.queryForObject("SELECT COALESCE(SUM(balance), 0) FROM accounts", Long.class);
        if (total != null && total != 0) {
            add(violations, "sum of all account balances is " + total + " (expected 0)");
        }

        List<Long> broken = jdbc.queryForList("""
                SELECT t.id FROM transfers t
                LEFT JOIN ledger_entries d ON d.transfer_id = t.id AND d.direction = 'DEBIT'
                     AND d.account_id = t.from_account_id AND d.amount = t.amount
                LEFT JOIN ledger_entries c ON c.transfer_id = t.id AND c.direction = 'CREDIT'
                     AND c.account_id = t.to_account_id AND c.amount = t.amount
                WHERE d.id IS NULL OR c.id IS NULL
                LIMIT 20""", Long.class);
        broken.forEach(id -> add(violations, "transfer " + id + " lacks a matching debit and credit entry"));

        boolean ok = violations.isEmpty();
        lastOk.set(ok ? 1 : 0);
        return new AuditReport(ok, clock.instant(), accounts.size(), entryCount, List.copyOf(violations));
    }

    private long verifyChain(long accountId, long currentBalance, List<String> violations) {
        String prevHash = LedgerHasher.GENESIS;
        long expectedSeq = 1;
        long running = 0;          // every account starts at 0; all money arrives through the ledger
        long count = 0;
        long afterSeq = 0;

        while (true) {
            List<LedgerEntry> page = entries.findByAccountIdAndSeqGreaterThanOrderBySeqAsc(
                    accountId, afterSeq, PageRequest.of(0, PAGE));
            if (page.isEmpty()) break;
            for (LedgerEntry e : page) {
                String where = "account " + accountId + " seq " + e.getSeq();
                if (e.getSeq() != expectedSeq) add(violations, where + ": expected seq " + expectedSeq + " (gap or reorder)");
                if (!e.getPrevHash().equals(prevHash)) add(violations, where + ": prev_hash does not match previous entry");
                String recomputed = LedgerHasher.hash(e.getPrevHash(), accountId, e.getSeq(), e.getTransferId(),
                        e.getDirection(), e.getAmount(), e.getBalanceAfter(), e.getCreatedAtMs());
                if (!recomputed.equals(e.getHash())) add(violations, where + ": hash mismatch (entry was modified)");
                running += e.getDirection() == Direction.CREDIT ? e.getAmount() : -e.getAmount();
                if (running != e.getBalanceAfter()) add(violations, where + ": balance_after is " + e.getBalanceAfter() + " but entries sum to " + running);
                prevHash = e.getHash();
                expectedSeq = e.getSeq() + 1;
                afterSeq = e.getSeq();
                count++;
            }
            em.clear();   // keep memory flat on large ledgers
        }
        if (running != currentBalance) {
            add(violations, "account " + accountId + ": stored balance " + currentBalance + " but ledger sums to " + running);
        }
        return count;
    }

    private static void add(List<String> violations, String msg) {
        if (violations.size() < MAX_VIOLATIONS) violations.add(msg);
    }
}
