package com.amundi.foa.pretrade.infrastructure.audit;

import com.amundi.foa.pretrade.domain.audit.AuditEntry;
import com.amundi.foa.pretrade.domain.audit.AuditFilter;
import com.amundi.foa.pretrade.domain.audit.AuditIntegrity;
import com.amundi.foa.pretrade.domain.port.AuditLog;
import java.util.ArrayList;
import java.util.List;

public class InMemoryAuditLog implements AuditLog {

    private final int retention;
    private final List<AuditEntry> entries = new ArrayList<>();
    private long nextSequence = 1;

    public InMemoryAuditLog(int retention) {
        this.retention = retention;
    }

    @Override
    public synchronized AuditEntry append(AuditEntry.Draft draft) {
        String previous = entries.isEmpty() ? AuditEntry.GENESIS_HASH : entries.get(entries.size() - 1).hash();
        AuditEntry entry = AuditEntry.chain(nextSequence++, draft, previous);
        entries.add(entry);
        if (entries.size() > retention) {
            entries.remove(0);
        }
        return entry;
    }

    @Override
    public synchronized List<AuditEntry> recent(AuditFilter filter) {
        List<AuditEntry> result = new ArrayList<>();
        for (int index = entries.size() - 1; index >= 0 && result.size() < filter.limit(); index--) {
            if (filter.matches(entries.get(index))) {
                result.add(entries.get(index));
            }
        }
        return result;
    }

    @Override
    public synchronized AuditIntegrity verify() {
        return ChainVerifier.verify(entries);
    }

    @Override
    public String storage() {
        return "memory";
    }
}
