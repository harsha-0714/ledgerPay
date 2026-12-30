package com.ledgerpay.integration;

import static org.junit.jupiter.api.Assertions.*;

import com.ledgerpay.ledger.AuditReport;
import com.ledgerpay.ledger.LedgerAuditService;
import com.ledgerpay.support.AbstractMySqlTest;
import com.ledgerpay.support.Actor;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;

@Tag("integration")
@SpringBootTest(properties = {"ledgerpay.transfer.strategy=pessimistic"})
class LedgerAuditTest extends AbstractMySqlTest {

    private static final String UPDATE_TRIGGER = "CREATE TRIGGER ledger_no_update BEFORE UPDATE ON ledger_entries "
            + "FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ledger_entries is append-only'";

    @Autowired LedgerAuditService audit;
    @Autowired JdbcTemplate jdbc;

    @Test
    void healthyBooksPass() {
        Actor a = newActor(10_000), b = newActor(0);
        transfers.transfer(a.userId(), key(), cmd(a, b, 2_500));
        AuditReport r = audit.verify();
        assertTrue(r.ok(), () -> r.violations().toString());
        assertTrue(r.entriesChecked() >= 4);
    }

    @Test
    void databaseRejectsEditsAndHashChainCatchesThemAnyway() {
        Actor a = newActor(10_000), b = newActor(0);
        transfers.transfer(a.userId(), key(), cmd(a, b, 2_500));
        assertTrue(audit.verify().ok());

        // Layer 1: the trigger refuses to modify history.
        assertThrows(DataAccessException.class,
                () -> jdbc.update("UPDATE ledger_entries SET amount = 1 WHERE account_id = ?", b.accountId()));

        // Layer 2: someone with DDL rights removes the trigger and rewrites an entry. The chain still notices.
        jdbc.execute("DROP TRIGGER ledger_no_update");
        try {
            jdbc.update("UPDATE ledger_entries SET amount = amount + 1 WHERE account_id = ? AND seq = 1", b.accountId());
            AuditReport r = audit.verify();
            assertFalse(r.ok());
            assertTrue(r.violations().stream().anyMatch(v -> v.contains("account " + b.accountId())), r.violations().toString());
        } finally {
            jdbc.update("UPDATE ledger_entries SET amount = amount - 1 WHERE account_id = ? AND seq = 1", b.accountId());
            jdbc.execute(UPDATE_TRIGGER);
        }
        assertTrue(audit.verify().ok(), "books should be healthy again after the tamper is reverted");
    }
}
