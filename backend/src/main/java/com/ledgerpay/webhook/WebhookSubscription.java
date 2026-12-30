package com.ledgerpay.webhook;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "webhook_subscriptions")
public class WebhookSubscription {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;
    @Column(nullable = false, updatable = false, length = 500)
    private String url;
    @Column(nullable = false, updatable = false, length = 80)
    private String secret;
    @Column(nullable = false)
    private boolean active = true;
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected WebhookSubscription() {}

    public WebhookSubscription(Long userId, String url, String secret, Instant createdAt) {
        this.userId = userId;
        this.url = url;
        this.secret = secret;
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public Long getUserId() { return userId; }
    public String getUrl() { return url; }
    public boolean isActive() { return active; }
    public Instant getCreatedAt() { return createdAt; }
}
