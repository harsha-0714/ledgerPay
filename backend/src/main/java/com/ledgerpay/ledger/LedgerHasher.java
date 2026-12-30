package com.ledgerpay.ledger;

import com.ledgerpay.common.Hashing;

/**
 * hash(n) = SHA-256(hash(n-1) | accountId | seq | transferId | direction | amount | balanceAfter | createdAtMs)
 * Changing any field of any past entry changes its hash, which breaks every later link in that account's chain.
 */
public final class LedgerHasher {
    public static final String GENESIS = "0".repeat(64);

    private LedgerHasher() {}

    public static String hash(String prevHash, long accountId, long seq, long transferId, Direction direction,
                              long amount, long balanceAfter, long createdAtMs) {
        return Hashing.sha256Hex(String.join("|", prevHash, String.valueOf(accountId), String.valueOf(seq),
                String.valueOf(transferId), direction.name(), String.valueOf(amount),
                String.valueOf(balanceAfter), String.valueOf(createdAtMs)));
    }
}
