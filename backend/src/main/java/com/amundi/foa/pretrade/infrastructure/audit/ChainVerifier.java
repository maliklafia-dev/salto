package com.amundi.foa.pretrade.infrastructure.audit;

import com.amundi.foa.pretrade.domain.audit.AuditEntry;
import com.amundi.foa.pretrade.domain.audit.AuditIntegrity;
import java.util.List;

final class ChainVerifier {

    private ChainVerifier() {
    }

    /** Checks entries oldest first: each hash matches its content and each entry points at the one before. */
    static AuditIntegrity verify(List<AuditEntry> oldestFirst) {
        for (int position = 0; position < oldestFirst.size(); position++) {
            AuditEntry entry = oldestFirst.get(position);
            boolean linked = position == 0 || entry.previousHash().equals(oldestFirst.get(position - 1).hash());
            if (!entry.isIntact() || !linked) {
                return new AuditIntegrity(false, oldestFirst.size(), position);
            }
        }
        return new AuditIntegrity(true, oldestFirst.size(), -1);
    }
}
