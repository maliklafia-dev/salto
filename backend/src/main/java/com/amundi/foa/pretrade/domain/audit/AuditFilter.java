package com.amundi.foa.pretrade.domain.audit;

import com.amundi.foa.pretrade.domain.model.DomainException;

/**
 * @param portfolioId restricts to one fund when not null
 * @param action      restricts to one kind of action when not null
 */
public record AuditFilter(String portfolioId, AuditAction action, int limit) {

    public static final int DEFAULT_LIMIT = 100;
    public static final int MAX_LIMIT = 5000;

    public AuditFilter {
        if (limit < 1 || limit > MAX_LIMIT) {
            throw new DomainException("The page size must be between 1 and " + MAX_LIMIT);
        }
    }

    public static AuditFilter latest(int limit) {
        return new AuditFilter(null, null, limit);
    }

    public static AuditFilter of(String portfolioId, AuditAction action, int limit) {
        return new AuditFilter(portfolioId == null || portfolioId.isBlank() ? null : portfolioId, action, limit);
    }

    public boolean matches(AuditEntry entry) {
        return (portfolioId == null || portfolioId.equals(entry.portfolioId())) && (action == null || action == entry.action());
    }
}
