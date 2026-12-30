package com.ledgerpay.webhook;

import java.time.Clock;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Not transactional on purpose: no DB transaction may stay open across a network call. */
@Component
public class WebhookDeliveryWorker {
    private static final Logger log = LoggerFactory.getLogger(WebhookDeliveryWorker.class);

    private final WebhookDeliveryService service;
    private final WebhookHttpClient client;
    private final Clock clock;

    public WebhookDeliveryWorker(WebhookDeliveryService service, WebhookHttpClient client, Clock clock) {
        this.service = service;
        this.client = client;
        this.clock = clock;
    }

    public void deliverDue() {
        for (WebhookDeliveryService.Job job : service.claimDue()) {
            try {
                Map<String, String> headers = Signer.headers(job.secret(), job.eventId(), job.payload(),
                        job.attempts() + 1, clock.instant());
                int status = client.post(job.url(), headers, job.payload());
                if (status >= 200 && status < 300) {
                    service.recordSuccess(job.id());
                } else {
                    service.recordFailure(job.id(), job.attempts(), "HTTP " + status);
                }
            } catch (Exception e) {
                log.debug("webhook delivery {} failed: {}", job.id(), e.toString());
                service.recordFailure(job.id(), job.attempts(), e.getClass().getSimpleName() + ": " + e.getMessage());
            }
        }
    }
}
