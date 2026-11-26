package com.amundi.foa.pretrade.domain.port;

import com.amundi.foa.pretrade.domain.audit.AuditEntry;
import com.amundi.foa.pretrade.domain.audit.AuditFilter;
import com.amundi.foa.pretrade.domain.audit.AuditIntegrity;
import java.util.List;

/**
 * Append-only store of the pre-trade journal.
 */
public interface AuditLog {

    AuditEntry append(AuditEntry.Draft draft);

    /** Most recent entries first. */
    List<AuditEntry> recent(AuditFilter filter);

    AuditIntegrity verify();

    /** Short name of the storage technology, shown in the journal status. */
    String storage();
}
