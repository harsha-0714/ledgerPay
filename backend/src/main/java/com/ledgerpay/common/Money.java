package com.ledgerpay.common;

public final class Money {
    private Money() {}

    /** Minor units (paise) to a display string, e.g. 12550 -> "INR 125.50". */
    public static String format(long minor) {
        return String.format("INR %d.%02d", minor / 100, Math.abs(minor % 100));
    }
}
