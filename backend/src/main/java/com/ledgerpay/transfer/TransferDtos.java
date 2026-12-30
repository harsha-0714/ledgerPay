package com.ledgerpay.transfer;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.Instant;

public final class TransferDtos {
    private TransferDtos() {}

    /** amount is in minor units (paise). Max single movement: INR 10,00,000.00. */
    public record TransferRequest(@NotNull Long toAccountId,
                                  @Positive @Max(100_000_000L) long amount,
                                  @Size(max = 140) String reference) {}

    public record DepositRequest(@Positive @Max(100_000_000L) long amount) {}

    public record TransferResponse(long id, long fromAccountId, long toAccountId, long amount, String currency,
                                   String reference, String status, Instant createdAt) {
        public static TransferResponse from(Transfer t) {
            return new TransferResponse(t.getId(), t.getFromAccountId(), t.getToAccountId(), t.getAmount(),
                    t.getCurrency(), t.getReference(), t.getStatus(), t.getCreatedAt());
        }
    }
}
