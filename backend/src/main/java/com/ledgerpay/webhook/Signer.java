package com.ledgerpay.webhook;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Receivers verify authenticity with: v1 == HMAC_SHA256(secret, t + "." + rawBody), and should reject old
 * timestamps (replay protection) and de-duplicate on X-LedgerPay-Event-Id (at-least-once delivery).
 */
public final class Signer {
    private Signer() {}

    public static Map<String, String> headers(String secret, String eventId, String body, int attempt, Instant now) {
        long t = now.getEpochSecond();
        Map<String, String> h = new LinkedHashMap<>();
        h.put("X-LedgerPay-Signature", "t=" + t + ",v1=" + hmacHex(secret, t + "." + body));
        h.put("X-LedgerPay-Event-Id", eventId);
        h.put("X-LedgerPay-Delivery-Attempt", String.valueOf(attempt));
        return h;
    }

    public static String hmacHex(String secret, String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC unavailable", e);
        }
    }
}
