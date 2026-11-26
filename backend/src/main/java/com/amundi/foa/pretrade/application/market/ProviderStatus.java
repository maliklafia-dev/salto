package com.amundi.foa.pretrade.application.market;

import java.time.Instant;

public record ProviderStatus(String provider, boolean live, boolean configured, String lastOutcome, Instant lastSuccessAt) {
}
