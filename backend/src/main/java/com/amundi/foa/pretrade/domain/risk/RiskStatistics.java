package com.amundi.foa.pretrade.domain.risk;

import java.util.Arrays;

/**
 * Risk statistics on daily simple returns (fractions). See the risk methodology decision for the definitions.
 */
public final class RiskStatistics {

    public static final int TRADING_DAYS = 252;

    private RiskStatistics() {
    }

    public static double annualisedVolatility(double[] returns) {
        return standardDeviation(returns) * Math.sqrt(TRADING_DAYS);
    }

    public static double historicalVar(double[] returns, double confidence) {
        return -quantile(returns, 1 - confidence);
    }

    public static double historicalCvar(double[] returns, double confidence) {
        double threshold = quantile(returns, 1 - confidence);
        double sum = 0;
        int count = 0;
        for (double value : returns) {
            if (value <= threshold) {
                sum += value;
                count++;
            }
        }
        return -sum / count;
    }

    public static double parametricVar(double[] returns, double confidence, int horizonDays) {
        return NormalQuantile.of(confidence) * standardDeviation(returns) * Math.sqrt(horizonDays);
    }

    public static double beta(double[] portfolio, double[] benchmark) {
        double variance = covariance(benchmark, benchmark);
        return variance == 0 ? 0 : covariance(portfolio, benchmark) / variance;
    }

    public static double correlation(double[] left, double[] right) {
        double denominator = Math.sqrt(covariance(left, left) * covariance(right, right));
        return denominator == 0 ? 0 : covariance(left, right) / denominator;
    }

    public static double maxDrawdown(double[] returns) {
        double value = 1;
        double peak = 1;
        double worst = 0;
        for (double dailyReturn : returns) {
            value *= 1 + dailyReturn;
            peak = Math.max(peak, value);
            worst = Math.max(worst, (peak - value) / peak);
        }
        return worst;
    }

    static double standardDeviation(double[] values) {
        return Math.sqrt(covariance(values, values));
    }

    private static double covariance(double[] left, double[] right) {
        requireSameLength(left, right);
        double meanLeft = mean(left);
        double meanRight = mean(right);
        double sum = 0;
        for (int index = 0; index < left.length; index++) {
            sum += (left[index] - meanLeft) * (right[index] - meanRight);
        }
        return sum / (left.length - 1);
    }

    private static double mean(double[] values) {
        double sum = 0;
        for (double value : values) {
            sum += value;
        }
        return sum / values.length;
    }

    /**
     * Empirical quantile with linear interpolation between order statistics (position p * (n - 1)).
     */
    private static double quantile(double[] values, double probability) {
        if (values.length == 0) {
            throw new IllegalArgumentException("No returns");
        }
        double[] sorted = values.clone();
        Arrays.sort(sorted);
        double position = probability * (sorted.length - 1);
        int lower = (int) Math.floor(position);
        int upper = Math.min(lower + 1, sorted.length - 1);
        return sorted[lower] + (position - lower) * (sorted[upper] - sorted[lower]);
    }

    private static void requireSameLength(double[] left, double[] right) {
        if (left.length != right.length || left.length < 2) {
            throw new IllegalArgumentException("Series must have the same length of at least two observations");
        }
    }
}
