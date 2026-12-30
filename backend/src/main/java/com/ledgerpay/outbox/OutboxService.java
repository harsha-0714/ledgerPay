package com.ledgerpay.outbox;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OutboxService {
    private final OutboxRepository repo;
    private final ObjectMapper mapper;
    private final Clock clock;

    public OutboxService(OutboxRepository repo, ObjectMapper mapper, Clock clock) {
        this.repo = repo;
        this.mapper = mapper;
        this.clock = clock;
    }

    /**
     * Transactional outbox: the event row is written in the SAME transaction as the business change.
     * Either both commit or neither does. That removes the dual-write problem (DB commit succeeded but
     * the message send failed, or the other way round).
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(String aggregateType, String aggregateId, String eventType, Object payload) {
        try {
            repo.save(new OutboxEvent(UUID.randomUUID().toString(), aggregateType, aggregateId, eventType,
                    mapper.writeValueAsString(payload), clock.instant()));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot serialise outbox payload", e);
        }
    }
}
