package com.amundi.foa.pretrade.domain.technical;

import java.util.List;

/**
 * Price trend indicators from daily closes in ascending order. An indicator is null when the history is too short.
 * RSI uses Wilder smoothing (simple average of the first 14 changes, then (previous * 13 + current) / 14).
 */
public record TechnicalIndicators(int closes, double lastClose, Double sma50, Double sma200, Double rsi14, Double momentum3m,
                                  Double momentum12m, Trend trend) {

    private static final int RSI_PERIOD = 14;
    private static final int THREE_MONTHS = 63;
    private static final int TWELVE_MONTHS = 252;

    public enum Trend {
        ABOVE_200_DAY_AVERAGE,
        BELOW_200_DAY_AVERAGE,
        UNKNOWN
    }

    public static TechnicalIndicators of(List<Double> closes) {
        if (closes.isEmpty()) {
            throw new IllegalArgumentException("No closes");
        }
        double last = closes.get(closes.size() - 1);
        Double sma200 = average(closes, 200);
        Trend trend = sma200 == null ? Trend.UNKNOWN : last >= sma200 ? Trend.ABOVE_200_DAY_AVERAGE : Trend.BELOW_200_DAY_AVERAGE;
        return new TechnicalIndicators(closes.size(), last, average(closes, 50), sma200, rsi(closes), momentum(closes, THREE_MONTHS),
                momentum(closes, TWELVE_MONTHS), trend);
    }

    private static Double average(List<Double> closes, int days) {
        if (closes.size() < days) {
            return null;
        }
        double sum = 0;
        for (int index = closes.size() - days; index < closes.size(); index++) {
            sum += closes.get(index);
        }
        return sum / days;
    }

    private static Double momentum(List<Double> closes, int days) {
        if (closes.size() <= days) {
            return null;
        }
        return closes.get(closes.size() - 1) / closes.get(closes.size() - 1 - days) - 1;
    }

    private static Double rsi(List<Double> closes) {
        if (closes.size() <= RSI_PERIOD) {
            return null;
        }
        double gain = 0;
        double loss = 0;
        for (int index = 1; index <= RSI_PERIOD; index++) {
            double change = closes.get(index) - closes.get(index - 1);
            gain += Math.max(change, 0);
            loss += Math.max(-change, 0);
        }
        gain /= RSI_PERIOD;
        loss /= RSI_PERIOD;
        for (int index = RSI_PERIOD + 1; index < closes.size(); index++) {
            double change = closes.get(index) - closes.get(index - 1);
            gain = (gain * (RSI_PERIOD - 1) + Math.max(change, 0)) / RSI_PERIOD;
            loss = (loss * (RSI_PERIOD - 1) + Math.max(-change, 0)) / RSI_PERIOD;
        }
        return loss == 0 ? 100.0 : 100 - 100 / (1 + gain / loss);
    }
}
