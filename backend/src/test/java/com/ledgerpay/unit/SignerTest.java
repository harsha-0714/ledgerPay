package com.ledgerpay.unit;

import static org.junit.jupiter.api.Assertions.*;

import com.ledgerpay.webhook.Signer;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;

class SignerTest {
    @Test
    void signatureCoversTimestampAndBody() {
        Instant now = Instant.ofEpochSecond(1_700_000_000L);
        Map<String, String> h = Signer.headers("whsec_x", "evt-1", "{\"a\":1}", 2, now);

        String expected = Signer.hmacHex("whsec_x", "1700000000.{\"a\":1}");
        assertEquals("t=1700000000,v1=" + expected, h.get("X-LedgerPay-Signature"));
        assertEquals("evt-1", h.get("X-LedgerPay-Event-Id"));
        assertEquals("2", h.get("X-LedgerPay-Delivery-Attempt"));

        String tampered = Signer.headers("whsec_x", "evt-1", "{\"a\":2}", 2, now).get("X-LedgerPay-Signature");
        assertNotEquals(h.get("X-LedgerPay-Signature"), tampered);
    }
}
