package com.ledgerpay.transfer;

/** endpoint ("transfer" or "deposit") is part of the idempotency fingerprint. */
public record TransferCommand(long fromAccountId, long toAccountId, long amount, String reference, String endpoint) {}
