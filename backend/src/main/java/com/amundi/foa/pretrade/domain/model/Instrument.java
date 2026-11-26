package com.amundi.foa.pretrade.domain.model;

import java.math.BigDecimal;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

/**
 * Tradable instrument with the reference data needed by look-through, risk and compliance.
 *
 * @param carbonIntensity tCO2e per million EUR of revenue (scope 1 and 2)
 * @param volatility      annualised volatility as a fraction (0.25 means 25%)
 */
public record Instrument(
        InstrumentId id,
        String name,
        String issuer,
        AssetType type,
        Sector sector,
        String country,
        String currency,
        Money price,
        BigDecimal carbonIntensity,
        BigDecimal volatility,
        Set<ControversialActivity> activities) {

    public Instrument {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(issuer, "issuer");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(sector, "sector");
        Objects.requireNonNull(country, "country");
        Objects.requireNonNull(currency, "currency");
        Objects.requireNonNull(price, "price");
        Objects.requireNonNull(carbonIntensity, "carbonIntensity");
        Objects.requireNonNull(volatility, "volatility");
        if (!price.isPositive()) {
            throw new IllegalArgumentException("Price of " + id + " must be positive");
        }
        activities = activities == null || activities.isEmpty()
                ? Set.of()
                : Set.copyOf(EnumSet.copyOf(activities));
    }

    public boolean isFund() {
        return type == AssetType.FUND;
    }

    public boolean isInvolvedIn(ControversialActivity activity) {
        return activities.contains(activity);
    }
}
