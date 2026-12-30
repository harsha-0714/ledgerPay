package com.ledgerpay.webhook;

import com.ledgerpay.config.AppProperties;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class JdkWebhookHttpClient implements WebhookHttpClient {
    private final HttpClient client;
    private final Duration timeout;
    private final boolean allowPrivate;

    public JdkWebhookHttpClient(AppProperties props) {
        this.timeout = Duration.ofSeconds(props.webhooks().timeoutSeconds());
        this.allowPrivate = props.webhooks().allowPrivateHosts();
        this.client = HttpClient.newBuilder()
                .connectTimeout(timeout)
                .followRedirects(HttpClient.Redirect.NEVER)   // a redirect could point at an internal address
                .build();
    }

    @Override
    public int post(String url, Map<String, String> headers, String body) throws IOException {
        UrlValidator.validate(url, allowPrivate);   // re-checked at delivery time, not just at registration
        HttpRequest.Builder req = HttpRequest.newBuilder(URI.create(url))
                .timeout(timeout)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body));
        headers.forEach(req::header);
        try {
            return client.send(req.build(), HttpResponse.BodyHandlers.discarding()).statusCode();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while delivering webhook", e);
        }
    }
}
