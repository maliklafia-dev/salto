package com.amundi.foa.pretrade.domain.technical;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Reference values computed independently with NumPy 2.5 on technical/closes-260.txt (Wilder smoothing for the RSI).
 */
class TechnicalIndicatorsTest {

    @Test
    void indicators_match_the_reference_values() throws IOException {
        TechnicalIndicators indicators = TechnicalIndicators.of(closes());

        assertThat(indicators.sma50()).isCloseTo(110.94510600000001, within(1e-9));
        assertThat(indicators.sma200()).isCloseTo(109.065892, within(1e-9));
        assertThat(indicators.rsi14()).isCloseTo(73.49819825771316, within(1e-9));
        assertThat(indicators.momentum3m()).isCloseTo(0.11472687906427215, within(1e-9));
        assertThat(indicators.momentum12m()).isCloseTo(0.17147567772906003, within(1e-9));
        assertThat(indicators.trend()).isEqualTo(TechnicalIndicators.Trend.ABOVE_200_DAY_AVERAGE);
    }

    @Test
    void a_short_history_leaves_the_long_indicators_empty() throws IOException {
        TechnicalIndicators indicators = TechnicalIndicators.of(closes().subList(200, 260));

        assertThat(indicators.sma50()).isNotNull();
        assertThat(indicators.sma200()).isNull();
        assertThat(indicators.momentum12m()).isNull();
        assertThat(indicators.trend()).isEqualTo(TechnicalIndicators.Trend.UNKNOWN);
    }

    private static List<Double> closes() throws IOException {
        try (InputStream input = TechnicalIndicatorsTest.class.getResourceAsStream("/technical/closes-260.txt")) {
            return Arrays.stream(new String(input.readAllBytes(), StandardCharsets.UTF_8).split("\\R"))
                    .filter(line -> !line.isBlank()).map(Double::valueOf).toList();
        }
    }
}
