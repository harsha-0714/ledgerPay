package com.ledgerpay.idempotency;

import com.ledgerpay.common.ApiException;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Lifecycle of one Idempotency-Key:
 *   claim()    own transaction  -> row INSERTed as IN_PROGRESS and committed immediately (visible to duplicates)
 *   complete() transfer's tx    -> row flips to COMPLETED + stored response, atomically with the money movement
 *   release()  own transaction  -> if the transfer failed, delete the claim so the client may retry
 */
@Service
public class IdempotencyService {

    public record Claim(boolean acquired, String responseBody) {}

    private final IdempotencyRepository repo;

    public IdempotencyService(IdempotencyRepository repo) {
        this.repo = repo;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED)
    public Claim claim(long userId, String key, String requestHash) {
        for (int attempt = 0; attempt < 3; attempt++) {
            if (repo.insertIfAbsent(userId, key, requestHash) == 1) {
                return new Claim(true, null);
            }
            Optional<IdempotencyKey> existing = repo.findByUserIdAndKeyValue(userId, key);
            if (existing.isEmpty()) {
                continue;   // owner released it between our insert and our read: try to claim again
            }
            IdempotencyKey k = existing.get();
            if (!k.getRequestHash().equals(requestHash)) {
                throw ApiException.unprocessable("IDEMPOTENCY_KEY_REUSED",
                        "This Idempotency-Key was already used with a different request");
            }
            if (IdempotencyKey.COMPLETED.equals(k.getStatus())) {
                return new Claim(false, k.getResponseBody());
            }
            throw ApiException.conflict("REQUEST_IN_PROGRESS",
                    "A request with this Idempotency-Key is still being processed; retry shortly");
        }
        throw ApiException.conflict("REQUEST_IN_PROGRESS", "Could not claim Idempotency-Key; retry shortly");
    }

    /** MANDATORY: joins the transfer transaction, so "transfer happened" and "key completed" commit as one. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void complete(long userId, String key, int status, String body) {
        if (repo.markCompleted(userId, key, status, body) != 1) {
            throw new IllegalStateException("Idempotency record missing for key");
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void release(long userId, String key) {
        repo.deleteInProgress(userId, key);
    }

    @Transactional
    public int cleanup(int staleMinutes, int ttlHours) {
        return repo.deleteExpired(staleMinutes, ttlHours);
    }
}
