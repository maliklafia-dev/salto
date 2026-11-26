package com.amundi.foa.pretrade.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.amundi.foa.pretrade.application.port.in.PortfolioSummary;
import com.amundi.foa.pretrade.application.service.PortfolioCatalogService;
import com.amundi.foa.pretrade.domain.MarketFixture;
import com.amundi.foa.pretrade.domain.model.Instrument;
import com.amundi.foa.pretrade.domain.model.Money;
import com.amundi.foa.pretrade.domain.model.Portfolio;
import com.amundi.foa.pretrade.domain.port.PortfolioRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class PortfolioCatalogServiceTest {

    private final ApplicationFixture fixture = new ApplicationFixture();
    private final Portfolio reference = MarketFixture.referencePortfolio();
    private final PortfolioRepository portfolios = new PortfolioRepository() {
        @Override
        public Optional<Portfolio> findById(com.amundi.foa.pretrade.domain.model.PortfolioId id) {
            return Optional.of(reference);
        }

        @Override
        public List<Portfolio> findAll() {
            return List.of(reference);
        }
    };
    private final PortfolioCatalogService catalog = new PortfolioCatalogService(portfolios,
            id -> Optional.of(MarketFixture.benchmark()), id -> Optional.of(fixture.mandate), fixture.catalog);

    @Test
    void portfolios_are_listed_with_benchmark_mandate_and_total_assets() {
        List<PortfolioSummary> list = catalog.portfolios();

        assertThat(list).singleElement().satisfies(summary -> {
            assertThat(summary.id()).isEqualTo("TEST-PF");
            assertThat(summary.name()).isEqualTo("Test portfolio");
            assertThat(summary.benchmark()).isEqualTo("Test benchmark");
            assertThat(summary.mandate()).isEqualTo("Test SRI mandate");
            assertThat(summary.totalAssets()).isEqualTo(Money.millions("100"));
        });
    }

    @Test
    void search_matches_ticker_name_or_issuer_ignoring_case_and_puts_ticker_prefix_first() {
        List<Instrument> byIssuer = catalog.search("charlie");
        List<Instrument> byPrefix = catalog.search("al");

        assertThat(byIssuer).extracting(instrument -> instrument.id().value()).containsExactly("CHARLIE");
        assertThat(byPrefix.get(0).id().value()).isEqualTo("ALPHA");
    }

    @Test
    void search_returns_at_most_twenty_instruments() {
        assertThat(catalog.search("a")).hasSizeLessThanOrEqualTo(20);
    }

    @Test
    void blank_or_oversized_text_is_rejected() {
        assertThatThrownBy(() -> catalog.search("  ")).isInstanceOf(InvalidRequestException.class);
        assertThatThrownBy(() -> catalog.search("x".repeat(51))).isInstanceOf(InvalidRequestException.class);
    }
}
