package com.amundi.foa.pretrade.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.amundi.foa.pretrade.application.service.InstrumentResolver;
import com.amundi.foa.pretrade.domain.MarketFixture;
import com.amundi.foa.pretrade.domain.model.UnknownInstrumentException;
import org.junit.jupiter.api.Test;

class InstrumentResolverTest {

    private final InstrumentResolver resolver = new InstrumentResolver(MarketFixture.catalog());

    @Test
    void resolves_by_ticker_name_or_issuer_ignoring_case() {
        assertThat(resolver.resolve("alpha").id()).isEqualTo(MarketFixture.ALPHA);
        assertThat(resolver.resolve("Bravo SA").id()).isEqualTo(MarketFixture.BRAVO);
        assertThat(resolver.resolve("charlie").id()).isEqualTo(MarketFixture.CHARLIE);
    }

    @Test
    void resolves_a_unique_partial_match() {
        assertThat(resolver.resolve("coal").id()).isEqualTo(MarketFixture.COALCO);
    }

    @Test
    void refuses_an_ambiguous_reference_and_lists_candidates() {
        assertThatThrownBy(() -> resolver.resolve("Fund"))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("ambiguous")
                .hasMessageContaining("Mixed Fund");
    }

    @Test
    void refuses_an_unknown_reference() {
        assertThatThrownBy(() -> resolver.resolve("Nonexistent Corp"))
                .isInstanceOf(UnknownInstrumentException.class);
    }
}
