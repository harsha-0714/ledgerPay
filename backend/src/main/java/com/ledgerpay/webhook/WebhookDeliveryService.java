package com.ledgerpay.webhook;

import com.ledgerpay.common.ApiException;
import com.ledgerpay.config.AppProperties;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Short transactions around a slow network call. The pattern is "claim with a lease":
 *   1. claimDue()      lock due rows (SKIP LOCKED), push next_attempt_at out by a lease, commit
 *   2. (worker)        do the HTTP call with NO database transaction open
 *   3. record*()       write the outcome: DELIVERED, retry with backoff, or DEAD (dead-letter)
 * If the process dies during step 2 the lease expires and the delivery is simply picked up again.
 */
@Service
public class WebhookDeliveryService {
    static final int LEASE_SECONDS = 60;

    public record Job(long id, String eventId, String payload, int attempts, String url, String secret) {}

    public record DeliveryView(long id, long subscriptionId, String eventId, String status, int attempts,
                               Instant nextAttemptAt, String lastError) {}

    private final JdbcTemplate jdbc;
    private final AppProperties props;

    public WebhookDeliveryService(JdbcTemplate jdbc, AppProperties props) {
        this.jdbc = jdbc;
        this.props = props;
    }

    @Transactional
    public List<Job> claimDue() {
        List<Job> jobs = jdbc.query("""
                SELECT d.id, d.event_id, d.payload, d.attempts, s.url, s.secret
                FROM webhook_deliveries d JOIN webhook_subscriptions s ON s.id = d.subscription_id
                WHERE d.status = 'PENDING' AND s.active = TRUE AND d.next_attempt_at <= UTC_TIMESTAMP(6)
                ORDER BY d.next_attempt_at
                LIMIT ?
                FOR UPDATE OF d SKIP LOCKED""",
                (rs, i) -> new Job(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getInt(4),
                        rs.getString(5), rs.getString(6)),
                props.webhooks().batchSize());
        for (Job j : jobs) {
            jdbc.update("UPDATE webhook_deliveries SET next_attempt_at = DATE_ADD(UTC_TIMESTAMP(6), INTERVAL ? SECOND) WHERE id = ?",
                    LEASE_SECONDS, j.id());
        }
        return jobs;
    }

    @Transactional
    public void recordSuccess(long id) {
        jdbc.update("UPDATE webhook_deliveries SET status = 'DELIVERED', attempts = attempts + 1, "
                + "delivered_at = UTC_TIMESTAMP(6), last_error = NULL WHERE id = ?", id);
    }

    @Transactional
    public void recordFailure(long id, int attemptsBefore, String error) {
        int attempt = attemptsBefore + 1;
        String err = error == null ? "unknown error" : error.substring(0, Math.min(error.length(), 480));
        if (attempt >= props.webhooks().maxAttempts()) {
            jdbc.update("UPDATE webhook_deliveries SET status = 'DEAD', attempts = ?, last_error = ? WHERE id = ?",
                    attempt, err, id);
        } else {
            long delay = Backoff.delaySeconds(attempt, props.webhooks().baseBackoffSeconds(),
                    ThreadLocalRandom.current().nextDouble());
            jdbc.update("UPDATE webhook_deliveries SET attempts = ?, last_error = ?, "
                    + "next_attempt_at = DATE_ADD(UTC_TIMESTAMP(6), INTERVAL ? SECOND) WHERE id = ?",
                    attempt, err, delay, id);
        }
    }

    @Transactional(readOnly = true)
    public List<DeliveryView> listForUser(long userId, String status) {
        List<Object> args = new ArrayList<>();
        args.add(userId);
        String filter = "";
        if (status != null && !status.isBlank()) {
            filter = "AND d.status = ? ";
            args.add(status.toUpperCase());
        }
        return jdbc.query("SELECT d.id, d.subscription_id, d.event_id, d.status, d.attempts, d.next_attempt_at, d.last_error "
                        + "FROM webhook_deliveries d JOIN webhook_subscriptions s ON s.id = d.subscription_id "
                        + "WHERE s.user_id = ? " + filter + "ORDER BY d.id DESC LIMIT 50",
                (rs, i) -> new DeliveryView(rs.getLong(1), rs.getLong(2), rs.getString(3), rs.getString(4),
                        rs.getInt(5), rs.getObject(6, LocalDateTime.class).toInstant(ZoneOffset.UTC),
                        rs.getString(7)),
                args.toArray());
    }

    /** Re-queue a dead-lettered delivery (manual redrive). Scoped to the caller's own subscriptions. */
    @Transactional
    public void redrive(long userId, long deliveryId) {
        int n = jdbc.update("UPDATE webhook_deliveries d JOIN webhook_subscriptions s ON s.id = d.subscription_id "
                + "SET d.status = 'PENDING', d.attempts = 0, d.next_attempt_at = UTC_TIMESTAMP(6) "
                + "WHERE d.id = ? AND s.user_id = ? AND d.status = 'DEAD'", deliveryId, userId);
        if (n == 0) throw ApiException.notFound("DELIVERY_NOT_FOUND", "No dead-lettered delivery with that id");
    }
}
