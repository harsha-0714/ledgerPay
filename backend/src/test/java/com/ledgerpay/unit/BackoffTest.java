package com.ledgerpay.unit;

import static org.junit.jupiter.api.Assertions.*;

import com.ledgerpay.webhook.Backoff;
import org.junit.jupiter.api.Test;

class BackoffTest {
    @Test
    void doublesEachAttempt() {
        assertEquals(5, Backoff.delaySeconds(1, 5, 0.5));
        assertEquals(10, Backoff.delaySeconds(2, 5, 0.5));
        assertEquals(20, Backoff.delaySeconds(3, 5, 0.5));
    }

    @Test
    void jitterStaysWithinTwentyPercent() {
        assertEquals(80, Backoff.delaySeconds(1, 100, 0.0));
        assertEquals(120, Backoff.delaySeconds(1, 100, 1.0));
    }

    @Test
    void isCappedAtOneHour() {
        assertEquals(3600, Backoff.delaySeconds(30, 5, 0.5));
    }
}
