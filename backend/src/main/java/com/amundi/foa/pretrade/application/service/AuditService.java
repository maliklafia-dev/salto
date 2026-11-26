package com.amundi.foa.pretrade.application.service;

import com.amundi.foa.pretrade.application.port.in.AuditQuery;
import com.amundi.foa.pretrade.domain.audit.AuditFilter;
import com.amundi.foa.pretrade.domain.audit.AuditIntegrity;
import com.amundi.foa.pretrade.domain.port.AuditLog;
import java.util.List;
import java.util.Objects;

public class AuditService implements AuditQuery {

    private final AuditLog log;
    private final boolean enabled;

    public AuditService(AuditLog log, boolean enabled) {
        this.log = Objects.requireNonNull(log, "log");
        this.enabled = enabled;
    }

    @Override
    public AuditJournal journal(AuditFilter filter) {
        if (!enabled) {
            return new AuditJournal(new AuditStatus(false, log.storage()), new AuditIntegrity(true, 0, -1), List.of());
        }
        return new AuditJournal(new AuditStatus(true, log.storage()), log.verify(), log.recent(filter));
    }
}
