package com.ledgerpay.outbox;

import java.time.Instant;

public record TransferCompletedEvent(long transferId, long fromAccountId, long toAccountId, long amount,
                                     String currency, String reference, Instant occurredAt) {
    public static final String TYPE = "transfer.completed";
}
