package com.amundi.foa.pretrade.application.copilot;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class FidelityVerifierTest {

    private record Lens(String provider, double historicalVar99, double volatility, BigDecimal amountEur) {
    }

    private final FidelityVerifier verifier = new FidelityVerifier();
    private final List<Object> results = List.of(new Lens("yahoo", 0.02692046, 0.156350, new BigDecimal("2380000")),
            Map.of("pe", new BigDecimal("31.2"), "headline", "ECB holds rates at 2.25%"));

    @Test
    void numbers_taken_from_the_tool_results_are_verified_with_the_rounding_written() {
        Verification verification = verifier.verify(
                "La VaR 99 % est de 2,69 % et la volatilité de 15,6 %. Le P/E est de 31.2, le taux BCE de 2.25 %. "
                        + "Taille maximale : 2,38 M€ soit 2 380 000 €. Source : Yahoo.", results);

        assertThat(verification.applicable()).isTrue();
        assertThat(verification.flags()).isEmpty();
        assertThat(verification.numbersChecked()).isGreaterThanOrEqualTo(6);
    }

    @Test
    void a_number_absent_from_the_tool_results_is_flagged_with_its_passage() {
        Verification verification = verifier.verify("La volatilité est de 15,6 %. Le bêta atteint 1,34 face à l'indice.", results);

        assertThat(verification.flags()).singleElement().satisfies(flag -> {
            assertThat(flag.value()).isEqualTo("1,34");
            assertThat(flag.passage()).contains("bêta atteint 1,34");
            assertThat(flag.reason()).isEqualTo(Verification.Reason.NUMBER_NOT_IN_TOOL_RESULTS);
        });
    }

    @Test
    void a_provider_named_but_absent_from_the_results_is_flagged() {
        Verification verification = verifier.verify("Selon Finnhub, la volatilité est de 15,6 %.", results);

        assertThat(verification.flags()).extracting(Verification.Flag::reason)
                .containsExactly(Verification.Reason.SOURCE_NOT_IN_TOOL_RESULTS);
    }

    @Test
    void dates_years_and_small_counts_are_not_checked() {
        Verification verification = verifier.verify("Le 2026-10-30, 3 lignes ont changé en 2026, voir le top 5.", results);

        assertThat(verification.flags()).isEmpty();
        assertThat(verification.numbersChecked()).isEqualTo(0);
    }

    @Test
    void a_reply_of_two_thousand_characters_against_fifty_results_is_verified_in_under_20_ms() {
        StringBuilder reply = new StringBuilder();
        while (reply.length() < 2000) {
            reply.append("La volatilité est de 15,6 % et la VaR de 2,69 %. ");
        }
        List<Object> many = java.util.Collections.nCopies(50, results.get(0));
        verifier.verify(reply.toString(), many);

        long start = System.nanoTime();
        verifier.verify(reply.toString(), many);

        assertThat((System.nanoTime() - start) / 1_000_000L).isLessThan(20L);
    }
}
