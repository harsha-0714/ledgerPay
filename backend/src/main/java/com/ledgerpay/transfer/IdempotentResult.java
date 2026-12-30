package com.ledgerpay.transfer;

public record IdempotentResult<T>(T value, boolean replayed) {}
