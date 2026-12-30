package com.ledgerpay.webhook;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ledgerpay.account.AccountRepository;
import com.ledgerpay.account.Treasury;
import com.ledgerpay.outbox.OutboxConsumer;
import com.ledgerpay.outbox.OutboxEvent;
import java.util.LinkedHashSet;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** For each party to a transfer, queue one delivery per active webhook subscription. */
@Component
public class WebhookFanoutConsumer implements OutboxConsumer {
    private final ObjectMapper mapper;
    private final AccountRepository accounts;
    private final WebhookSubscriptionRepository subscriptions;
    private final JdbcTemplate jdbc;

    public WebhookFanoutConsumer(ObjectMapper mapper, AccountRepository accounts,
                                 WebhookSubscriptionRepository subscriptions, JdbcTemplate jdbc) {
        this.mapper = mapper;
        this.accounts = accounts;
        this.subscriptions = subscriptions;
        this.jdbc = jdbc;
    }

    @Override
    public void handle(OutboxEvent event) {
        try {
            JsonNode data = mapper.readTree(event.getPayload());
            Set<Long> users = new LinkedHashSet<>();
            accounts.findUserId(data.get("fromAccountId").asLong()).ifPresent(users::add);
            accounts.findUserId(data.get("toAccountId").asLong()).ifPresent(users::add);
            users.remove(Treasury.USER_ID);
            if (users.isEmpty()) return;

            ObjectNode envelope = mapper.createObjectNode();
            envelope.put("id", event.getEventId());
            envelope.put("type", event.getEventType());
            envelope.set("data", data);
            String body = mapper.writeValueAsString(envelope);

            for (long userId : users) {
                for (WebhookSubscription sub : subscriptions.findByUserIdAndActiveTrue(userId)) {
                    // INSERT IGNORE + UNIQUE(subscription_id, event_id): re-processing the event is harmless.
                    jdbc.update("INSERT IGNORE INTO webhook_deliveries "
                            + "(subscription_id, event_id, payload, status, attempts, next_attempt_at, created_at) "
                            + "VALUES (?, ?, ?, 'PENDING', 0, UTC_TIMESTAMP(6), UTC_TIMESTAMP(6))",
                            sub.getId(), event.getEventId(), body);
                }
            }
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Bad outbox payload for event " + event.getEventId(), e);
        }
    }
}
