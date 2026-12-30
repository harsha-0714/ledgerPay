package com.ledgerpay.outbox;

/**
 * Handles one outbox event. Delivery is at-least-once, so implementations MUST be idempotent
 * (unique constraints / INSERT IGNORE keyed by event id).
 */
public interface OutboxConsumer {
    void handle(OutboxEvent event);
}
