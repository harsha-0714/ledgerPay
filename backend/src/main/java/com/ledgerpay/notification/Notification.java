package com.ledgerpay.notification;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "notifications")
public class Notification {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;
    @Column(name = "event_id", nullable = false, updatable = false, length = 36)
    private String eventId;
    @Column(nullable = false, updatable = false, length = 40)
    private String type;
    @Column(nullable = false, updatable = false)
    private String message;
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Notification() {}

    public Notification(Long userId, String eventId, String type, String message, Instant createdAt) {
        this.userId = userId;
        this.eventId = eventId;
        this.type = type;
        this.message = message;
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public String getType() { return type; }
    public String getMessage() { return message; }
    public Instant getCreatedAt() { return createdAt; }
}
