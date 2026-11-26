package com.amundi.foa.pretrade.domain.audit;

/**
 * @param brokenAt position (0 based, oldest first) of the first entry that breaks the chain, -1 when valid
 */
public record AuditIntegrity(boolean valid, int checked, int brokenAt) {
}
