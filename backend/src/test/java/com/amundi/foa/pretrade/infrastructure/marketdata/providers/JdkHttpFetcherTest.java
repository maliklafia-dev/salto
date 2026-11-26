package com.amundi.foa.pretrade.infrastructure.marketdata.providers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.amundi.foa.pretrade.domain.market.ProviderException;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class JdkHttpFetcherTest {

    private HttpServer server;
    private HttpServer otherHost;
    private final List<String> leakedHeaders = new CopyOnWriteArrayList<>();
    private final JdkHttpFetcher fetcher = new JdkHttpFetcher(Duration.ofSeconds(1), Duration.ofMillis(800), false);

    @BeforeEach
    void start() throws IOException {
        otherHost = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        otherHost.createContext("/", exchange -> {
            leakedHeaders.add(String.valueOf(exchange.getRequestHeaders().getFirst("X-Finnhub-Token")));
            respond(exchange, 200, "leaked");
        });
        otherHost.start();
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/ok", exchange -> respond(exchange, 200, "Date,Close"));
        server.createContext("/quota", exchange -> respond(exchange, 429, ""));
        server.createContext("/missing", exchange -> respond(exchange, 404, ""));
        server.createContext("/denied", exchange -> respond(exchange, 403, ""));
        server.createContext("/broken", exchange -> respond(exchange, 500, ""));
        server.createContext("/redirect", exchange -> {
            exchange.getResponseHeaders().add("Location", "http://127.0.0.1:" + otherHost.getAddress().getPort() + "/");
            respond(exchange, 302, "");
        });
        server.createContext("/huge", exchange -> {
            exchange.sendResponseHeaders(200, 0);
            try (OutputStream body = exchange.getResponseBody()) {
                body.write(new byte[JdkHttpFetcher.MAX_BODY_BYTES + 10]);
            }
        });
        server.createContext("/slow", exchange -> {
            exchange.sendResponseHeaders(200, 0);
            try (OutputStream body = exchange.getResponseBody()) {
                for (int second = 0; second < 5; second++) {
                    body.write('x');
                    body.flush();
                    Thread.sleep(1000);
                }
            } catch (InterruptedException | IOException ignored) {
                Thread.currentThread().interrupt();
            }
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
        otherHost.stop(0);
    }

    private URI uri(String path) {
        return URI.create("http://127.0.0.1:" + server.getAddress().getPort() + path);
    }

    @Test
    void statuses_map_to_body_no_coverage_quota_or_outage() {
        assertThat(fetcher.get(uri("/ok"), Map.of())).isEqualTo("Date,Close");
        assertThat(fetcher.get(uri("/missing"), Map.of())).isNull();
        assertThat(fetcher.get(uri("/denied"), Map.of())).isNull();
        assertThatThrownBy(() -> fetcher.get(uri("/quota"), Map.of())).isInstanceOf(ProviderException.class)
                .satisfies(error -> assertThat(((ProviderException) error).reason()).isEqualTo(ProviderException.Reason.QUOTA));
        assertThatThrownBy(() -> fetcher.get(uri("/broken"), Map.of())).isInstanceOf(ProviderException.class);
    }

    @Test
    void a_redirect_is_never_followed_so_keys_never_reach_another_host() {
        assertThatThrownBy(() -> fetcher.get(uri("/redirect"), Map.of("X-Finnhub-Token", "secret")))
                .isInstanceOf(ProviderException.class);
        assertThat(leakedHeaders).isEmpty();
    }

    @Test
    void a_body_trickling_slowly_is_cut_at_the_deadline() {
        long start = System.nanoTime();

        assertThatThrownBy(() -> fetcher.get(uri("/slow"), Map.of())).isInstanceOf(ProviderException.class);

        assertThat((System.nanoTime() - start) / 1_000_000L).isLessThan(2_500L);
    }

    @Test
    void an_oversized_body_is_refused() {
        assertThatThrownBy(() -> new JdkHttpFetcher(Duration.ofSeconds(1), Duration.ofSeconds(5), false).get(uri("/huge"), Map.of()))
                .isInstanceOf(ProviderException.class);
    }

    @Test
    void plain_http_is_refused_in_production_mode() {
        assertThatThrownBy(() -> new JdkHttpFetcher(Duration.ofSeconds(1), Duration.ofSeconds(1)).get(uri("/ok"), Map.of()))
                .isInstanceOf(ProviderException.class).hasMessageContaining("HTTPS");
    }

    private static void respond(com.sun.net.httpserver.HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
        if (bytes.length > 0) {
            try (OutputStream output = exchange.getResponseBody()) {
                output.write(bytes);
            }
        }
        exchange.close();
    }
}
