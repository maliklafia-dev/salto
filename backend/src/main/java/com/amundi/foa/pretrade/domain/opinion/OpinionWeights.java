package com.amundi.foa.pretrade.domain.opinion;

public record OpinionWeights(double quantRisk, double news, double fundamentals, double technicals) {
    public static final OpinionWeights DEFAULT = new OpinionWeights(35.0, 25.0, 25.0, 15.0);

    public OpinionWeights {
        if (!Double.isFinite(quantRisk) || !Double.isFinite(news) || !Double.isFinite(fundamentals)
                || !Double.isFinite(technicals) || quantRisk < 0 || news < 0 || fundamentals < 0 || technicals < 0) {
            throw new IllegalArgumentException("Weights must be non-negative");
        }
        double sum = quantRisk + news + fundamentals + technicals;
        if (Math.abs(sum - 100.0) > 0.001) {
            throw new IllegalArgumentException("Weights must sum to 100, got: " + sum);
        }
    }

    public double weightFor(OpinionLayer layer) {
        return switch (layer) {
            case QUANT_RISK -> quantRisk;
            case NEWS -> news;
            case FUNDAMENTALS -> fundamentals;
            case TECHNICALS -> technicals;
        };
    }
}
