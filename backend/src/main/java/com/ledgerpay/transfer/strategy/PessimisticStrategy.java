package com.ledgerpay.transfer.strategy;

import com.ledgerpay.account.Account;
import com.ledgerpay.account.AccountRepository;
import com.ledgerpay.common.ApiException;
import org.springframework.stereotype.Component;

/**
 * SELECT ... FOR UPDATE on both rows. Writers queue up behind the lock, so there are no lost updates and
 * no retries for conflicts, at the cost of holding locks for the whole transaction.
 *
 * Deadlock avoidance: ALWAYS lock the lower account id first. A->B and B->A then take locks in the same
 * order, so a cycle of waiters cannot form.
 */
@Component
public class PessimisticStrategy implements BalanceStrategy {
    private final AccountRepository accounts;

    public PessimisticStrategy(AccountRepository accounts) {
        this.accounts = accounts;
    }

    @Override
    public String name() { return "pessimistic"; }

    @Override
    public Movement move(long fromId, long toId, long amount) {
        long first = Math.min(fromId, toId);
        long second = Math.max(fromId, toId);
        Account a1 = lock(first);
        Account a2 = lock(second);
        Account from = fromId == first ? a1 : a2;
        Account to = toId == first ? a1 : a2;

        if (!from.canDebit(amount)) {
            throw ApiException.unprocessable("INSUFFICIENT_FUNDS", "Insufficient funds");
        }
        from.debit(amount);   // dirty checking issues the UPDATEs at flush/commit
        to.credit(amount);
        return new Movement(from.getBalance(), to.getBalance());
    }

    private Account lock(long id) {
        return accounts.findByIdForUpdate(id)
                .orElseThrow(() -> ApiException.notFound("ACCOUNT_NOT_FOUND", "Account " + id + " not found"));
    }
}
