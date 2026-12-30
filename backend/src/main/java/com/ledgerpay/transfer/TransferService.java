package com.ledgerpay.transfer;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ledgerpay.account.Treasury;
import com.ledgerpay.common.ApiException;
import com.ledgerpay.common.Hashing;
import com.ledgerpay.config.AppProperties;
import com.ledgerpay.idempotency.IdempotencyService;
import com.ledgerpay.transfer.TransferDtos.TransferResponse;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.sql.SQLException;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Orchestrates one idempotent transfer. Deliberately NOT @Transactional: it needs several separate
 * transactions (claim the key, run the transfer, release the key on failure), and each retry must start
 * a brand-new transaction.
 */
@Service
public class TransferService {
    private final IdempotencyService idempotency;
    private final TransferExecutor executor;
    private final ObjectMapper mapper;
    private final MeterRegistry metrics;
    private final int maxAttempts;

    public TransferService(IdempotencyService idempotency, TransferExecutor executor, ObjectMapper mapper,
                           MeterRegistry metrics, AppProperties props) {
        this.idempotency = idempotency;
        this.executor = executor;
        this.mapper = mapper;
        this.metrics = metrics;
        this.maxAttempts = props.transfer().maxAttempts();
    }

    public IdempotentResult<TransferResponse> deposit(long userId, long accountId, String key, long amount) {
        return transfer(userId, key, new TransferCommand(Treasury.ACCOUNT_ID, accountId, amount, null, "deposit"));
    }

    public IdempotentResult<TransferResponse> transfer(long userId, String key, TransferCommand cmd) {
        String fingerprint = Hashing.sha256Hex(String.join("|", cmd.endpoint(),
                String.valueOf(cmd.fromAccountId()), String.valueOf(cmd.toAccountId()),
                String.valueOf(cmd.amount()), cmd.reference() == null ? "" : cmd.reference()));

        IdempotencyService.Claim claim = idempotency.claim(userId, key, fingerprint);
        if (!claim.acquired()) {
            return new IdempotentResult<>(readStored(claim.responseBody()), true);   // replay, no side effects
        }

        Timer.Sample sample = Timer.start(metrics);
        String outcome = "error";
        try {
            TransferResponse response = executeWithRetry(userId, key, cmd);
            outcome = "success";
            return new IdempotentResult<>(response, false);
        } catch (ApiException e) {
            outcome = e.code().toLowerCase(Locale.ROOT);
            idempotency.release(userId, key);   // definitive failure: let the client try again with this key
            throw e;
        } catch (RuntimeException e) {
            idempotency.release(userId, key);
            throw e;
        } finally {
            sample.stop(Timer.builder("ledgerpay.transfer.duration")
                    .tag("strategy", executor.strategyName()).tag("outcome", outcome).register(metrics));
        }
    }

    private TransferResponse executeWithRetry(long userId, String key, TransferCommand cmd) {
        for (int attempt = 1; ; attempt++) {
            try {
                return executor.execute(userId, key, cmd);
            } catch (RuntimeException e) {
                if (!isRetryable(e)) throw e;
                metrics.counter("ledgerpay.transfer.retries", "strategy", executor.strategyName()).increment();
                if (attempt >= maxAttempts) {
                    throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "TRANSFER_CONTENTION",
                            "Too much contention on these accounts; please retry");
                }
                backoff(attempt);
            }
        }
    }

    /**
     * Failures that mean "someone else got there first", not "your request is wrong":
     * deadlock / lock timeout, stale @Version, and a ledger (account_id, seq) unique-key collision.
     */
    static boolean isRetryable(Throwable t) {
        for (Throwable c = t; c != null; c = c.getCause()) {
            if (c instanceof PessimisticLockingFailureException
                    || c instanceof OptimisticLockingFailureException
                    || c instanceof DataIntegrityViolationException) {
                return true;
            }
            if (c instanceof SQLException s && (s.getErrorCode() == 1213 || s.getErrorCode() == 1205
                    || "40001".equals(s.getSQLState()))) {
                return true;
            }
        }
        return false;
    }

    /** Exponential backoff with full jitter, so colliding retries spread out instead of colliding again. */
    private static void backoff(int attempt) {
        long cap = Math.min(200L, 2L << Math.min(attempt, 6));
        try {
            Thread.sleep(ThreadLocalRandom.current().nextLong(1, cap + 1));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "INTERRUPTED", "Request interrupted");
        }
    }

    private TransferResponse readStored(String json) {
        try {
            return mapper.readValue(json, TransferResponse.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Stored idempotent response is unreadable", e);
        }
    }
}
