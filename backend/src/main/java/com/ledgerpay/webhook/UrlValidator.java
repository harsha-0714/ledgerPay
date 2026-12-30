package com.ledgerpay.webhook;

import java.net.InetAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.UnknownHostException;

/**
 * SSRF guard for user-supplied webhook URLs: https only, and the host must not resolve to a loopback,
 * private, link-local or multicast address (this blocks cloud metadata endpoints like 169.254.169.254).
 * Known gap: DNS rebinding between this check and the actual connection; production setups pin the
 * resolved IP or send webhooks through an egress proxy.
 */
public final class UrlValidator {
    private UrlValidator() {}

    public static void validate(String raw, boolean allowPrivate) {
        URI uri;
        try {
            uri = new URI(raw);
        } catch (URISyntaxException e) {
            throw new IllegalArgumentException("Invalid URL");
        }
        String scheme = uri.getScheme();
        if (scheme == null || !(scheme.equals("http") || scheme.equals("https"))) {
            throw new IllegalArgumentException("URL must start with http:// or https://");
        }
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw new IllegalArgumentException("URL has no host");
        }
        if (allowPrivate) return;   // local development only
        if (!scheme.equals("https")) {
            throw new IllegalArgumentException("Only https URLs are allowed");
        }
        try {
            for (InetAddress a : InetAddress.getAllByName(host)) {
                if (isInternal(a)) {
                    throw new IllegalArgumentException("URL resolves to a private or internal address");
                }
            }
        } catch (UnknownHostException e) {
            throw new IllegalArgumentException("Host cannot be resolved");
        }
    }

    static boolean isInternal(InetAddress a) {
        if (a.isAnyLocalAddress() || a.isLoopbackAddress() || a.isLinkLocalAddress()
                || a.isSiteLocalAddress() || a.isMulticastAddress()) {
            return true;
        }
        byte[] b = a.getAddress();
        return b.length == 16 && (b[0] & 0xfe) == 0xfc;   // IPv6 unique-local fc00::/7
    }
}
