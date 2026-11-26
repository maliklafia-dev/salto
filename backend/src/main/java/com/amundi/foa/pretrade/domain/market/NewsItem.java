package com.amundi.foa.pretrade.domain.market;

import java.time.Instant;
import java.util.Objects;

/**
 * A news headline with its outlet and, when the provider computes it, a tone between -10 (negative) and +10.
 */
public record NewsItem(String id, String headline, String summary, String url, String outlet, Instant publishedAt,
                       Double tone, Provenance provenance) {

    public NewsItem {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(publishedAt, "publishedAt");
        Objects.requireNonNull(provenance, "provenance");
        if (headline == null || headline.isBlank()) {
            throw new IllegalArgumentException("News headline is required");
        }
        summary = summary == null ? "" : summary;
        url = url != null && (url.startsWith("https://") || url.startsWith("http://")) ? url : "";
        outlet = outlet == null ? "" : outlet;
    }
}
