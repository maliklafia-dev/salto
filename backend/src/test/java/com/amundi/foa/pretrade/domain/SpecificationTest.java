package com.amundi.foa.pretrade.domain;

import static com.amundi.foa.pretrade.domain.compliance.InstrumentSpecifications.domiciledIn;
import static com.amundi.foa.pretrade.domain.compliance.InstrumentSpecifications.inSector;
import static com.amundi.foa.pretrade.domain.compliance.InstrumentSpecifications.involvedIn;
import static org.assertj.core.api.Assertions.assertThat;

import com.amundi.foa.pretrade.domain.compliance.Specification;
import com.amundi.foa.pretrade.domain.model.ControversialActivity;
import com.amundi.foa.pretrade.domain.model.Instrument;
import com.amundi.foa.pretrade.domain.model.Sector;
import com.amundi.foa.pretrade.domain.port.InstrumentCatalog;
import org.junit.jupiter.api.Test;

class SpecificationTest {

    private final InstrumentCatalog catalog = MarketFixture.catalog();
    private final Instrument coalco = catalog.get(MarketFixture.COALCO);
    private final Instrument rusco = catalog.get(MarketFixture.RUSCO);
    private final Instrument alpha = catalog.get(MarketFixture.ALPHA);

    @Test
    void instrument_specifications_match_activity_country_and_sector() {
        assertThat(involvedIn(ControversialActivity.THERMAL_COAL).isSatisfiedBy(coalco)).isTrue();
        assertThat(involvedIn(ControversialActivity.THERMAL_COAL).isSatisfiedBy(alpha)).isFalse();
        assertThat(domiciledIn("ru").isSatisfiedBy(rusco)).isTrue();
        assertThat(inSector(Sector.ENERGY).isSatisfiedBy(rusco)).isTrue();
    }

    @Test
    void specifications_compose_with_and_or_not() {
        Specification<Instrument> excluded = involvedIn(ControversialActivity.THERMAL_COAL).or(domiciledIn("RU"));
        Specification<Instrument> russianEnergy = domiciledIn("RU").and(inSector(Sector.ENERGY));

        assertThat(excluded.isSatisfiedBy(coalco)).isTrue();
        assertThat(excluded.isSatisfiedBy(rusco)).isTrue();
        assertThat(excluded.isSatisfiedBy(alpha)).isFalse();
        assertThat(russianEnergy.isSatisfiedBy(rusco)).isTrue();
        assertThat(russianEnergy.isSatisfiedBy(coalco)).isFalse();
        assertThat(excluded.not().isSatisfiedBy(alpha)).isTrue();
    }
}
