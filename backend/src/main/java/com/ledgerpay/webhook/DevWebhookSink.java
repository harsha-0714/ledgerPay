package com.ledgerpay.webhook;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Local-only receiver so you can watch deliveries without external tooling.
 * POST /api/dev/webhook-sink?status=500 forces failures to exercise retries and the dead-letter queue.
 * Enabled only when ledgerpay.dev.webhook-sink=true.
 */
@RestController
@ConditionalOnProperty(prefix = "ledgerpay.dev", name = "webhook-sink", havingValue = "true")
public class DevWebhookSink {
    private static final Logger log = LoggerFactory.getLogger(DevWebhookSink.class);

    @PostMapping("/api/dev/webhook-sink")
    public ResponseEntity<String> sink(@RequestParam(defaultValue = "200") int status,
                                       @RequestHeader HttpHeaders headers, @RequestBody String body) {
        log.info("webhook-sink got event {} attempt {} -> replying {}",
                headers.getFirst("X-LedgerPay-Event-Id"), headers.getFirst("X-LedgerPay-Delivery-Attempt"), status);
        return ResponseEntity.status(status).body("received");
    }
}
