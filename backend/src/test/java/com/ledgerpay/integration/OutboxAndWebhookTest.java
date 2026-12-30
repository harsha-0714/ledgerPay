package com.ledgerpay.integration;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import com.ledgerpay.outbox.OutboxRelay;
import com.ledgerpay.support.AbstractMySqlTest;
import com.ledgerpay.support.Actor;
import com.ledgerpay.webhook.WebhookDeliveryWorker;
import com.ledgerpay.webhook.WebhookHttpClient;
import com.ledgerpay.webhook.WebhookSubscription;
import com.ledgerpay.webhook.WebhookSubscriptionRepository;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.jdbc.core.JdbcTemplate;

@Tag("integration")
@SpringBootTest(properties = {"ledgerpay.transfer.strategy=pessimistic", "ledgerpay.webhooks.max-attempts=3",
        "ledgerpay.webhooks.base-backoff-seconds=1"})
class OutboxAndWebhookTest extends AbstractMySqlTest {

    @MockBean WebhookHttpClient client;
    @Autowired OutboxRelay relay;
    @Autowired WebhookDeliveryWorker worker;
    @Autowired WebhookSubscriptionRepository subs;
    @Autowired JdbcTemplate jdbc;

    private void drainOutbox() {
        while (relay.relayBatch() > 0) { /* keep going until nothing is NEW */ }
    }

    private long count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }

    private void makeDeliveriesDue() {
        jdbc.update("UPDATE webhook_deliveries SET next_attempt_at = UTC_TIMESTAMP(6) - INTERVAL 1 SECOND WHERE status = 'PENDING'");
    }

    @Test
    void relayCreatesNotificationsExactlyOnce() {
        Actor a = newActor(5_000), b = newActor(0);
        transfers.transfer(a.userId(), key(), cmd(a, b, 1_200));

        drainOutbox();
        assertEquals(1, count("SELECT COUNT(*) FROM notifications WHERE user_id = ?", b.userId()));   // received
        assertEquals(2, count("SELECT COUNT(*) FROM notifications WHERE user_id = ?", a.userId()));   // deposit + sent
        assertEquals(0, count("SELECT COUNT(*) FROM outbox_events WHERE status = 'NEW'"));

        // Re-run the relay and even force the same events back to NEW: consumers must not duplicate.
        jdbc.update("UPDATE outbox_events SET status = 'NEW', published_at = NULL");
        drainOutbox();
        assertEquals(1, count("SELECT COUNT(*) FROM notifications WHERE user_id = ?", b.userId()));
        assertEquals(2, count("SELECT COUNT(*) FROM notifications WHERE user_id = ?", a.userId()));
    }

    @Test
    void failingEndpointIsRetriedThenDeadLettered() throws Exception {
        when(client.post(anyString(), anyMap(), anyString())).thenReturn(500);
        Actor a = newActor(5_000), b = newActor(0);
        WebhookSubscription sub = subs.save(new WebhookSubscription(b.userId(), "https://hooks.example.test/x", "whsec_test", Instant.now()));
        transfers.transfer(a.userId(), key(), cmd(a, b, 700));
        drainOutbox();

        assertEquals(1, count("SELECT COUNT(*) FROM webhook_deliveries WHERE subscription_id = ?", sub.getId()));
        for (int round = 1; round <= 3; round++) {
            makeDeliveriesDue();
            worker.deliverDue();
        }
        Map<String, Object> row = jdbc.queryForMap(
                "SELECT status, attempts, last_error FROM webhook_deliveries WHERE subscription_id = ?", sub.getId());
        assertEquals("DEAD", row.get("status"));
        assertEquals(3, ((Number) row.get("attempts")).intValue());
        assertEquals("HTTP 500", row.get("last_error"));
    }

    @Test
    void healthyEndpointIsDeliveredOnce() throws Exception {
        when(client.post(anyString(), anyMap(), anyString())).thenReturn(204);
        Actor a = newActor(5_000), b = newActor(0);
        WebhookSubscription sub = subs.save(new WebhookSubscription(b.userId(), "https://hooks.example.test/ok", "whsec_test", Instant.now()));
        transfers.transfer(a.userId(), key(), cmd(a, b, 300));
        drainOutbox();

        makeDeliveriesDue();
        worker.deliverDue();
        worker.deliverDue();   // a second pass must find nothing left to send

        Map<String, Object> row = jdbc.queryForMap(
                "SELECT status, attempts FROM webhook_deliveries WHERE subscription_id = ?", sub.getId());
        assertEquals("DELIVERED", row.get("status"));
        assertEquals(1, ((Number) row.get("attempts")).intValue());
    }
}
