package com.ledgerpay.webhook;

import java.io.IOException;
import java.util.Map;

/** Seam for tests: swap the real HTTP client for a fake that returns canned statuses. */
public interface WebhookHttpClient {
    /** @return HTTP status code */
    int post(String url, Map<String, String> headers, String body) throws IOException;
}
