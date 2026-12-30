package com.ledgerpay.transfer.strategy;

/**
 * How two account balances are changed safely under concurrency. Runs inside the executor's transaction
 * (READ COMMITTED). Three interchangeable implementations let you benchmark the trade-offs.
 */
public interface BalanceStrategy {
    String name();

    /** @throws com.ledgerpay.common.ApiException INSUFFICIENT_FUNDS / ACCOUNT_NOT_FOUND */
    Movement move(long fromId, long toId, long amount);
}
