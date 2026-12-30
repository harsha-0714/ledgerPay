package com.ledgerpay.jobs;

import com.ledgerpay.config.AppProperties;
import com.ledgerpay.idempotency.IdempotencyService;
import com.ledgerpay.ledger.AuditReport;
import com.ledgerpay.ledger.LedgerAuditService;
import com.ledgerpay.outbox.OutboxRelay;
import com.ledgerpay.webhook.WebhookDeliveryWorker;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** All periodic work in one place. Each job swallows its own errors so one failure never kills the scheduler. */
@Component
public class BackgroundJobs {
    private static final Logger log = LoggerFactory.getLogger(BackgroundJobs.class);

    private final OutboxRelay relay;
    private final WebhookDeliveryWorker webhooks;
    private final LedgerAuditService audit;
    private final IdempotencyService idempotency;
    private final AppProperties props;

    public BackgroundJobs(OutboxRelay relay, WebhookDeliveryWorker webhooks, LedgerAuditService audit,
                          IdempotencyService idempotency, AppProperties props) {
        this.relay = relay;
        this.webhooks = webhooks;
        this.audit = audit;
        this.idempotency = idempotency;
        this.props = props;
    }

    @Scheduled(fixedDelayString = "${ledgerpay.outbox.poll-interval-ms}")
    void relayOutbox() {
        try {
            relay.relayBatch();
        } catch (RuntimeException e) {
            log.warn("outbox relay failed; will retry next tick", e);
        }
    }

    @Scheduled(fixedDelayString = "${ledgerpay.webhooks.poll-interval-ms}")
    void deliverWebhooks() {
        try {
            webhooks.deliverDue();
        } catch (RuntimeException e) {
            log.warn("webhook delivery pass failed; will retry next tick", e);
        }
    }

    @Scheduled(fixedDelayString = "${ledgerpay.audit.interval-ms}", initialDelayString = "${ledgerpay.audit.interval-ms}")
    void auditLedger() {
        try {
            AuditReport report = audit.verify();
            if (report.ok()) {
                log.info("ledger audit OK: {} accounts, {} entries", report.accountsChecked(), report.entriesChecked());
            } else {
                log.error("LEDGER AUDIT FAILED: {}", report.violations());
            }
        } catch (RuntimeException e) {
            log.error("ledger audit could not run", e);
        }
    }

    @Scheduled(fixedDelay = 600_000, initialDelay = 60_000)
    void sweepIdempotencyKeys() {
        try {
            int n = idempotency.cleanup(props.idempotency().staleAfterMinutes(), props.idempotency().ttlHours());
            if (n > 0) log.info("swept {} expired idempotency keys", n);
        } catch (RuntimeException e) {
            log.warn("idempotency sweep failed", e);
        }
    }
}
