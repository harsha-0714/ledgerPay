package com.ledgerpay.transfer;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "transfers")
public class Transfer {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "from_account_id", nullable = false, updatable = false)
    private Long fromAccountId;
    @Column(name = "to_account_id", nullable = false, updatable = false)
    private Long toAccountId;
    @Column(nullable = false, updatable = false)
    private long amount;
    @Column(nullable = false, updatable = false, length = 3)
    private String currency;
    @Column(length = 140, updatable = false)
    private String reference;
    @Column(nullable = false, length = 16)
    private String status;
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Transfer() {}

    public Transfer(Long fromAccountId, Long toAccountId, long amount, String currency, String reference,
                    String status, Instant createdAt) {
        this.fromAccountId = fromAccountId;
        this.toAccountId = toAccountId;
        this.amount = amount;
        this.currency = currency;
        this.reference = reference;
        this.status = status;
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public Long getFromAccountId() { return fromAccountId; }
    public Long getToAccountId() { return toAccountId; }
    public long getAmount() { return amount; }
    public String getCurrency() { return currency; }
    public String getReference() { return reference; }
    public String getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
}
