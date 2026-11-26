package com.amundi.foa.pretrade.infrastructure.audit;

import com.amundi.foa.pretrade.domain.audit.AuditEntry;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Renders the journal as CSV. Cells that a spreadsheet would read as a formula are prefixed with an apostrophe.
 */
public final class AuditCsvWriter {

    private static final String HEADER = "time,action,portfolio,verdict,sandbox,summary,detail,hash";
    private static final String FORMULA_STARTS = "=+-@\t\r";

    private AuditCsvWriter() {
    }

    public static String write(List<AuditEntry> entries) {
        return Stream.concat(Stream.of(HEADER), entries.stream().map(AuditCsvWriter::line))
                .collect(Collectors.joining("\n", "", "\n"));
    }

    private static String line(AuditEntry entry) {
        return String.join(",", cell(entry.at().toString()), cell(entry.action().name()), cell(entry.portfolioId()),
                cell(entry.verdict()), cell(String.valueOf(entry.sandbox())), cell(entry.summary()), cell(entry.detail()),
                cell(entry.hash()));
    }

    private static String cell(String value) {
        String safe = !value.isEmpty() && FORMULA_STARTS.indexOf(value.charAt(0)) >= 0 ? "'" + value : value;
        boolean needsQuotes = safe.contains(",") || safe.contains("\"") || safe.contains("\n") || safe.contains("\r");
        return needsQuotes ? "\"" + safe.replace("\"", "\"\"") + "\"" : safe;
    }
}
