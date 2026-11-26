package com.amundi.foa.pretrade.domain.opinion;

import java.time.Instant;
import java.util.Objects;

public record DivergenceDecision(
        String portfolioId,
        String managerId,
        boolean proceed,
        String justification,
        String opinionInputHash,
        String modelId,
        String promptVersion,
        Instant decidedAt
) {
    public DivergenceDecision {
        Objects.requireNonNull(portfolioId, "portfolioId");
        Objects.requireNonNull(managerId, "managerId");
        Objects.requireNonNull(justification, "justification");
        Objects.requireNonNull(opinionInputHash, "opinionInputHash");
        Objects.requireNonNull(decidedAt, "decidedAt");
        if (justification.isBlank()) {
            throw new IllegalArgumentException("Divergence justification cannot be blank");
        }
    }
}
