package com.ledgerpay.idempotency;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface IdempotencyRepository extends JpaRepository<IdempotencyKey, Long> {

    /**
     * INSERT IGNORE turns "duplicate key" into "0 rows affected" instead of an exception, so a lost race
     * does not poison the surrounding transaction. 1 = we own the key, 0 = someone else does.
     */
    @Modifying
    @Query(value = "INSERT IGNORE INTO idempotency_keys (user_id, key_value, request_hash, status, created_at) "
            + "VALUES (:userId, :key, :hash, 'IN_PROGRESS', UTC_TIMESTAMP(6))", nativeQuery = true)
    int insertIfAbsent(@Param("userId") long userId, @Param("key") String key, @Param("hash") String hash);

    Optional<IdempotencyKey> findByUserIdAndKeyValue(Long userId, String keyValue);

    @Modifying(flushAutomatically = true)
    @Query("update IdempotencyKey k set k.status = 'COMPLETED', k.responseStatus = :status, k.responseBody = :body "
            + "where k.userId = :userId and k.keyValue = :key")
    int markCompleted(@Param("userId") long userId, @Param("key") String key,
                      @Param("status") int status, @Param("body") String body);

    @Modifying
    @Query("delete from IdempotencyKey k where k.userId = :userId and k.keyValue = :key and k.status = 'IN_PROGRESS'")
    int deleteInProgress(@Param("userId") long userId, @Param("key") String key);

    @Modifying
    @Query(value = "DELETE FROM idempotency_keys WHERE "
            + "(status = 'IN_PROGRESS' AND created_at < UTC_TIMESTAMP(6) - INTERVAL :staleMinutes MINUTE) OR "
            + "(status = 'COMPLETED' AND created_at < UTC_TIMESTAMP(6) - INTERVAL :ttlHours HOUR)", nativeQuery = true)
    int deleteExpired(@Param("staleMinutes") int staleMinutes, @Param("ttlHours") int ttlHours);
}
