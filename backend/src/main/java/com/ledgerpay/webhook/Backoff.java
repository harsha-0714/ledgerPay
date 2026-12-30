package com.ledgerpay.webhook;

public final class Backoff {
    private static final long MAX_SECONDS = 3600;

    private Backoff() {}

    /**
     * base * 2^(attempt-1), capped at one hour, with +/-20% jitter so a batch of failures does not
     * retry in lockstep. random01 is injected so tests are deterministic.
     */
    public static long delaySeconds(int attempt, int baseSeconds, double random01) {
        long exp = (long) baseSeconds << Math.min(Math.max(attempt - 1, 0), 20);
        long capped = Math.min(exp, MAX_SECONDS);
        return Math.max(1, (long) (capped * (0.8 + 0.4 * random01)));
    }
}
