package com.amundi.foa.pretrade.application;

import static com.amundi.foa.pretrade.application.ApplicationFixture.PORTFOLIO;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.amundi.foa.pretrade.application.port.in.MandateDescription;
import com.amundi.foa.pretrade.application.NotFoundException;
import com.amundi.foa.pretrade.domain.compliance.GaugeStatus;
import com.amundi.foa.pretrade.domain.compliance.MandateCockpit;
import com.amundi.foa.pretrade.domain.compliance.MandateOverrides;
import com.amundi.foa.pretrade.domain.model.DomainException;
import java.math.BigDecimal;
import java.util.Map;
import org.junit.jupiter.api.Test;

class MandateServiceTest {

    private final ApplicationFixture fixture = new ApplicationFixture();

    @Test
    void the_mandate_is_described_with_its_rules_and_editable_limits() {
        MandateDescription description = fixture.mandates.describe(PORTFOLIO);

        assertThat(description.name()).isEqualTo("Test SRI mandate");
        assertThat(description.rules()).extracting(MandateDescription.Rule::code)
                .containsExactly("EXCLUSIONS", "ISSUER_CONCENTRATION", "CARBON_INTENSITY");
        assertThat(description.rules().get(0).parameters()).isEmpty();
        assertThat(description.rules().get(1).parameters()).singleElement()
                .satisfies(parameter -> assertThat(parameter.key()).isEqualTo("issuerLimit"));
    }

    @Test
    void the_cockpit_uses_the_real_mandate_without_overrides() {
        MandateCockpit cockpit = fixture.mandates.cockpit(PORTFOLIO, MandateOverrides.none());

        assertThat(cockpit.gauges()).extracting(gauge -> gauge.code()).containsExactly("ISSUER_CONCENTRATION", "CARBON_INTENSITY");
        assertThat(cockpit.gauges().get(0).limit()).isEqualByComparingTo("45");
    }

    @Test
    void the_cockpit_reflects_sandbox_overrides_without_changing_the_mandate() {
        MandateOverrides stricter = MandateOverrides.of(Map.of("issuerLimit", new BigDecimal("41")));

        MandateCockpit sandbox = fixture.mandates.cockpit(PORTFOLIO, stricter);

        assertThat(sandbox.gauges().get(0).limit()).isEqualByComparingTo("41");
        assertThat(sandbox.gauges().get(0).status()).isEqualTo(GaugeStatus.WATCH);
        assertThat(fixture.mandates.cockpit(PORTFOLIO, MandateOverrides.none()).gauges().get(0).limit()).isEqualByComparingTo("45");
    }

    @Test
    void invalid_overrides_and_unknown_portfolios_are_business_errors() {
        MandateOverrides tooLoose = MandateOverrides.of(Map.of("issuerLimit", new BigDecimal("500")));

        assertThatThrownBy(() -> fixture.mandates.cockpit(PORTFOLIO, tooLoose)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> fixture.mandates.cockpit("NOPE", MandateOverrides.none())).isInstanceOf(NotFoundException.class);
    }
}
