package com.ledgerpay.transfer;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ledgerpay.account.AccountRepository;
import com.ledgerpay.account.Treasury;
import com.ledgerpay.common.ApiException;
import com.ledgerpay.config.AppProperties;
import com.ledgerpay.idempotency.IdempotencyService;
import com.ledgerpay.ledger.Direction;
import com.ledgerpay.ledger.LedgerService;
import com.ledgerpay.outbox.OutboxService;
import com.ledgerpay.outbox.TransferCompletedEvent;
import com.ledgerpay.transfer.TransferDtos.TransferResponse;
import com.ledgerpay.transfer.strategy.BalanceStrategy;
import com.ledgerpay.transfer.strategy.Movement;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * ONE database transaction that does everything a transfer means:
 *   move balances -> insert transfer -> two ledger entries (debit + credit) -> outbox event -> complete idempotency key.
 * Any failure rolls back all of it.
 *
 * READ COMMITTED (not MySQL's default REPEATABLE READ): every statement sees the latest committed data,
 * so the "last ledger entry" read after we hold the row lock can never be a stale snapshot, and InnoDB
 * takes fewer gap locks, which means fewer deadlocks.
 */
@Service
public class TransferExecutor {
    private final BalanceStrategy strategy;
    private final AccountRepository accounts;
    private final TransferRepository transfers;
    private final LedgerService ledger;
    private final OutboxService outbox;
    private final IdempotencyService idempotency;
    private final ObjectMapper mapper;
    private final Clock clock;

    public TransferExecutor(List<BalanceStrategy> strategies, AppProperties props, AccountRepository accounts,
                            TransferRepository transfers, LedgerService ledger, OutboxService outbox,
                            IdempotencyService idempotency, ObjectMapper mapper, Clock clock) {
        String wanted = props.transfer().strategy();
        this.strategy = strategies.stream().filter(s -> s.name().equals(wanted)).findFirst()
                .orElseThrow(() -> new IllegalStateException(
                        "Unknown ledgerpay.transfer.strategy '" + wanted + "' (use pessimistic | optimistic | atomic)"));
        this.accounts = accounts;
        this.transfers = transfers;
        this.ledger = ledger;
        this.outbox = outbox;
        this.idempotency = idempotency;
        this.mapper = mapper;
        this.clock = clock;
    }

    public String strategyName() {
        return strategy.name();
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public TransferResponse execute(long userId, String idempotencyKey, TransferCommand cmd) {
        if (cmd.amount() <= 0) throw ApiException.badRequest("INVALID_AMOUNT", "Amount must be positive");
        if (cmd.fromAccountId() == cmd.toAccountId()) throw ApiException.badRequest("SAME_ACCOUNT", "Cannot transfer to the same account");
        if (cmd.toAccountId() == Treasury.ACCOUNT_ID) throw ApiException.badRequest("INVALID_DESTINATION", "Cannot transfer to the treasury");

        String fromCurrency = accounts.findCurrency(cmd.fromAccountId())
                .orElseThrow(() -> ApiException.notFound("ACCOUNT_NOT_FOUND", "Source account not found"));
        String toCurrency = accounts.findCurrency(cmd.toAccountId())
                .orElseThrow(() -> ApiException.notFound("ACCOUNT_NOT_FOUND", "Destination account not found"));
        if (!Objects.equals(fromCurrency, toCurrency)) {
            throw ApiException.badRequest("CURRENCY_MISMATCH", "Accounts use different currencies");
        }

        Movement movement = strategy.move(cmd.fromAccountId(), cmd.toAccountId(), cmd.amount());

        Instant now = clock.instant();
        Transfer transfer = transfers.save(new Transfer(cmd.fromAccountId(), cmd.toAccountId(), cmd.amount(),
                fromCurrency, cmd.reference(), "COMPLETED", now));

        long ms = now.toEpochMilli();
        ledger.append(cmd.fromAccountId(), transfer.getId(), Direction.DEBIT, cmd.amount(), movement.fromBalanceAfter(), ms);
        ledger.append(cmd.toAccountId(), transfer.getId(), Direction.CREDIT, cmd.amount(), movement.toBalanceAfter(), ms);

        outbox.record("transfer", String.valueOf(transfer.getId()), TransferCompletedEvent.TYPE,
                new TransferCompletedEvent(transfer.getId(), cmd.fromAccountId(), cmd.toAccountId(), cmd.amount(),
                        fromCurrency, cmd.reference(), now));

        TransferResponse response = TransferResponse.from(transfer);
        idempotency.complete(userId, idempotencyKey, 201, toJson(response));
        return response;
    }

    private String toJson(Object o) {
        try {
            return mapper.writeValueAsString(o);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }
}
