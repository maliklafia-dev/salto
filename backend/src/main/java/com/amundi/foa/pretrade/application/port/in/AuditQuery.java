package com.amundi.foa.pretrade.application.port.in;

import com.amundi.foa.pretrade.domain.audit.AuditEntry;
import com.amundi.foa.pretrade.domain.audit.AuditFilter;
import com.amundi.foa.pretrade.domain.audit.AuditIntegrity;
import java.util.List;

public interface AuditQuery {

    AuditJournal journal(AuditFilter filter);

    record AuditStatus(boolean enabled, String storage) {
    }

    record AuditJournal(AuditStatus status, AuditIntegrity integrity, List<AuditEntry> entries) {
    }
}
