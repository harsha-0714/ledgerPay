package com.ledgerpay.transfer.strategy;

/** Balances right after the move; the ledger records them as balance_after. */
public record Movement(long fromBalanceAfter, long toBalanceAfter) {}
