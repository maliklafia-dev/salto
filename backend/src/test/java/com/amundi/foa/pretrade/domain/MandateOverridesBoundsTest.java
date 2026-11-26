package com.amundi.foa.pretrade.domain;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.amundi.foa.pretrade.domain.compliance.MandateOverrides;
import com.amundi.foa.pretrade.domain.model.DomainException;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class MandateOverridesBoundsTest {

    @Test
    void more_than_sixteen_overrides_are_refused() {
        Map<String, BigDecimal> values = new LinkedHashMap<>();
        for (int i = 0; i < 17; i++) {
            values.put("limit" + i, BigDecimal.ONE);
        }

        assertThatThrownBy(() -> MandateOverrides.of(values))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("16");
    }
}
