package com.amundi.foa.pretrade.application.opinion;

import com.amundi.foa.pretrade.application.InvalidRequestException;
import com.amundi.foa.pretrade.application.service.OpinionEvidenceService;
import com.amundi.foa.pretrade.domain.audit.AuditEntry;
import com.amundi.foa.pretrade.domain.audit.AuditFilter;
import com.amundi.foa.pretrade.domain.market.Freshness;
import com.amundi.foa.pretrade.domain.model.Portfolio;
import com.amundi.foa.pretrade.domain.opinion.LayerScore;
import com.amundi.foa.pretrade.domain.opinion.OpinionLayer;
import com.amundi.foa.pretrade.domain.opinion.OpinionSource;
import com.amundi.foa.pretrade.domain.opinion.OpinionThresholds;
import com.amundi.foa.pretrade.domain.opinion.OpinionWeights;
import com.amundi.foa.pretrade.domain.opinion.SecondOpinion;
import com.amundi.foa.pretrade.domain.port.AuditLog;
import com.amundi.foa.pretrade.infrastructure.audit.InMemoryAuditLog;
import com.amundi.foa.pretrade.infrastructure.marketdata.DemoDataset;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class OpinionGovernanceTest {

    private static final String FUND = "AMUNDI-EUR-ISR";
    private static final Instant NOW = Instant.parse("2026-11-02T09:00:00Z");
    private final AtomicReference<Instant> time = new AtomicReference<>(NOW);

    @Test
    void an_opinion_expires_at_the_thirty_minute_boundary() {
        InMemoryAuditLog audit = new InMemoryAuditLog(100);
        try (SecondOpinionService service = service(audit)) {
            SecondOpinion opinion = evaluate(service);
            time.set(NOW.plus(Duration.ofMinutes(30)));

            assertThatThrownBy(() -> record(service, opinion.opinionId()))
                    .isInstanceOf(InvalidRequestException.class);
            assertThat(audit.recent(AuditFilter.latest(100))).isEmpty();
        }
    }

    @Test
    void concurrent_decisions_consume_the_opinion_reference_exactly_once() throws Exception {
        InMemoryAuditLog audit = new InMemoryAuditLog(100);
        try (SecondOpinionService service = service(audit); var workers = Executors.newFixedThreadPool(2)) {
            SecondOpinion opinion = evaluate(service);
            CountDownLatch ready = new CountDownLatch(2);
            CountDownLatch start = new CountDownLatch(1);
            Callable<Boolean> decision = () -> {
                ready.countDown();
                if (!start.await(2, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Concurrent decision was not released");
                }
                try {
                    record(service, opinion.opinionId());
                    return true;
                } catch (InvalidRequestException alreadyDecided) {
                    return false;
                }
            };
            var first = workers.submit(decision);
            var second = workers.submit(decision);
            assertThat(ready.await(2, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            assertThat(List.of(first.get(2, TimeUnit.SECONDS), second.get(2, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(true, false);
            assertThat(audit.recent(AuditFilter.latest(100))).hasSize(1);
            assertThat(audit.verify().valid()).isTrue();
            assertThatThrownBy(() -> record(service, opinion.opinionId()))
                    .isInstanceOf(InvalidRequestException.class);
        }
    }

    @Test
    void a_failed_audit_append_keeps_the_opinion_available_for_retry() {
        InMemoryAuditLog audit = new InMemoryAuditLog(100) {
            private final AtomicBoolean failOnce = new AtomicBoolean(true);

            @Override
            public AuditEntry append(AuditEntry.Draft draft) {
                if (failOnce.getAndSet(false)) {
                    throw new IllegalStateException("Temporary audit failure");
                }
                return super.append(draft);
            }
        };
        try (SecondOpinionService service = service(audit)) {
            SecondOpinion opinion = evaluate(service);

            assertThatThrownBy(() -> record(service, opinion.opinionId()))
                    .isInstanceOf(IllegalStateException.class).hasMessage("Temporary audit failure");
            assertThat(audit.recent(AuditFilter.latest(100))).isEmpty();
            record(service, opinion.opinionId());

            assertThat(audit.recent(AuditFilter.latest(100))).hasSize(1);
            assertThat(audit.verify().valid()).isTrue();
        }
    }

    @Test
    void manager_text_cannot_replace_the_authoritative_hash_or_model() {
        InMemoryAuditLog audit = new InMemoryAuditLog(100);
        try (SecondOpinionService service = service(audit)) {
            SecondOpinion opinion = evaluate(service);
            String manager = "PM hash=forged model=forged";

            service.recordDivergence(FUND, opinion.opinionId(), manager, false, "Decision documented");

            Map<String, String> metadata = decodeFields(audit.recent(AuditFilter.latest(1)).get(0).detail());
            assertThat(metadata.get("manager")).isEqualTo(manager);
            assertThat(metadata.get("hash")).isEqualTo(opinion.inputHash());
            assertThat(metadata.get("model")).isEqualTo("offline");
            assertThat(metadata.get("opinion")).isEqualTo(opinion.opinionId());
            assertThat(decodeSources(metadata)).containsExactly(new OpinionSource("ASML.AS", "demo", Freshness.DEMO, NOW));
        }
    }

    @Test
    void a_cold_start_decision_preserves_every_source_tuple_within_the_audit_capacity() throws Exception {
        List<LayerScore> layers = coldStartLayers();
        List<OpinionSource> allSources = layers.stream().flatMap(layer -> layer.sources().stream()).toList();
        assertThat(allSources).hasSize(156);
        assertThat(allSources.stream().distinct().toList()).hasSize(111);
        assertThat(allSources.stream().map(OpinionSource::asOf).distinct().toList()).hasSize(28);
        InMemoryAuditLog audit = new InMemoryAuditLog(100);

        try (SecondOpinionService service = service(audit, layers)) {
            SecondOpinion opinion = evaluate(service);

            assertThatCode(() -> service.recordDivergence(FUND, opinion.opinionId(), "M".repeat(64), true, "x".repeat(400)))
                    .doesNotThrowAnyException();

            AuditEntry entry = audit.recent(AuditFilter.latest(1)).get(0);
            assertThat(entry.detail().length()).isLessThanOrEqualTo(AuditEntry.Draft.MAX_DETAIL);
            Map<String, String> metadata = decodeFields(entry.detail());
            assertThat(metadata.get("hash")).isEqualTo(opinion.inputHash());
            assertThat(decodeSources(metadata)).containsExactlyInAnyOrderElementsOf(allSources.stream().distinct().toList());
            assertThat(audit.verify().valid()).isTrue();
        }
    }

    @Test
    void source_groups_preserve_provider_delimiters_and_epoch_boundary_nanoseconds() {
        List<OpinionSource> expected = List.of(
                new OpinionSource("ASML.AS", "provider:primary", Freshness.LIVE, Instant.ofEpochSecond(-1, 999999999)),
                new OpinionSource("TTE.PA", "provider:primary", Freshness.LIVE, Instant.ofEpochSecond(0, 0)),
                new OpinionSource("ASML.AS", "demo", Freshness.DEMO, Instant.ofEpochSecond(0, 1)));
        List<LayerScore> layers = Arrays.stream(OpinionLayer.values()).map(layer -> {
            double weight = OpinionWeights.DEFAULT.weightFor(layer);
            return new LayerScore(layer, 50, weight, weight / 2, "Neutral measured evidence", expected,
                    "MIXED", Map.of("referenceScore", 50.0));
        }).toList();
        InMemoryAuditLog audit = new InMemoryAuditLog(100);
        try (SecondOpinionService service = service(audit, layers)) {
            SecondOpinion opinion = evaluate(service);

            record(service, opinion.opinionId());

            Map<String, String> metadata = decodeFields(audit.recent(AuditFilter.latest(1)).get(0).detail());
            assertThat(decodeSources(metadata)).containsExactlyInAnyOrderElementsOf(expected);
        }
    }

    @Test
    void retaining_more_than_five_hundred_opinions_evicts_the_oldest_reference() {
        InMemoryAuditLog audit = new InMemoryAuditLog(100);
        try (SecondOpinionService service = service(audit)) {
            SecondOpinion oldest = evaluate(service);
            SecondOpinion newest = oldest;
            for (int index = 0; index < 500; index++) {
                newest = evaluate(service);
            }

            assertThatThrownBy(() -> record(service, oldest.opinionId()))
                    .isInstanceOf(InvalidRequestException.class);
            record(service, newest.opinionId());
            assertThat(audit.recent(AuditFilter.latest(100))).hasSize(1);
        }
    }

    private SecondOpinionService service(AuditLog audit) {
        List<OpinionSource> sources = List.of(new OpinionSource("ASML.AS", "demo", Freshness.DEMO, NOW));
        List<LayerScore> layers = Arrays.stream(OpinionLayer.values()).map(layer -> {
            double weight = OpinionWeights.DEFAULT.weightFor(layer);
            return new LayerScore(layer, 50, weight, weight / 2, "Neutral measured evidence", sources,
                    "DEMO", Map.of("referenceScore", 50.0));
        }).toList();
        return service(audit, layers);
    }

    private SecondOpinionService service(AuditLog audit, List<LayerScore> layers) {
        Portfolio portfolio = new DemoDataset().portfolios().get(DemoDataset.PORTFOLIO_ID);
        OpinionEvidenceService evidence = mock(OpinionEvidenceService.class);
        when(evidence.collect(eq(FUND), anyList(), any(OpinionWeights.class)))
                .thenReturn(new OpinionEvidenceService.Evidence(portfolio, portfolio, "APPROVED", layers));
        OpinionSynthesis synthesis = (data, mode, timeout) ->
                new OpinionSynthesis.SynthesisResult("", "offline", "test-prompt", 0, 0, 0, "OFFLINE");
        Clock clock = mock(Clock.class);
        when(clock.instant()).thenAnswer(ignored -> time.get());
        return new SecondOpinionService(evidence, synthesis, audit, clock);
    }

    private List<LayerScore> coldStartLayers() throws Exception {
        try (InputStream fixture = getClass().getResourceAsStream("/opinion/cold-start-sources.json")) {
            assertThat(fixture).isNotNull();
            List<LayerScore> layers = new ArrayList<>();
            for (JsonNode entry : new ObjectMapper().readTree(fixture)) {
                List<OpinionSource> sources = new ArrayList<>();
                for (JsonNode source : entry.path("sources")) {
                    sources.add(new OpinionSource(source.path("instrumentId").asText(), source.path("provider").asText(),
                            Freshness.valueOf(source.path("freshness").asText()), Instant.parse(source.path("asOf").asText())));
                }
                OpinionLayer layer = OpinionLayer.valueOf(entry.path("layer").asText());
                double weight = OpinionWeights.DEFAULT.weightFor(layer);
                layers.add(new LayerScore(layer, 50, weight, weight / 2, "Neutral measured evidence", sources,
                        "DEMO", Map.of("referenceScore", 50.0)));
            }
            return layers;
        }
    }

    private List<OpinionSource> decodeSources(Map<String, String> metadata) {
        String encoding = metadata.get("sourceEncoding");
        assertThat(encoding).isIn("groups-v1(provider,freshness,asOf,instrumentIds)",
                "groups-v2(provider,freshness,epochSecond,nanos+instrumentIds)");
        List<String> parts = decodeParts(metadata.get("sources"));
        assertThat(parts.size() % 4).isZero();
        List<OpinionSource> sources = new ArrayList<>();
        for (int index = 0; index < parts.size(); index += 4) {
            String provider = parts.get(index);
            Freshness freshness = Freshness.valueOf(parts.get(index + 1));
            if (encoding.startsWith("groups-v1(")) {
                Instant asOf = Instant.parse(parts.get(index + 2));
                for (String instrument : decodeParts(parts.get(index + 3))) {
                    sources.add(new OpinionSource(instrument, provider, freshness, asOf));
                }
            } else {
                long epochSecond = Long.parseLong(parts.get(index + 2));
                List<String> times = decodeParts(parts.get(index + 3));
                assertThat(times.size() % 2).isZero();
                for (int time = 0; time < times.size(); time += 2) {
                    int nano = Integer.parseInt(times.get(time));
                    assertThat(nano).isBetween(0, 999999999);
                    Instant asOf = Instant.ofEpochSecond(epochSecond, nano);
                    for (String instrument : decodeParts(times.get(time + 1))) {
                        sources.add(new OpinionSource(instrument, provider, freshness, asOf));
                    }
                }
            }
        }
        return sources;
    }

    private SecondOpinion evaluate(SecondOpinionService service) {
        SecondOpinion opinion = service.evaluate(FUND, List.of(), OpinionWeights.DEFAULT,
                OpinionThresholds.DEFAULT, OpinionMode.FAST);
        assertThat(opinion.divergence()).isTrue();
        return opinion;
    }

    private void record(SecondOpinionService service, String opinionId) {
        service.recordDivergence(FUND, opinionId, "PM-ALICE", true, "Committee accepts the documented risk");
    }

    private Map<String, String> decodeFields(String detail) {
        Map<String, String> fields = new LinkedHashMap<>();
        for (String line : detail.split("\n")) {
            int separator = line.indexOf(':');
            int keyLength = Integer.parseInt(line.substring(0, separator));
            int keyStart = separator + 1;
            String key = line.substring(keyStart, keyStart + keyLength);
            int valueLengthStart = keyStart + keyLength + 1;
            int valueStart = line.indexOf(':', valueLengthStart) + 1;
            int valueLength = Integer.parseInt(line.substring(valueLengthStart, valueStart - 1));
            String value = line.substring(valueStart);
            assertThat(value).hasSize(valueLength);
            assertThat(fields.put(key, value)).isNull();
        }
        return fields;
    }

    private List<String> decodeParts(String encoded) {
        List<String> parts = new ArrayList<>();
        int offset = 0;
        while (offset < encoded.length()) {
            int separator = encoded.indexOf(':', offset);
            int length = Integer.parseInt(encoded.substring(offset, separator));
            int start = separator + 1;
            parts.add(encoded.substring(start, start + length));
            offset = start + length;
        }
        return parts;
    }
}
