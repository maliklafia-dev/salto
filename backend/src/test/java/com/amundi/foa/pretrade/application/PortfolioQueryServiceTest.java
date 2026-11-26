package com.amundi.foa.pretrade.application;

import static com.amundi.foa.pretrade.application.ApplicationFixture.PORTFOLIO;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.amundi.foa.pretrade.application.port.in.ExposureBreakdown;
import com.amundi.foa.pretrade.application.port.in.PortfolioOverview;
import com.amundi.foa.pretrade.domain.MarketFixture;
import com.amundi.foa.pretrade.domain.lookthrough.ExposureReport;
import com.amundi.foa.pretrade.domain.lookthrough.ExposureType;
import com.amundi.foa.pretrade.domain.model.Money;
import org.junit.jupiter.api.Test;

class PortfolioQueryServiceTest {

    private final ApplicationFixture fixture = new ApplicationFixture();

    @Test
    void exposure_accepts_common_aliases_for_sectors_and_countries() {
        ExposureReport tech = fixture.queries.exposure(PORTFOLIO, "sector", "Tech");
        ExposureReport germany = fixture.queries.exposure(PORTFOLIO, "COUNTRY", "Germany");

        assertThat(tech.value()).isEqualTo("INFORMATION_TECHNOLOGY");
        assertThat(tech.total().percent()).isEqualByComparingTo("40.00");
        assertThat(germany.value()).isEqualTo("DE");
        assertThat(germany.total().percent()).isEqualByComparingTo("34.00");
    }

    @Test
    void the_overview_carries_the_benchmark_sector_breakdown_next_to_the_portfolio_one() {
        PortfolioOverview overview = fixture.queries.overview(PORTFOLIO);

        assertThat(overview.benchmarkSectorBreakdown().get("ENERGY").percent()).isEqualByComparingTo("20.00");
        assertThat(overview.benchmarkSectorBreakdown().get("INFORMATION_TECHNOLOGY").percent()).isEqualByComparingTo("40.00");
        assertThat(overview.sectorBreakdown().get("ENERGY").percent()).isEqualByComparingTo("6.00");
    }

    @Test
    void exposure_rejects_an_unknown_dimension() {
        assertThatThrownBy(() -> fixture.queries.exposure(PORTFOLIO, "RATING", "AAA"))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("COUNTRY");
    }

    @Test
    void breakdown_returns_every_value_of_the_dimension() {
        ExposureBreakdown breakdown = fixture.queries.breakdown(PORTFOLIO, "currency");

        assertThat(breakdown.type()).isEqualTo(ExposureType.CURRENCY);
        assertThat(breakdown.weights().keySet()).containsExactly("EUR", "GBP");
    }

    @Test
    void overview_lists_holdings_by_decreasing_weight_with_benchmark_and_risk() {
        PortfolioOverview overview = fixture.queries.overview(PORTFOLIO);

        assertThat(overview.portfolio().totalValue()).isEqualTo(Money.millions("100"));
        assertThat(overview.benchmark().name()).isEqualTo("Test benchmark");
        assertThat(overview.mandate()).isEqualTo("Test SRI mandate");
        assertThat(overview.holdings()).first().satisfies(holding ->
                assertThat(holding.weight().percent()).isEqualByComparingTo("30.00"));
        assertThat(overview.holdings()).extracting(holding -> holding.instrument().id())
                .contains(MarketFixture.FUND_MIX);
        assertThat(overview.sectorBreakdown()).containsKey("INFORMATION_TECHNOLOGY");
        assertThat(overview.riskMetrics().trackingErrorPercent()).isEqualByComparingTo("3.22");
    }

    @Test
    void unknown_portfolio_is_reported_as_not_found() {
        assertThatThrownBy(() -> fixture.queries.overview("NOPE"))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("NOPE");
    }
}
