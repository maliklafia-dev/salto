package com.amundi.foa.pretrade.domain.opinion;

public record OpinionThresholds(double favorableMin, double unfavorableMax) {
    public static final OpinionThresholds DEFAULT = new OpinionThresholds(65.0, 40.0);

    public OpinionThresholds {
        if (!Double.isFinite(favorableMin) || !Double.isFinite(unfavorableMax)) {
            throw new IllegalArgumentException("Thresholds must be finite");
        }
        if (favorableMin <= unfavorableMax) {
            throw new IllegalArgumentException("favorableMin must be strictly greater than unfavorableMax");
        }
        if (unfavorableMax < 0 || favorableMin > 100) {
            throw new IllegalArgumentException("Thresholds must be between 0 and 100");
        }
    }

    public OpinionSignal signalFor(double score) {
        if (!Double.isFinite(score) || score < 0 || score > 100) {
            throw new IllegalArgumentException("Score must be finite and between 0 and 100");
        }
        if (score >= favorableMin) {
            return OpinionSignal.FAVORABLE;
        } else if (score < unfavorableMax) {
            return OpinionSignal.UNFAVORABLE;
        } else {
            return OpinionSignal.CAUTION;
        }
    }
}
