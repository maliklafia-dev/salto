package com.amundi.foa.pretrade.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.amundi.foa.pretrade.domain.compliance.CarbonIntensityRule;
import com.amundi.foa.pretrade.domain.compliance.IssuerConcentrationRule;
import com.amundi.foa.pretrade.domain.compliance.LargeExposuresRule;
import com.amundi.foa.pretrade.domain.compliance.Mandate;
import com.amundi.foa.pretrade.domain.compliance.MandateOverrides;
import com.amundi.foa.pretrade.domain.compliance.RuleParameter;
import com.amundi.foa.pretrade.domain.compliance.SectorDeviationRule;
import com.amundi.foa.pretrade.domain.model.DomainException;
import com.amundi.foa.pretrade.domain.model.Weight;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class MandateOverridesTest {

    private final Mandate mandate = new Mandate("Test mandate", List.of(
            new IssuerConcentrationRule(Weight.ofPercent("10")),
            new CarbonIntensityRule(),
            new LargeExposuresRule(Weight.ofPercent("5"), Weight.ofPercent("40")),
            new SectorDeviationRule(Weight.ofPercent("5"))));

    @Test
    void the_mandate_exposes_the_editable_limit_of_each_rule() {
        assertThat(mandate.parameters()).extracting(RuleParameter::key)
                .containsExactly("issuerLimit", "carbonCeiling", "largeExposureAggregate", "sectorBand");
        RuleParameter issuer = mandate.parameters().get(0);
        assertThat(issuer.value()).isEqualByComparingTo("10");
        assertThat(issuer.min()).isLessThan(issuer.value());
        assertThat(issuer.max()).isGreaterThan(issuer.value());
        assertThat(issuer.unit()).isEqualTo("%");
    }

    @Test
    void overrides_produce_a_new_mandate_and_leave_the_original_unchanged() {
        Mandate stricter = mandate.withOverrides(MandateOverrides.of(Map.of(
                "issuerLimit", new BigDecimal("8"), "sectorBand", new BigDecimal("3"))));

        assertThat(stricter).isNotSameAs(mandate);
        assertThat(valueOf(stricter, "issuerLimit")).isEqualByComparingTo("8");
        assertThat(valueOf(stricter, "sectorBand")).isEqualByComparingTo("3");
        assertThat(valueOf(stricter, "carbonCeiling")).isEqualByComparingTo("100");
        assertThat(valueOf(mandate, "issuerLimit")).isEqualByComparingTo("10");
        assertThat(valueOf(mandate, "sectorBand")).isEqualByComparingTo("5");
    }

    @Test
    void no_overrides_keep_the_mandate_as_it_is() {
        assertThat(mandate.withOverrides(MandateOverrides.none()).parameters()).isEqualTo(mandate.parameters());
    }

    @Test
    void a_value_outside_the_allowed_range_is_rejected_with_a_business_message() {
        assertThatThrownBy(() -> mandate.withOverrides(MandateOverrides.of(Map.of("issuerLimit", new BigDecimal("500")))))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("issuerLimit")
                .hasMessageContaining("between");
    }

    @Test
    void an_unknown_parameter_is_rejected() {
        assertThatThrownBy(() -> mandate.withOverrides(MandateOverrides.of(Map.of("leverage", BigDecimal.ONE))))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("leverage");
    }

    private static BigDecimal valueOf(Mandate mandate, String key) {
        return mandate.parameters().stream().filter(parameter -> parameter.key().equals(key)).findFirst().orElseThrow().value();
    }
}
