package com.amundi.foa.pretrade.domain.opinion;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

public record SecondOpinion(
        double overallScore,
        OpinionSignal signal,
        OpinionWeights weights,
        OpinionThresholds thresholds,
        List<LayerScore> layers,
        String rationale,
        Instant evaluatedAt,
        String opinionId,
        String inputHash,
        String complianceStatus,
        boolean divergence,
        SynthesisTrace trace,
        OpinionVerification verification,
        String modelId,
        String promptVersion
) {
    public SecondOpinion {
        Objects.requireNonNull(signal, "signal");
        Objects.requireNonNull(weights, "weights");
        Objects.requireNonNull(thresholds, "thresholds");
        Objects.requireNonNull(layers, "layers");
        Objects.requireNonNull(rationale, "rationale");
        Objects.requireNonNull(evaluatedAt, "evaluatedAt");
        OpinionScoring.requireScore(overallScore);
        layers = List.copyOf(layers);
    }

    public SecondOpinion(double overallScore, OpinionSignal signal, OpinionWeights weights, OpinionThresholds thresholds,
                         List<LayerScore> layers, String rationale, Instant evaluatedAt) {
        this(overallScore, signal, weights, thresholds, layers, rationale, evaluatedAt, "", "", "", false,
                new SynthesisTrace("FAST", 6, 40000, 0, 0, 0, 0, "OFFLINE"),
                new OpinionVerification(false, 0, List.of()), "offline", "deterministic-v1");
    }

    public static SecondOpinion compute(
            double quantRiskRaw, String quantRiskSummary,
            double newsRaw, String newsSummary,
            double fundamentalsRaw, String fundamentalsSummary,
            double technicalsRaw, String technicalsSummary,
            OpinionWeights weights,
            OpinionThresholds thresholds,
            String rationale,
            Instant evaluatedAt
    ) {
        Objects.requireNonNull(weights, "weights");
        Objects.requireNonNull(thresholds, "thresholds");
        Objects.requireNonNull(rationale, "rationale");
        Objects.requireNonNull(evaluatedAt, "evaluatedAt");

        double quantContrib = quantRiskRaw * (weights.quantRisk() / 100.0);
        double newsContrib = newsRaw * (weights.news() / 100.0);
        double fundContrib = fundamentalsRaw * (weights.fundamentals() / 100.0);
        double techContrib = technicalsRaw * (weights.technicals() / 100.0);

        double overallScore = Math.round((quantContrib + newsContrib + fundContrib + techContrib) * 100.0) / 100.0;
        OpinionSignal signal = thresholds.signalFor(overallScore);

        List<LayerScore> layers = List.of(
                new LayerScore(OpinionLayer.QUANT_RISK, quantRiskRaw, weights.quantRisk(), Math.round(quantContrib * 100.0) / 100.0, quantRiskSummary == null ? "" : quantRiskSummary),
                new LayerScore(OpinionLayer.NEWS, newsRaw, weights.news(), Math.round(newsContrib * 100.0) / 100.0, newsSummary == null ? "" : newsSummary),
                new LayerScore(OpinionLayer.FUNDAMENTALS, fundamentalsRaw, weights.fundamentals(), Math.round(fundContrib * 100.0) / 100.0, fundamentalsSummary == null ? "" : fundamentalsSummary),
                new LayerScore(OpinionLayer.TECHNICALS, technicalsRaw, weights.technicals(), Math.round(techContrib * 100.0) / 100.0, technicalsSummary == null ? "" : technicalsSummary)
        );

        return new SecondOpinion(overallScore, signal, weights, thresholds, layers, rationale, evaluatedAt);
    }
}
