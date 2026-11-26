package com.amundi.foa.pretrade.infrastructure.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.amundi.foa.pretrade.domain.market.MarketEvent.QuoteBoard;
import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

class MarketStreamHubTest {

    private final List<RecordingEmitter> created = new ArrayList<>();
    private final MarketStreamHub hub = new MarketStreamHub(() -> {
        RecordingEmitter emitter = new RecordingEmitter();
        created.add(emitter);
        return emitter;
    }, 2);

    @Test
    void a_quote_board_reaches_only_the_subscribers_of_its_fund() {
        hub.subscribe("FUND-A");
        hub.subscribe("FUND-B");

        hub.publish(new QuoteBoard("FUND-A", Instant.parse("2026-11-02T10:00:00Z"), List.of()));

        assertThat(created.get(0).sent).isEqualTo(1);
        assertThat(created.get(1).sent).isEqualTo(0);
        assertThat(hub.watchedPortfolios()).isEqualTo(Set.of("FUND-A", "FUND-B"));
    }

    @Test
    void subscribers_beyond_the_cap_are_refused() {
        hub.subscribe("FUND-A");
        hub.subscribe("FUND-A");

        assertThatThrownBy(() -> hub.subscribe("FUND-A")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void a_subscriber_whose_connection_failed_is_dropped() {
        hub.subscribe("FUND-A");
        created.get(0).broken = true;

        hub.publish(new QuoteBoard("FUND-A", Instant.parse("2026-11-02T10:00:00Z"), List.of()));

        assertThat(hub.subscribers()).isEqualTo(0);
    }

    private static final class RecordingEmitter extends SseEmitter {
        int sent;
        boolean broken;

        @Override
        public void send(SseEventBuilder builder) throws IOException {
            if (broken) {
                throw new IOException("client gone");
            }
            sent++;
        }

        @Override
        public void send(Object object, MediaType mediaType) throws IOException {
            send(SseEmitter.event().data(object));
        }
    }
}
