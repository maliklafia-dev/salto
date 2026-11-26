package com.amundi.foa.pretrade.domain.compliance;

import com.amundi.foa.pretrade.domain.model.DomainException;
import java.math.BigDecimal;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * What-if changes of mandate parameters, keyed by {@link RuleParameter#key()}. Never persisted.
 */
public record MandateOverrides(Map<String, BigDecimal> values) {

    private static final MandateOverrides NONE = new MandateOverrides(Map.of());

    private static final int MAX_OVERRIDES = 16;

    public MandateOverrides {
        Objects.requireNonNull(values, "values");
        if (values.size() > MAX_OVERRIDES) {
            throw new DomainException("At most " + MAX_OVERRIDES + " limits can be changed at once");
        }
        values = Collections.unmodifiableMap(new LinkedHashMap<>(values));
    }

    public static MandateOverrides none() {
        return NONE;
    }

    public static MandateOverrides of(Map<String, BigDecimal> values) {
        return values == null || values.isEmpty() ? NONE : new MandateOverrides(values);
    }

    public boolean isEmpty() {
        return values.isEmpty();
    }
}
