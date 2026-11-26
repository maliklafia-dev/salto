package com.amundi.foa.pretrade.domain.model;

public enum Sector {
    ENERGY,
    MATERIALS,
    INDUSTRIALS,
    CONSUMER_DISCRETIONARY,
    CONSUMER_STAPLES,
    HEALTH_CARE,
    FINANCIALS,
    INFORMATION_TECHNOLOGY,
    COMMUNICATION_SERVICES,
    UTILITIES,
    REAL_ESTATE,
    DIVERSIFIED;

    public String label() {
        StringBuilder label = new StringBuilder();
        for (String word : name().split("_")) {
            if (label.length() > 0) {
                label.append(' ');
            }
            label.append(word.charAt(0)).append(word.substring(1).toLowerCase());
        }
        return label.toString();
    }
}
