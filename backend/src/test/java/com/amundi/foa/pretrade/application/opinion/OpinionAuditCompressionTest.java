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
import com.amundi.foa.pretrade.infrastructure.audit.InMemoryAuditLog;
import com.amundi.foa.pretrade.infrastructure.marketdata.DemoDataset;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.zip.InflaterInputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class OpinionAuditCompressionTest {

    private static final String FUND = "AMUNDI-EUR-ISR";
    private static final Instant NOW = Instant.parse("2026-11-02T09:00:00Z");
    private static final String PLAIN = "groups-v2(provider,freshness,epochSecond,nanos+instrumentIds)";
    private static final String COMPRESSED = "deflate-base64(groups-v2)";

    @Test
    void a_diverse_timestamp_decision_fits_the_audit_without_losing_source_tuples() throws Exception {
        List<OpinionSource> sources = capturedSources();
        assertThat(sources).hasSize(156);
        assertThat(sources.stream().distinct().toList()).hasSize(113);
        assertThat(sources.stream().map(OpinionSource::asOf).distinct().toList()).hasSize(58);
        InMemoryAuditLog audit = new InMemoryAuditLog(10);

        try (SecondOpinionService service = service(audit, sources)) {
            SecondOpinion opinion = evaluate(service);
            assertThatCode(() -> service.recordDivergence(FUND, opinion.opinionId(), "M".repeat(64), true, "x".repeat(400)))
                    .doesNotThrowAnyException();

            AuditEntry entry = onlyEntry(audit);
            Map<String, String> fields = decodeFields(entry.detail());
            assertThat(fields.get("sourceEncoding")).isEqualTo(COMPRESSED);
            assertThat(decodeSources(inflate(fields.get("sources"))))
                    .containsExactlyInAnyOrderElementsOf(sources.stream().distinct().toList());
            assertThat(fields.get("opinion")).isEqualTo(opinion.opinionId());
            assertThat(fields.get("hash")).isEqualTo(opinion.inputHash());
            assertThat(fields.get("model")).isEqualTo("offline");
            assertThat(fields.get("prompt")).isEqualTo("test-prompt");
            assertThat(fields.get("manager")).isEqualTo("M".repeat(64));
            assertThat(entry.summary()).isEqualTo("PROCEED: " + "x".repeat(400));
            assertThatThrownBy(() -> record(service, opinion))
                    .isInstanceOf(InvalidRequestException.class).hasMessageContaining("already decided");
            assertThat(audit.recent(AuditFilter.latest(10))).hasSize(1);
        }
    }

    @Test
    void small_source_records_keep_the_existing_uncompressed_encoding() throws Exception {
        List<OpinionSource> sources = List.of(new OpinionSource("ASML.AS", "demo", Freshness.DEMO, Instant.EPOCH));
        InMemoryAuditLog audit = new InMemoryAuditLog(10);

        try (SecondOpinionService service = service(audit, sources)) {
            record(service, evaluate(service));

            Map<String, String> fields = decodeFields(onlyEntry(audit).detail());
            assertThat(fields.get("sourceEncoding")).isEqualTo(PLAIN);
            assertThat(fields.get("sources")).isEqualTo("4:demo4:DEMO1:014:1:09:7:ASML.AS");
            assertThat(decodeSources(fields.get("sources"))).containsExactlyElementsOf(sources);
        }
    }

    @Test
    void compressed_sources_preserve_unicode_delimiters_and_epoch_nanoseconds() throws Exception {
        List<Instant> dates = List.of(Instant.ofEpochSecond(-1, 999999999), Instant.EPOCH,
                Instant.ofEpochSecond(0, 1), Instant.ofEpochSecond(1, 999999999));
        List<OpinionSource> sources = new ArrayList<>();
        for (int index = 0; index < 64; index++) {
            sources.add(new OpinionSource("émetteur|:=" + "é".repeat(30) + index + "🚀",
                    "données:|=市場🧪", Freshness.LIVE, dates.get(index % dates.size())));
        }
        InMemoryAuditLog audit = new InMemoryAuditLog(10);

        try (SecondOpinionService service = service(audit, sources)) {
            assertThatCode(() -> record(service, evaluate(service))).doesNotThrowAnyException();

            Map<String, String> fields = decodeFields(onlyEntry(audit).detail());
            assertThat(fields.get("sourceEncoding")).isEqualTo(COMPRESSED);
            assertThat(decodeSources(inflate(fields.get("sources"))))
                    .containsExactlyInAnyOrderElementsOf(sources);
        }
    }

    @Test
    void evidence_that_still_exceeds_capacity_is_not_appended_or_consumed() {
        Random random = new Random(721934L);
        List<OpinionSource> sources = new ArrayList<>();
        for (int index = 0; index < 48; index++) {
            sources.add(new OpinionSource(randomText(random), randomText(random), Freshness.LIVE,
                    Instant.ofEpochSecond(index, 999999999 - index)));
        }
        InMemoryAuditLog audit = new InMemoryAuditLog(10);

        try (SecondOpinionService service = service(audit, sources)) {
            SecondOpinion opinion = evaluate(service);
            for (int attempt = 0; attempt < 2; attempt++) {
                assertThatThrownBy(() -> record(service, opinion))
                        .isInstanceOf(InvalidRequestException.class).hasMessageContaining("audit record capacity");
                assertThat(audit.recent(AuditFilter.latest(10))).isEmpty();
            }
            assertThat(audit.verify().valid()).isTrue();
        }
    }

    private static String randomText(Random random) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }

    private SecondOpinionService service(InMemoryAuditLog audit, List<OpinionSource> sources) {
        Portfolio portfolio = new DemoDataset().portfolios().get(DemoDataset.PORTFOLIO_ID);
        List<LayerScore> layers = Arrays.stream(OpinionLayer.values()).map(layer -> {
            double weight = OpinionWeights.DEFAULT.weightFor(layer);
            return new LayerScore(layer, 50, weight, weight / 2, "Neutral measured evidence", sources,
                    "MIXED", Map.of("referenceScore", 50.0));
        }).toList();
        OpinionEvidenceService evidence = mock(OpinionEvidenceService.class);
        when(evidence.collect(eq(FUND), anyList(), any(OpinionWeights.class)))
                .thenReturn(new OpinionEvidenceService.Evidence(portfolio, portfolio, "APPROVED", layers));
        OpinionSynthesis synthesis = (data, mode, timeout) ->
                new OpinionSynthesis.SynthesisResult("", "offline", "test-prompt", 0, 0, 0, "OFFLINE");
        return new SecondOpinionService(evidence, synthesis, audit, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private static SecondOpinion evaluate(SecondOpinionService service) {
        SecondOpinion opinion = service.evaluate(FUND, List.of(), OpinionWeights.DEFAULT,
                OpinionThresholds.DEFAULT, OpinionMode.FAST);
        assertThat(opinion.divergence()).isTrue();
        return opinion;
    }

    private static void record(SecondOpinionService service, SecondOpinion opinion) {
        service.recordDivergence(FUND, opinion.opinionId(), "PM-ALICE", false, "Committee decision documented");
    }

    private static AuditEntry onlyEntry(InMemoryAuditLog audit) {
        List<AuditEntry> entries = audit.recent(AuditFilter.latest(10));
        assertThat(entries).hasSize(1);
        AuditEntry entry = entries.getFirst();
        assertThat(entry.detail().length()).isLessThanOrEqualTo(AuditEntry.Draft.MAX_DETAIL);
        assertThat(audit.verify().valid()).isTrue();
        return entry;
    }

    private List<OpinionSource> capturedSources() throws Exception {
        try (InputStream fixture = getClass().getResourceAsStream("/opinion/console-diverse-timestamps.json")) {
            assertThat(fixture).isNotNull();
            List<OpinionSource> sources = new ArrayList<>();
            for (JsonNode layer : new ObjectMapper().readTree(fixture)) {
                for (JsonNode source : layer.path("sources")) {
                    sources.add(new OpinionSource(source.path("instrumentId").asText(), source.path("provider").asText(),
                            Freshness.valueOf(source.path("freshness").asText()), Instant.parse(source.path("asOf").asText())));
                }
            }
            return sources;
        }
    }

    private static String inflate(String encoded) throws Exception {
        byte[] compressed = Base64.getDecoder().decode(encoded);
        try (InflaterInputStream input = new InflaterInputStream(new ByteArrayInputStream(compressed))) {
            byte[] bytes = input.readAllBytes();
            return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();
        }
    }

    private static List<OpinionSource> decodeSources(String encoded) {
        List<String> groups = decodeParts(encoded);
        assertThat(groups.size() % 4).isZero();
        List<OpinionSource> sources = new ArrayList<>();
        for (int group = 0; group < groups.size(); group += 4) {
            String provider = groups.get(group);
            Freshness freshness = Freshness.valueOf(groups.get(group + 1));
            long epochSecond = Long.parseLong(groups.get(group + 2));
            List<String> times = decodeParts(groups.get(group + 3));
            assertThat(times.size() % 2).isZero();
            for (int time = 0; time < times.size(); time += 2) {
                int nanos = Integer.parseInt(times.get(time));
                assertThat(nanos).isBetween(0, 999999999);
                for (String instrument : decodeParts(times.get(time + 1))) {
                    sources.add(new OpinionSource(instrument, provider, freshness, Instant.ofEpochSecond(epochSecond, nanos)));
                }
            }
        }
        return sources;
    }

    private static List<String> decodeParts(String encoded) {
        List<String> parts = new ArrayList<>();
        int offset = 0;
        while (offset < encoded.length()) {
            int separator = encoded.indexOf(':', offset);
            assertThat(separator).isGreaterThanOrEqualTo(offset);
            int length = Integer.parseInt(encoded.substring(offset, separator));
            assertThat(length).isGreaterThanOrEqualTo(0);
            int start = separator + 1;
            assertThat(start + length).isLessThanOrEqualTo(encoded.length());
            parts.add(encoded.substring(start, start + length));
            offset = start + length;
        }
        return parts;
    }

    private static Map<String, String> decodeFields(String detail) {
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
}
