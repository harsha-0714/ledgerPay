package com.ledgerpay.outbox;

import com.ledgerpay.config.AppProperties;
import java.time.Clock;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Polls NEW outbox rows and hands them to every consumer. Consumers' writes and the NEW -> PUBLISHED flip
 * share one transaction: a crash mid-batch rolls everything back and the batch is simply retried.
 * Ordering is NOT guaranteed across events (ids are assigned at insert, commits can interleave).
 */
@Service
public class OutboxRelay {
    private final OutboxRepository repo;
    private final List<OutboxConsumer> consumers;
    private final AppProperties props;
    private final Clock clock;

    public OutboxRelay(OutboxRepository repo, List<OutboxConsumer> consumers, AppProperties props, Clock clock) {
        this.repo = repo;
        this.consumers = consumers;
        this.props = props;
        this.clock = clock;
    }

    /** @return number of events processed in this batch */
    @Transactional
    public int relayBatch() {
        List<OutboxEvent> batch = repo.lockNextBatch(props.outbox().batchSize());
        for (OutboxEvent event : batch) {
            for (OutboxConsumer c : consumers) {
                c.handle(event);
            }
            event.markPublished(clock.instant());
        }
        return batch.size();
    }
}
