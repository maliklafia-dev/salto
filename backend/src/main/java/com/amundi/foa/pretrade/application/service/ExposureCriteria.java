package com.amundi.foa.pretrade.application.service;

import com.amundi.foa.pretrade.application.InvalidRequestException;
import com.amundi.foa.pretrade.domain.lookthrough.ExposureType;
import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Interprets free-text exposure criteria ("Tech", "Russie", "energie") into the canonical domain keys.
 */
final class ExposureCriteria {

    private static final Map<String, String> SECTOR_ALIASES = Map.ofEntries(
            Map.entry("TECH", "INFORMATION_TECHNOLOGY"), Map.entry("TECHNOLOGY", "INFORMATION_TECHNOLOGY"),
            Map.entry("IT", "INFORMATION_TECHNOLOGY"), Map.entry("TECHNOLOGIE", "INFORMATION_TECHNOLOGY"),
            Map.entry("ENERGIE", "ENERGY"), Map.entry("OIL_AND_GAS", "ENERGY"),
            Map.entry("FINANCE", "FINANCIALS"), Map.entry("FINANCIAL", "FINANCIALS"), Map.entry("BANKS", "FINANCIALS"),
            Map.entry("HEALTHCARE", "HEALTH_CARE"), Map.entry("SANTE", "HEALTH_CARE"),
            Map.entry("MATERIAUX", "MATERIALS"), Map.entry("INDUSTRIE", "INDUSTRIALS"),
            Map.entry("LUXURY", "CONSUMER_DISCRETIONARY"), Map.entry("LUXE", "CONSUMER_DISCRETIONARY"),
            Map.entry("TELECOM", "COMMUNICATION_SERVICES"), Map.entry("TELECOMS", "COMMUNICATION_SERVICES"),
            Map.entry("SERVICES_AUX_COLLECTIVITES", "UTILITIES"));

    private static final Map<String, String> COUNTRY_ALIASES = Map.ofEntries(
            Map.entry("RUSSIA", "RU"), Map.entry("RUSSIE", "RU"), Map.entry("FRANCE", "FR"),
            Map.entry("GERMANY", "DE"), Map.entry("ALLEMAGNE", "DE"), Map.entry("NETHERLANDS", "NL"),
            Map.entry("PAYS-BAS", "NL"), Map.entry("SPAIN", "ES"), Map.entry("ESPAGNE", "ES"),
            Map.entry("ITALY", "IT"), Map.entry("ITALIE", "IT"), Map.entry("UK", "GB"),
            Map.entry("UNITED KINGDOM", "GB"), Map.entry("ROYAUME-UNI", "GB"), Map.entry("SWITZERLAND", "CH"),
            Map.entry("SUISSE", "CH"), Map.entry("NORWAY", "NO"), Map.entry("NORVEGE", "NO"),
            Map.entry("BELGIUM", "BE"), Map.entry("BELGIQUE", "BE"));

    private ExposureCriteria() {
    }

    static ExposureType type(String exposureType) {
        String normalized = exposureType == null ? "" : exposureType.strip().toUpperCase(Locale.ROOT);
        return Arrays.stream(ExposureType.values())
                .filter(type -> type.name().equals(normalized))
                .findFirst()
                .orElseThrow(() -> new InvalidRequestException("Exposure type must be one of "
                        + Arrays.stream(ExposureType.values()).map(Enum::name).collect(Collectors.joining(", "))));
    }

    static String value(ExposureType type, String exposureValue) {
        if (exposureValue == null || exposureValue.isBlank() || exposureValue.length() > 100) {
            throw new InvalidRequestException("An exposure value of at most 100 characters is required");
        }
        String normalized = exposureValue.strip().toUpperCase(Locale.ROOT);
        return switch (type) {
            case SECTOR -> {
                String key = normalized.replace(' ', '_').replace('-', '_');
                yield SECTOR_ALIASES.getOrDefault(key, key);
            }
            case COUNTRY -> COUNTRY_ALIASES.getOrDefault(normalized, normalized);
            case CURRENCY -> normalized;
            case ISSUER -> exposureValue.strip();
        };
    }
}
