package com.amundi.foa.pretrade.infrastructure.web;

import com.amundi.foa.pretrade.application.port.in.AuditQuery;
import com.amundi.foa.pretrade.domain.audit.AuditEntry;
import java.util.List;

/**
 * JSON shape of the journal.
 */
public record AuditView(Status status, Integrity integrity, List<Entry> entries) {

    public record Status(boolean enabled, String storage) {
    }

    public record Integrity(boolean valid, int checked, int brokenAt) {
    }

    public record Entry(long sequence, String at, String action, String portfolioId, String verdict, boolean sandbox,
                        String summary, String detail, String hash) {
    }

    static AuditView of(AuditQuery.AuditJournal journal) {
        return new AuditView(
                new Status(journal.status().enabled(), journal.status().storage()),
                new Integrity(journal.integrity().valid(), journal.integrity().checked(), journal.integrity().brokenAt()),
                journal.entries().stream().map(AuditView::entry).toList());
    }

    private static Entry entry(AuditEntry entry) {
        return new Entry(entry.sequence(), entry.at().toString(), entry.action().name(), entry.portfolioId(), entry.verdict(),
                entry.sandbox(), entry.summary(), entry.detail(), entry.hash());
    }
}
