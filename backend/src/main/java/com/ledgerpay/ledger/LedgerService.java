package com.ledgerpay.ledger;

import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LedgerService {
    private final LedgerEntryRepository repo;

    public LedgerService(LedgerEntryRepository repo) {
        this.repo = repo;
    }

    /**
     * Appends the next entry to the account's chain. MANDATORY: it must run inside the transfer's
     * transaction, so the entry commits or rolls back together with the balance change.
     *
     * Safe because the caller already holds a row lock on the account (FOR UPDATE or a conditional UPDATE).
     * Under the optimistic strategy two writers may compute the same seq; UNIQUE(account_id, seq) rejects
     * the loser, which the retry loop re-runs.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public LedgerEntry append(long accountId, long transferId, Direction direction, long amount,
                              long balanceAfter, long createdAtMs) {
        Optional<LedgerEntry> last = repo.findTopByAccountIdOrderBySeqDesc(accountId);
        long seq = last.map(e -> e.getSeq() + 1).orElse(1L);
        String prev = last.map(LedgerEntry::getHash).orElse(LedgerHasher.GENESIS);
        String hash = LedgerHasher.hash(prev, accountId, seq, transferId, direction, amount, balanceAfter, createdAtMs);
        return repo.save(new LedgerEntry(accountId, seq, transferId, direction, amount, balanceAfter, prev, hash, createdAtMs));
    }
}
