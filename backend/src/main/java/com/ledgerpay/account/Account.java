package com.ledgerpay.account;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "accounts")
public class Account {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;
    @Column(nullable = false, length = 3)
    private String currency;
    @Column(nullable = false)
    private long balance;                       // minor units (paise)
    @Column(name = "allow_negative", nullable = false, updatable = false)
    private boolean allowNegative;
    @Version
    private long version;                       // used by the optimistic strategy
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Account() {}

    public Account(Long userId, String currency, boolean allowNegative, Instant createdAt) {
        this.userId = userId;
        this.currency = currency;
        this.allowNegative = allowNegative;
        this.createdAt = createdAt;
    }

    public boolean canDebit(long amount) { return allowNegative || balance >= amount; }
    public void debit(long amount) { balance -= amount; }
    public void credit(long amount) { balance += amount; }

    public Long getId() { return id; }
    public Long getUserId() { return userId; }
    public String getCurrency() { return currency; }
    public long getBalance() { return balance; }
}
