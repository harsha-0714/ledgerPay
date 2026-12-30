package com.ledgerpay.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Typed view of the "ledgerpay.*" block in application.yml. */
@ConfigurationProperties(prefix = "ledgerpay")
public record AppProperties(Jwt jwt, Transfer transfer, Idempotency idempotency, Audit audit,
                            Outbox outbox, Webhooks webhooks, Cors cors, Dev dev) {
    public record Jwt(String secret, int ttlMinutes) {}
    public record Transfer(String strategy, int maxAttempts) {}
    public record Idempotency(int staleAfterMinutes, int ttlHours) {}
    public record Audit(long intervalMs) {}
    public record Outbox(long pollIntervalMs, int batchSize) {}
    public record Webhooks(long pollIntervalMs, int batchSize, int maxAttempts, int baseBackoffSeconds,
                           int timeoutSeconds, boolean allowPrivateHosts) {}
    public record Cors(String allowedOrigins) {}
    public record Dev(boolean webhookSink) {}
}
