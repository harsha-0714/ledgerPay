package com.ledgerpay.transfer.strategy;

import com.ledgerpay.account.Account;
import com.ledgerpay.account.AccountRepository;
import com.ledgerpay.common.ApiException;
import org.springframework.stereotype.Component;

/**
 * No locks while reading. The @Version column turns "someone changed this row since I read it" into an
 * exception (UPDATE ... WHERE id=? AND version=? touches 0 rows), and the orchestrator retries.
 * Excellent when conflicts are rare; degrades quickly on a hot account.
 */
@Component
public class OptimisticStrategy implements BalanceStrategy {
    private final AccountRepository accounts;

    public OptimisticStrategy(AccountRepository accounts) {
        this.accounts = accounts;
    }

    @Override
    public String name() { return "optimistic"; }

    @Override
    public Movement move(long fromId, long toId, long amount) {
        // Load in id order so the flush below writes rows in a consistent order (fewer deadlocks).
        Account a1 = load(Math.min(fromId, toId));
        Account a2 = load(Math.max(fromId, toId));
        Account from = fromId < toId ? a1 : a2;
        Account to = toId < fromId ? a1 : a2;

        if (!from.canDebit(amount)) {
            throw ApiException.unprocessable("INSUFFICIENT_FUNDS", "Insufficient funds");
        }
        from.debit(amount);
        to.credit(amount);
        accounts.flush();   // surface a version conflict now, inside our transaction, not at commit
        return new Movement(from.getBalance(), to.getBalance());
    }

    private Account load(long id) {
        return accounts.findById(id)
                .orElseThrow(() -> ApiException.notFound("ACCOUNT_NOT_FOUND", "Account " + id + " not found"));
    }
}
