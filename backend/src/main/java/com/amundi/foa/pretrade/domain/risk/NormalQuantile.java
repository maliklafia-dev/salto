package com.amundi.foa.pretrade.domain.risk;

final class NormalQuantile {

    private NormalQuantile() {
    }

    static double of(double confidence) {
        if (confidence == 0.95) {
            return 1.6448536269514722;
        }
        if (confidence == 0.99) {
            return 2.3263478740408408;
        }
        throw new IllegalArgumentException("Supported confidence levels are 0.95 and 0.99");
    }
}
