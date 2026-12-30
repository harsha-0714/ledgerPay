package com.ledgerpay.outbox;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ledgerpay.account.AccountRepository;
import com.ledgerpay.account.Treasury;
import com.ledgerpay.common.Money;
import com.ledgerpay.notification.Notification;
import com.ledgerpay.notification.NotificationRepository;
import java.time.Clock;
import org.springframework.stereotype.Component;

/** Turns transfer events into in-app notifications. Idempotent: one row per (user, event). */
@Component
public class NotificationConsumer implements OutboxConsumer {
    private final ObjectMapper mapper;
    private final AccountRepository accounts;
    private final NotificationRepository notifications;
    private final Clock clock;

    public NotificationConsumer(ObjectMapper mapper, AccountRepository accounts,
                                NotificationRepository notifications, Clock clock) {
        this.mapper = mapper;
        this.accounts = accounts;
        this.notifications = notifications;
        this.clock = clock;
    }

    @Override
    public void handle(OutboxEvent event) {
        if (!TransferCompletedEvent.TYPE.equals(event.getEventType())) return;
        TransferCompletedEvent e = read(event);
        boolean deposit = e.fromAccountId() == Treasury.ACCOUNT_ID;
        Long sender = accounts.findUserId(e.fromAccountId()).orElse(null);
        Long receiver = accounts.findUserId(e.toAccountId()).orElse(null);

        if (sender != null && sender != Treasury.USER_ID) {
            notify(sender, event, "transfer.sent",
                    "You sent " + Money.format(e.amount()) + " to account " + e.toAccountId());
        }
        if (receiver != null) {
            notify(receiver, event, deposit ? "deposit.credited" : "transfer.received",
                    deposit ? Money.format(e.amount()) + " was added to your wallet"
                            : "You received " + Money.format(e.amount()) + " from account " + e.fromAccountId());
        }
    }

    private void notify(long userId, OutboxEvent event, String type, String message) {
        if (!notifications.existsByUserIdAndEventId(userId, event.getEventId())) {
            notifications.save(new Notification(userId, event.getEventId(), type, message, clock.instant()));
        }
    }

    private TransferCompletedEvent read(OutboxEvent event) {
        try {
            return mapper.readValue(event.getPayload(), TransferCompletedEvent.class);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Bad outbox payload for event " + event.getEventId(), ex);
        }
    }
}
