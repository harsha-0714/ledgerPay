package com.ledgerpay.unit;

import static org.junit.jupiter.api.Assertions.*;

import com.ledgerpay.ledger.Direction;
import com.ledgerpay.ledger.LedgerHasher;
import org.junit.jupiter.api.Test;

class LedgerHasherTest {
    private static final String G = LedgerHasher.GENESIS;

    @Test
    void isDeterministic() {
        String h1 = LedgerHasher.hash(G, 1, 1, 7, Direction.DEBIT, 500, 9_500, 1_700_000_000_000L);
        String h2 = LedgerHasher.hash(G, 1, 1, 7, Direction.DEBIT, 500, 9_500, 1_700_000_000_000L);
        assertEquals(h1, h2);
        assertEquals(64, h1.length());
    }

    @Test
    void changingAnyFieldChangesTheHash() {
        String base = LedgerHasher.hash(G, 1, 1, 7, Direction.DEBIT, 500, 9_500, 1000L);
        assertNotEquals(base, LedgerHasher.hash("1".repeat(64), 1, 1, 7, Direction.DEBIT, 500, 9_500, 1000L));
        assertNotEquals(base, LedgerHasher.hash(G, 2, 1, 7, Direction.DEBIT, 500, 9_500, 1000L));
        assertNotEquals(base, LedgerHasher.hash(G, 1, 2, 7, Direction.DEBIT, 500, 9_500, 1000L));
        assertNotEquals(base, LedgerHasher.hash(G, 1, 1, 8, Direction.DEBIT, 500, 9_500, 1000L));
        assertNotEquals(base, LedgerHasher.hash(G, 1, 1, 7, Direction.CREDIT, 500, 9_500, 1000L));
        assertNotEquals(base, LedgerHasher.hash(G, 1, 1, 7, Direction.DEBIT, 501, 9_500, 1000L));
        assertNotEquals(base, LedgerHasher.hash(G, 1, 1, 7, Direction.DEBIT, 500, 9_499, 1000L));
        assertNotEquals(base, LedgerHasher.hash(G, 1, 1, 7, Direction.DEBIT, 500, 9_500, 1001L));
    }
}
