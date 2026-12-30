package com.ledgerpay.webhook;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.ledgerpay.common.ApiException;
import com.ledgerpay.config.AppProperties;
import com.ledgerpay.security.AuthPrincipal;
import com.ledgerpay.webhook.WebhookDeliveryService.DeliveryView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/webhooks")
public class WebhookController {
    private static final int MAX_PER_USER = 5;
    private static final SecureRandom RANDOM = new SecureRandom();

    public record CreateRequest(@NotBlank @Size(max = 500) String url) {}

    /** secret is only ever included in the create response. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record WebhookView(long id, String url, boolean active, Instant createdAt, String secret) {}

    private final WebhookSubscriptionRepository subs;
    private final WebhookDeliveryService deliveries;
    private final AppProperties props;
    private final Clock clock;

    public WebhookController(WebhookSubscriptionRepository subs, WebhookDeliveryService deliveries,
                             AppProperties props, Clock clock) {
        this.subs = subs;
        this.deliveries = deliveries;
        this.props = props;
        this.clock = clock;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public WebhookView create(@AuthenticationPrincipal AuthPrincipal me, @Valid @RequestBody CreateRequest req) {
        String url = req.url().trim();
        try {
            UrlValidator.validate(url, props.webhooks().allowPrivateHosts());
        } catch (IllegalArgumentException e) {
            throw ApiException.badRequest("INVALID_URL", e.getMessage());
        }
        if (subs.countByUserId(me.userId()) >= MAX_PER_USER) {
            throw ApiException.unprocessable("WEBHOOK_LIMIT", "At most " + MAX_PER_USER + " webhooks per user");
        }
        byte[] raw = new byte[32];
        RANDOM.nextBytes(raw);
        String secret = "whsec_" + Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        WebhookSubscription s = subs.save(new WebhookSubscription(me.userId(), url, secret, clock.instant()));
        return new WebhookView(s.getId(), s.getUrl(), s.isActive(), s.getCreatedAt(), secret);
    }

    @GetMapping
    public List<WebhookView> list(@AuthenticationPrincipal AuthPrincipal me) {
        return subs.findByUserIdOrderByIdDesc(me.userId()).stream()
                .map(s -> new WebhookView(s.getId(), s.getUrl(), s.isActive(), s.getCreatedAt(), null)).toList();
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal AuthPrincipal me, @PathVariable long id) {
        WebhookSubscription s = subs.findById(id)
                .filter(x -> x.getUserId().equals(me.userId()))
                .orElseThrow(() -> ApiException.notFound("WEBHOOK_NOT_FOUND", "Webhook not found"));
        subs.delete(s);
    }

    @GetMapping("/deliveries")
    public List<DeliveryView> deliveries(@AuthenticationPrincipal AuthPrincipal me,
                                         @RequestParam(required = false) String status) {
        return deliveries.listForUser(me.userId(), status);
    }

    @PostMapping("/deliveries/{id}/redrive")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void redrive(@AuthenticationPrincipal AuthPrincipal me, @PathVariable long id) {
        deliveries.redrive(me.userId(), id);
    }
}
