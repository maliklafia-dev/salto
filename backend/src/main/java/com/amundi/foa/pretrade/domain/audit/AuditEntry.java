package com.amundi.foa.pretrade.domain.audit;

import com.amundi.foa.pretrade.domain.model.DomainException;
import java.time.Instant;

/**
 * One line of the pre-trade journal. Each entry carries the hash of its own content chained to the previous
 * entry, so an altered or removed entry is detected when the chain is verified.
 */
public record AuditEntry(long sequence, Instant at, AuditAction action, String portfolioId, String verdict, boolean sandbox,
                         String summary, String detail, String previousHash, String hash) {

    public static final String GENESIS_HASH = "";

    public record Draft(Instant at, AuditAction action, String portfolioId, String verdict, boolean sandbox,
                        String summary, String detail) {

        public static final int MAX_SUMMARY = 500;
        public static final int MAX_DETAIL = 2000;
        private static final int MAX_PORTFOLIO_ID = 64;

        public Draft {
            if (at == null || action == null) {
                throw new DomainException("An audit entry needs a time and an action");
            }
            if (portfolioId == null || portfolioId.isBlank() || portfolioId.length() > MAX_PORTFOLIO_ID) {
                throw new DomainException("An audit entry needs a fund identifier of at most " + MAX_PORTFOLIO_ID + " characters");
            }
            verdict = cut(verdict, 40);
            summary = cut(summary, MAX_SUMMARY);
            detail = cut(detail, MAX_DETAIL);
        }

        private static String cut(String text, int max) {
            if (text == null) {
                return "";
            }
            return text.length() <= max ? text : text.substring(0, max);
        }
    }

    public static AuditEntry chain(long sequence, Draft draft, String previousHash) {
        return new AuditEntry(sequence, draft.at(), draft.action(), draft.portfolioId(), draft.verdict(), draft.sandbox(),
                draft.summary(), draft.detail(), previousHash, AuditHasher.hash(previousHash, draft));
    }

    public boolean isIntact() {
        return hash.equals(AuditHasher.hash(previousHash, at.toString(), action, portfolioId, verdict, sandbox, summary, detail));
    }
}
