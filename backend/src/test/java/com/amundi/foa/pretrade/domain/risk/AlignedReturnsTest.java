package com.amundi.foa.pretrade.domain.risk;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.amundi.foa.pretrade.domain.market.DailyClose;
import com.amundi.foa.pretrade.domain.market.PriceHistory;
import com.amundi.foa.pretrade.domain.market.Provenance;
import com.amundi.foa.pretrade.domain.model.InstrumentId;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class AlignedReturnsTest {

    private static final InstrumentId A = InstrumentId.of("A");
    private static final InstrumentId B = InstrumentId.of("B");

    private static PriceHistory history(InstrumentId id, String... dateAndClose) {
        List<DailyClose> closes = new java.util.ArrayList<>();
        for (String entry : dateAndClose) {
            String[] parts = entry.split("=");
            closes.add(new DailyClose(LocalDate.parse(parts[0]), new BigDecimal(parts[1])));
        }
        return new PriceHistory(id, closes, Provenance.demo(Instant.EPOCH));
    }

    @Test
    void returns_are_computed_on_the_dates_every_series_shares() {
        AlignedReturns aligned = AlignedReturns.of(List.of(
                history(A, "2026-10-26=100", "2026-10-27=110", "2026-10-28=99", "2026-10-29=99"),
                history(B, "2026-10-26=50", "2026-10-28=55", "2026-10-29=44")));

        assertThat(aligned.dates()).containsExactly(LocalDate.parse("2026-10-28"), LocalDate.parse("2026-10-29"));
        assertThat(aligned.returns().get(A)[0]).isCloseTo(-0.01, within(1e-12));
        assertThat(aligned.returns().get(B)[0]).isCloseTo(0.10, within(1e-12));
        assertThat(aligned.returns().get(B)[1]).isCloseTo(-0.20, within(1e-12));
    }

    @Test
    void portfolio_returns_weight_each_instrument_and_leave_the_rest_in_cash() {
        AlignedReturns aligned = AlignedReturns.of(List.of(history(A, "2026-10-26=100", "2026-10-27=110"),
                history(B, "2026-10-26=50", "2026-10-27=45")));

        double[] portfolio = aligned.weighted(Map.of(A, 0.5, B, 0.3));

        assertThat(portfolio[0]).isCloseTo(0.5 * 0.10 + 0.3 * -0.10, within(1e-12));
    }
}
