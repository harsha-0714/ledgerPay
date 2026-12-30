package com.ledgerpay.outbox;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OutboxRepository extends JpaRepository<OutboxEvent, Long> {

    /**
     * SKIP LOCKED: several app instances can run the relay at once; each grabs a different batch
     * instead of blocking on, or double-processing, the same rows.
     */
    @Query(value = "SELECT * FROM outbox_events WHERE status = 'NEW' ORDER BY id LIMIT :limit FOR UPDATE SKIP LOCKED",
            nativeQuery = true)
    List<OutboxEvent> lockNextBatch(@Param("limit") int limit);
}
