package com.amundi.foa.pretrade.domain.opinion;

import java.util.Objects;
import java.util.List;
import java.util.Map;

public record LayerScore(OpinionLayer layer, double rawScore, double weight, double weightedContribution, String summary,
                         List<OpinionSource> sources, String dataQuality, Map<String, Double> metrics) {
    public LayerScore {
        Objects.requireNonNull(layer, "layer");
        Objects.requireNonNull(summary, "summary");
        OpinionScoring.requireScore(rawScore);
        OpinionScoring.requireScore(weight);
        OpinionScoring.requireScore(weightedContribution);
        sources = List.copyOf(sources);
        metrics = Map.copyOf(metrics);
        if (metrics.values().stream().anyMatch(value -> !Double.isFinite(value))) {
            throw new IllegalArgumentException("Layer metrics must be finite");
        }
        Objects.requireNonNull(dataQuality, "dataQuality");
    }

    public LayerScore(OpinionLayer layer, double rawScore, double weight, double weightedContribution, String summary) {
        this(layer, rawScore, weight, weightedContribution, summary, List.of(), "UNAVAILABLE", Map.of());
    }
}
