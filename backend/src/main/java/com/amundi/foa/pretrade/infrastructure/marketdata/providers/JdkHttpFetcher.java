package com.amundi.foa.pretrade.infrastructure.marketdata.providers;

import com.amundi.foa.pretrade.domain.market.ProviderException;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;

/**
 * HTTPS client for market data providers: redirects are never followed (headers such as API keys must not reach
 * another host), the whole exchange including the body is bounded by a deadline, and bodies are capped.
 */
public class JdkHttpFetcher implements HttpFetcher {

    static final int MAX_BODY_BYTES = 2 * 1024 * 1024;
    private final HttpClient client;
    private final Duration deadline;
    private final boolean httpsOnly;

    public JdkHttpFetcher(Duration connectTimeout, Duration deadline) {
        this(connectTimeout, deadline, true);
    }

    JdkHttpFetcher(Duration connectTimeout, Duration deadline, boolean httpsOnly) {
        this.client = HttpClient.newBuilder().connectTimeout(connectTimeout).followRedirects(HttpClient.Redirect.NEVER).build();
        this.deadline = deadline;
        this.httpsOnly = httpsOnly;
    }

    @Override
    public String get(URI uri, Map<String, String> headers) {
        if (httpsOnly && !"https".equals(uri.getScheme())) {
            throw new ProviderException(ProviderException.Reason.UNAVAILABLE, "Only HTTPS providers are allowed");
        }
        HttpRequest.Builder request = HttpRequest.newBuilder(uri).timeout(deadline).GET()
                .header("User-Agent", "Mozilla/5.0 (pre-trade copilot proof of concept)");
        headers.forEach(request::header);
        AtomicReference<InputStream> openBody = new AtomicReference<>();
        CompletableFuture<String> exchange = client.sendAsync(request.build(), HttpResponse.BodyHandlers.ofInputStream())
                .thenApply(response -> {
                    openBody.set(response.body());
                    return read(uri, response);
                });
        try {
            return exchange.get(deadline.toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException slow) {
            exchange.cancel(true);
            closeQuietly(openBody.get());
            throw new ProviderException(ProviderException.Reason.UNAVAILABLE, "Deadline exceeded on " + uri.getHost());
        } catch (ExecutionException failure) {
            if (failure.getCause() instanceof ProviderException providerException) {
                throw providerException;
            }
            throw new ProviderException(ProviderException.Reason.UNAVAILABLE,
                    failure.getCause().getClass().getSimpleName() + " on " + uri.getHost());
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new ProviderException(ProviderException.Reason.UNAVAILABLE, "Interrupted call to " + uri.getHost());
        }
    }

    private static void closeQuietly(InputStream body) {
        if (body == null) {
            return;
        }
        try {
            body.close();
        } catch (IOException ignored) {
            // the connection is being abandoned anyway
        }
    }

    private static String read(URI uri, HttpResponse<InputStream> response) {
        try (InputStream body = response.body()) {
            int status = response.statusCode();
            if (status == 429) {
                throw new ProviderException(ProviderException.Reason.QUOTA, "Quota reached on " + uri.getHost());
            }
            if (status == 403 || status == 404) {
                return null;
            }
            if (status != 200) {
                throw new ProviderException(ProviderException.Reason.UNAVAILABLE, "HTTP " + status + " from " + uri.getHost());
            }
            byte[] bytes = body.readNBytes(MAX_BODY_BYTES + 1);
            if (bytes.length > MAX_BODY_BYTES) {
                throw new ProviderException(ProviderException.Reason.INVALID_PAYLOAD, "Body too large from " + uri.getHost());
            }
            return new String(bytes, StandardCharsets.UTF_8);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }
}
