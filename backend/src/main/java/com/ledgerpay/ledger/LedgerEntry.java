package com.ledgerpay.ledger;

import jakarta.persistence.*;

/** Immutable once written (DB triggers reject UPDATE/DELETE; the hash chain detects anything sneakier). */
@Entity
@Table(name = "ledger_entries")
public class LedgerEntry {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "account_id", nullable = false, updatable = false)
    private Long accountId;
    @Column(nullable = false, updatable = false)
    private long seq;
    @Column(name = "transfer_id", nullable = false, updatable = false)
    private Long transferId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 6)
    private Direction direction;
    @Column(nullable = false, updatable = false)
    private long amount;
    @Column(name = "balance_after", nullable = false, updatable = false)
    private long balanceAfter;
    @Column(name = "prev_hash", nullable = false, updatable = false, length = 64)
    private String prevHash;
    @Column(nullable = false, updatable = false, length = 64)
    private String hash;
    @Column(name = "created_at_ms", nullable = false, updatable = false)
    private long createdAtMs;

    protected LedgerEntry() {}

    public LedgerEntry(Long accountId, long seq, Long transferId, Direction direction, long amount,
                       long balanceAfter, String prevHash, String hash, long createdAtMs) {
        this.accountId = accountId;
        this.seq = seq;
        this.transferId = transferId;
        this.direction = direction;
        this.amount = amount;
        this.balanceAfter = balanceAfter;
        this.prevHash = prevHash;
        this.hash = hash;
        this.createdAtMs = createdAtMs;
    }

    public Long getId() { return id; }
    public Long getAccountId() { return accountId; }
    public long getSeq() { return seq; }
    public Long getTransferId() { return transferId; }
    public Direction getDirection() { return direction; }
    public long getAmount() { return amount; }
    public long getBalanceAfter() { return balanceAfter; }
    public String getPrevHash() { return prevHash; }
    public String getHash() { return hash; }
    public long getCreatedAtMs() { return createdAtMs; }
}
