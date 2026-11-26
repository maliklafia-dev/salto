package com.amundi.foa.pretrade.domain.opinion;

import java.util.Arrays;

/** Transparent relative-change heuristics, not calibrated predictions of investment returns. */
public final class OpinionScoring {
    public static final String VERSION = "relative-evidence-v1";

    private OpinionScoring() {
    }

    public static double quantitative(double[] before, double[] after) {
        if (before.length == 0 || before.length != after.length) {
            throw new IllegalArgumentException("Comparable risk metrics are required");
        }
        double change = 0;
        for (int index = 0; index < before.length; index++) {
            finite(before[index]);
            finite(after[index]);
            change += Math.max(-1, Math.min(1, (after[index] - before[index]) / Math.max(Math.abs(before[index]), 1e-6)));
        }
        return round(clamp(50 - 50 * change / before.length));
    }

    public static double news(double meanTone) {
        finite(meanTone);
        if (meanTone < -10 || meanTone > 10) {
            throw new IllegalArgumentException("Tone must be between -10 and 10");
        }
        return round(50 + 5 * meanTone);
    }

    public static double fundamental(double priceEarnings, double sectorMedian) {
        finite(priceEarnings);
        finite(sectorMedian);
        if (priceEarnings <= 0 || sectorMedian <= 0) {
            throw new IllegalArgumentException("Positive comparable valuation multiples are required");
        }
        return round(clamp(50 + 50 * (sectorMedian - priceEarnings) / sectorMedian));
    }

    public static double technical(Double sma50, Double sma200, Double rsi14, Double momentum3m) {
        double[] components = new double[3];
        int count = 0;
        if (positive(sma50) && positive(sma200)) {
            components[count++] = clamp(50 + 250 * (sma50 / sma200 - 1));
        }
        if (valid(momentum3m)) {
            components[count++] = clamp(50 + 250 * momentum3m);
        }
        if (valid(rsi14) && rsi14 >= 0 && rsi14 <= 100) {
            components[count++] = clamp(100 - 2 * Math.abs(rsi14 - 50));
        }
        return count == 0 ? 50 : round(Arrays.stream(components, 0, count).average().orElseThrow());
    }

    public static void requireScore(double value) {
        finite(value);
        if (value < 0 || value > 100) {
            throw new IllegalArgumentException("Scores must be between 0 and 100");
        }
    }

    public static boolean valid(Double value) {
        return value != null && Double.isFinite(value);
    }

    public static boolean positive(Double value) {
        return valid(value) && value > 0;
    }

    public static double round(double value) {
        finite(value);
        return Math.round(value * 100.0) / 100.0;
    }

    private static void finite(double value) {
        if (!Double.isFinite(value)) {
            throw new IllegalArgumentException("Values must be finite");
        }
    }

    private static double clamp(double value) {
        return Math.max(0, Math.min(100, value));
    }
}
