package com.ledgerpay.transfer.strategy;

import com.ledgerpay.account.AccountRepository;
import com.ledgerpay.common.ApiException;
import org.springframework.stereotype.Component;

/**
 * No explicit lock and no read-modify-write in Java: the guard lives in the SQL itself
 * (UPDATE ... SET balance = balance - ? WHERE balance >= ?). InnoDB takes the row lock only for the
 * duration of that statement's transaction and the check-and-write is indivisible.
 * Shortest critical section of the three. Updates are issued in id order to avoid deadlocks.
 */
@Component
public class AtomicUpdateStrategy implements BalanceStrategy {
    private final AccountRepository accounts;

    public AtomicUpdateStrategy(AccountRepository accounts) {
        this.accounts = accounts;
    }

    @Override
    public String name() { return "atomic"; }

    @Override
    public Movement move(long fromId, long toId, long amount) {
        if (fromId < toId) {
            debit(fromId, amount);
            credit(toId, amount);
        } else {
            credit(toId, amount);
            debit(fromId, amount);
        }
        return new Movement(accounts.findBalance(fromId), accounts.findBalance(toId));
    }

    private void debit(long id, long amount) {
        if (accounts.debitIfSufficient(id, amount) == 0) {
            throw ApiException.unprocessable("INSUFFICIENT_FUNDS", "Insufficient funds");
        }
    }

    private void credit(long id, long amount) {
        if (accounts.credit(id, amount) == 0) {
            throw ApiException.notFound("ACCOUNT_NOT_FOUND", "Account " + id + " not found");
        }
    }
}
