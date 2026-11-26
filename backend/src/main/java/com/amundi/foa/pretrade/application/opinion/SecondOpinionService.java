package com.amundi.foa.pretrade.application.opinion;

import com.amundi.foa.pretrade.application.InvalidRequestException;
import com.amundi.foa.pretrade.application.copilot.FidelityVerifier;
import com.amundi.foa.pretrade.application.copilot.Verification;
import com.amundi.foa.pretrade.application.port.in.SecondOpinionUseCase;
import com.amundi.foa.pretrade.application.service.OpinionEvidenceService;
import com.amundi.foa.pretrade.domain.audit.AuditAction;
import com.amundi.foa.pretrade.domain.audit.AuditEntry;
import com.amundi.foa.pretrade.domain.model.Portfolio;
import com.amundi.foa.pretrade.domain.model.ProposedOrder;
import com.amundi.foa.pretrade.domain.market.Freshness;
import com.amundi.foa.pretrade.domain.opinion.DivergenceDecision;
import com.amundi.foa.pretrade.domain.opinion.LayerScore;
import com.amundi.foa.pretrade.domain.opinion.OpinionScoring;
import com.amundi.foa.pretrade.domain.opinion.OpinionSignal;
import com.amundi.foa.pretrade.domain.opinion.OpinionSource;
import com.amundi.foa.pretrade.domain.opinion.OpinionThresholds;
import com.amundi.foa.pretrade.domain.opinion.OpinionVerification;
import com.amundi.foa.pretrade.domain.opinion.OpinionWeights;
import com.amundi.foa.pretrade.domain.opinion.SecondOpinion;
import com.amundi.foa.pretrade.domain.opinion.SynthesisTrace;
import com.amundi.foa.pretrade.domain.port.AuditLog;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.zip.Deflater;

public class SecondOpinionService implements SecondOpinionUseCase, AutoCloseable {
    private static final int MAX_SNAPSHOTS = 500;
    private static final Duration SNAPSHOT_TTL = Duration.ofMinutes(30);
    private static final String AUDIT_CAPACITY_ERROR = "Opinion provenance exceeds the audit record capacity; no decision was recorded";
    private final OpinionEvidenceService evidence;
    private final OpinionSynthesis synthesis;
    private final AuditLog audit;
    private final Clock clock;
    private final FidelityVerifier verifier = new FidelityVerifier();
    private final OpinionNarrativeGuard narrativeGuard = new OpinionNarrativeGuard();
    private final Map<String, Snapshot> snapshots = new LinkedHashMap<>();
    private final ThreadPoolExecutor evaluations = new ThreadPoolExecutor(4, 4, 0, TimeUnit.MILLISECONDS,
            new ArrayBlockingQueue<>(16), runnable -> {
                Thread thread = new Thread(runnable, "opinion-evaluation");
                thread.setDaemon(true);
                return thread;
            }, new ThreadPoolExecutor.AbortPolicy());

    public SecondOpinionService(OpinionEvidenceService evidence, OpinionSynthesis synthesis, AuditLog audit, Clock clock) {
        this.evidence = evidence;
        this.synthesis = synthesis;
        this.audit = audit;
        this.clock = clock;
    }

    @Override
    public SecondOpinion evaluate(String portfolioId, List<ProposedOrder> simulatedOrders, OpinionWeights weights,
                                   OpinionThresholds thresholds, OpinionMode mode) {
        List<ProposedOrder> orders;
        try {
            orders = simulatedOrders == null ? List.of() : List.copyOf(simulatedOrders);
        } catch (NullPointerException invalid) {
            throw new InvalidRequestException("Orders cannot contain null values");
        }
        OpinionWeights effectiveWeights = weights == null ? OpinionWeights.DEFAULT : weights;
        OpinionThresholds effectiveThresholds = thresholds == null ? OpinionThresholds.DEFAULT : thresholds;
        OpinionMode effectiveMode = mode == null ? OpinionMode.FAST : mode;
        long started = System.nanoTime();
        long durationMillis = effectiveMode == OpinionMode.FAST ? 15000 : 45000;
        Future<SecondOpinion> work;
        try {
            work = evaluations.submit(() -> evaluateWithinDeadline(portfolioId, orders, effectiveWeights,
                    effectiveThresholds, effectiveMode, started, durationMillis));
        } catch (RejectedExecutionException saturated) {
            throw new OpinionUnavailableException();
        }
        try {
            return work.get(durationMillis, TimeUnit.MILLISECONDS);
        } catch (InterruptedException interrupted) {
            work.cancel(true);
            evaluations.purge();
            Thread.currentThread().interrupt();
            throw new OpinionUnavailableException();
        } catch (TimeoutException expired) {
            work.cancel(true);
            evaluations.purge();
            throw new OpinionUnavailableException();
        } catch (ExecutionException failed) {
            if (failed.getCause() instanceof RuntimeException runtime) {
                throw runtime;
            }
            throw new OpinionUnavailableException();
        }
    }

    private SecondOpinion evaluateWithinDeadline(String portfolioId, List<ProposedOrder> orders, OpinionWeights weights,
                                                 OpinionThresholds thresholds, OpinionMode mode, long started, long durationMillis) {
        var measured = evidence.collect(portfolioId, orders, weights);
        List<LayerScore> layers = measured.layers();
        double overall = OpinionScoring.round(layers.stream().mapToDouble(layer -> layer.rawScore() * layer.weight() / 100).sum());
        OpinionSignal signal = thresholds.signalFor(overall);
        String inputHash = hash(canonical(measured, orders, weights, thresholds, mode));
        long remaining = durationMillis - elapsed(started) - 200;
        if (remaining <= 0 || Thread.currentThread().isInterrupted()) {
            throw new OpinionUnavailableException();
        }
        String modelEvidence = "method=" + OpinionScoring.VERSION + "\noverallScore=" + overall + "\nsignal=" + signal
                + "\ncompliance=" + measured.complianceStatus() + "\n" + layerEvidence(layers);
        OpinionSynthesis.SynthesisResult generated = synthesis.synthesize(modelEvidence, mode, remaining);
        Verification verification = Verification.notApplicable();
        List<String> flags = new ArrayList<>();
        String outcome = generated.outcome();
        if ("COMPLETED".equals(outcome)) {
            verification = verifier.verify(generated.text(), List.of(layers, Map.of("overallScore", overall)));
            verification.flags().forEach(flag -> flags.add(flag.reason().name() + ": " + flag.value()));
            flags.addAll(narrativeGuard.check(generated.text(), measured.complianceStatus(), signal, layers));
            if (!flags.isEmpty()) {
                outcome = "UNVERIFIED";
            }
        }
        String rationale = "COMPLETED".equals(outcome)
                ? "Aide à la décision — " + generated.text()
                : fallback(overall, signal, measured.complianceStatus(), layers);
        SynthesisTrace trace = new SynthesisTrace(mode.name(), mode == OpinionMode.FAST ? 6 : 12,
                mode == OpinionMode.FAST ? 40000 : 120000, generated.modelCalls(), generated.inputTokens(),
                generated.outputTokens(), elapsed(started), outcome);
        SecondOpinion result = new SecondOpinion(overall, signal, weights, thresholds, layers, rationale, clock.instant(),
                UUID.randomUUID().toString(), inputHash, measured.complianceStatus(), divergent(measured.complianceStatus(), signal),
                trace, new OpinionVerification(verification.applicable(), verification.numbersChecked(), flags),
                generated.modelId(), generated.promptVersion());
        if (Thread.currentThread().isInterrupted() || elapsed(started) >= durationMillis) {
            throw new OpinionUnavailableException();
        }
        remember(portfolioId, result);
        return result;
    }

    @Override
    public void recordDivergence(DivergenceDecision unboundDecision) {
        throw new InvalidRequestException("A server-issued opinion reference is required");
    }

    @Override
    public synchronized void recordDivergence(String portfolioId, String opinionId, String managerId,
                                              boolean proceed, String justification) {
        String manager = required(managerId, 64, "Manager identifier");
        String reason = required(justification, 400, "Justification");
        String reference = required(opinionId, 64, "Opinion reference");
        purgeExpired();
        Snapshot snapshot = snapshots.get(reference);
        if (snapshot == null || !snapshot.portfolioId().equals(portfolioId) || !snapshot.opinion().divergence()) {
            throw new InvalidRequestException("The opinion is unknown, expired, already decided, or does not diverge for this portfolio");
        }
        SecondOpinion opinion = snapshot.opinion();
        String summary = (proceed ? "PROCEED: " : "ABANDON: ") + reason;
        StringBuilder details = new StringBuilder();
        field(details, "opinion", reference);
        field(details, "hash", opinion.inputHash());
        field(details, "model", opinion.modelId());
        field(details, "prompt", opinion.promptVersion());
        field(details, "manager", manager);
        field(details, "compliance", opinion.complianceStatus());
        field(details, "signal", opinion.signal().name());
        String sources = compactSources(opinion.layers());
        int metadataLength = details.length();
        field(details, "sourceEncoding", "groups-v2(provider,freshness,epochSecond,nanos+instrumentIds)");
        field(details, "sources", sources);
        if (details.length() > AuditEntry.Draft.MAX_DETAIL) {
            details.setLength(metadataLength);
            field(details, "sourceEncoding", "deflate-base64(groups-v2)");
            field(details, "sources", compressedSources(sources));
        }
        String detail = details.toString();
        if (summary.length() > AuditEntry.Draft.MAX_SUMMARY || detail.length() > AuditEntry.Draft.MAX_DETAIL) {
            throw new InvalidRequestException(AUDIT_CAPACITY_ERROR);
        }
        audit.append(new AuditEntry.Draft(clock.instant(), AuditAction.DIVERGENCE_DECISION, portfolioId,
                proceed ? "PROCEED" : "ABANDON", false, summary, detail));
        snapshots.remove(reference);
    }

    private synchronized void remember(String portfolioId, SecondOpinion opinion) {
        purgeExpired();
        while (snapshots.size() >= MAX_SNAPSHOTS) {
            snapshots.remove(snapshots.keySet().iterator().next());
        }
        snapshots.put(opinion.opinionId(), new Snapshot(portfolioId, opinion));
    }

    private void purgeExpired() {
        Instant oldest = clock.instant().minus(SNAPSHOT_TTL);
        snapshots.values().removeIf(snapshot -> !snapshot.opinion().evaluatedAt().isAfter(oldest));
    }

    private static String required(String value, int max, String name) {
        if (value == null || value.isBlank() || value.length() > max || value.chars().anyMatch(Character::isISOControl)) {
            throw new InvalidRequestException(name + " must contain 1.." + max + " printable characters");
        }
        return value.strip();
    }

    private static boolean divergent(String compliance, OpinionSignal signal) {
        return "APPROVED".equals(compliance) ? signal != OpinionSignal.FAVORABLE : signal == OpinionSignal.FAVORABLE;
    }

    private static String fallback(double score, OpinionSignal signal, String compliance, List<LayerScore> layers) {
        boolean incomplete = layers.stream().anyMatch(layer -> "UNAVAILABLE".equals(layer.dataQuality()) || "PARTIAL".equals(layer.dataQuality()));
        return "Aide à la décision — synthèse déterministe. Score calculé : " + score + "/100 ; signal : " + signal
                + ". Conformité : " + compliance + ". Les sources et leurs dates figurent dans chaque couche. "
                + (incomplete ? "Couverture incomplète ; les données absentes ne constituent pas un signal favorable. " : "")
                + "L'analyse de marché porte sur les actions directes sélectionnées ; elle ne modifie pas la conformité.";
    }

    private static String canonical(OpinionEvidenceService.Evidence measured, List<ProposedOrder> orders, OpinionWeights weights,
                                     OpinionThresholds thresholds, OpinionMode mode) {
        StringBuilder text = new StringBuilder(OpinionScoring.VERSION);
        field(text, "mode", mode.name());
        field(text, "weights", weights.toString());
        field(text, "thresholds", thresholds.toString());
        field(text, "compliance", measured.complianceStatus());
        portfolio(text, "current", measured.current());
        portfolio(text, "shadow", measured.shadow());
        orders.forEach(order -> field(text, "order", order.toString()));
        field(text, "layers", layerEvidence(measured.layers()));
        return text.toString();
    }

    private static void portfolio(StringBuilder text, String name, Portfolio portfolio) {
        field(text, name, portfolio.id().value());
        field(text, "benchmark", portfolio.benchmarkId().value());
        field(text, "cash", portfolio.cash().amount().toPlainString());
        portfolio.positions().stream().sorted(java.util.Comparator.comparing(position -> position.instrumentId().value()))
                .forEach(position -> field(text, position.instrumentId().value(), position.marketValue().amount().toPlainString()));
    }

    private static String layerEvidence(List<LayerScore> layers) {
        StringBuilder text = new StringBuilder();
        for (LayerScore layer : layers) {
            field(text, "layer", layer.layer().name());
            field(text, "score", Double.toString(layer.rawScore()));
            field(text, "weight", Double.toString(layer.weight()));
            field(text, "quality", layer.dataQuality());
            new TreeMap<>(layer.metrics()).forEach((key, value) -> field(text, key, Double.toString(value)));
            layer.sources().stream().map(SecondOpinionService::sourceIdentity).sorted().distinct()
                    .forEach(source -> field(text, "source", source));
        }
        return text.toString();
    }

    private static void field(StringBuilder text, String key, String value) {
        text.append(key.length()).append(':').append(key).append('=').append(value.length()).append(':').append(value).append('\n');
    }

    private static String sourceIdentity(OpinionSource source) {
        return source.instrumentId() + "|" + source.provider() + "|" + source.freshness() + "|" + source.asOf();
    }

    private static String compactSources(List<LayerScore> layers) {
        Map<SourceGroup, TreeMap<Integer, TreeSet<String>>> groups = new TreeMap<>(Comparator.comparing(SourceGroup::provider)
                .thenComparing(group -> group.freshness().name()).thenComparingLong(SourceGroup::epochSecond));
        layers.stream().flatMap(layer -> layer.sources().stream()).forEach(source -> {
            SourceGroup key = new SourceGroup(source.provider(), source.freshness(), source.asOf().getEpochSecond());
            groups.computeIfAbsent(key, ignored -> new TreeMap<>())
                    .computeIfAbsent(source.asOf().getNano(), ignored -> new TreeSet<>()).add(source.instrumentId());
        });
        StringBuilder encoded = new StringBuilder();
        groups.forEach((group, nanos) -> {
            part(encoded, group.provider());
            part(encoded, group.freshness().name());
            part(encoded, Long.toString(group.epochSecond()));
            StringBuilder times = new StringBuilder();
            nanos.forEach((nano, instruments) -> {
                part(times, Integer.toString(nano));
                StringBuilder ids = new StringBuilder();
                instruments.forEach(instrument -> part(ids, instrument));
                part(times, ids.toString());
            });
            part(encoded, times.toString());
        });
        return encoded.toString();
    }

    private static void part(StringBuilder text, String value) {
        text.append(value.length()).append(':').append(value);
    }

    private static String compressedSources(String sources) {
        Deflater compressor = new Deflater(Deflater.BEST_COMPRESSION);
        try {
            compressor.setInput(sources.getBytes(StandardCharsets.UTF_8));
            compressor.finish();
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[1024];
            while (!compressor.finished()) {
                int count = compressor.deflate(buffer);
                // Base64 expands three bytes to four characters, before the audit metadata.
                if (output.size() + count > AuditEntry.Draft.MAX_DETAIL * 3 / 4) {
                    throw new InvalidRequestException(AUDIT_CAPACITY_ERROR);
                }
                output.write(buffer, 0, count);
            }
            return Base64.getEncoder().encodeToString(output.toByteArray());
        } finally {
            compressor.end();
        }
    }

    private static String hash(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 unavailable", impossible);
        }
    }

    private static long elapsed(long started) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
    }

    @Override
    public void close() {
        evaluations.shutdownNow();
    }

    private record Snapshot(String portfolioId, SecondOpinion opinion) {
    }

    private record SourceGroup(String provider, Freshness freshness, long epochSecond) {
    }
}

