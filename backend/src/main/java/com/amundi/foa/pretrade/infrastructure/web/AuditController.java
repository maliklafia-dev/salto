package com.amundi.foa.pretrade.infrastructure.web;

import com.amundi.foa.pretrade.application.InvalidRequestException;
import com.amundi.foa.pretrade.application.port.in.AuditQuery;
import com.amundi.foa.pretrade.domain.audit.AuditAction;
import com.amundi.foa.pretrade.domain.audit.AuditFilter;
import com.amundi.foa.pretrade.infrastructure.audit.AuditCsvWriter;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Locale;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Read-only access to the pre-trade journal.
 */
@RestController
@RequestMapping("/api/audit")
public class AuditController {

    private static final MediaType CSV = new MediaType("text", "csv", java.nio.charset.StandardCharsets.UTF_8);

    private final AuditQuery journal;

    public AuditController(AuditQuery journal) {
        this.journal = journal;
    }

    @GetMapping
    public AuditView list(@RequestParam(required = false) String portfolioId,
                          @RequestParam(required = false) String action,
                          @RequestParam(defaultValue = "" + AuditFilter.DEFAULT_LIMIT) String limit) {
        return AuditView.of(journal.journal(AuditFilter.of(portfolioId, parse(action), parseLimit(limit))));
    }

    @GetMapping("/export")
    public ResponseEntity<?> export(@RequestParam(defaultValue = "csv") String format,
                                    @RequestParam(required = false) String portfolioId,
                                    @RequestParam(required = false) String action,
                                    @RequestParam(defaultValue = "" + AuditFilter.MAX_LIMIT) String limit) {
        boolean csv = "csv".equalsIgnoreCase(format);
        if (!csv && !"json".equalsIgnoreCase(format)) {
            throw new InvalidRequestException("Export format must be csv or json");
        }
        AuditQuery.AuditJournal result = journal.journal(AuditFilter.of(portfolioId, parse(action), parseLimit(limit)));
        String filename = "audit-journal-" + LocalDate.now(ZoneOffset.UTC) + (csv ? ".csv" : ".json");
        ResponseEntity.BodyBuilder response = ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .header("X-Audit-Integrity", result.integrity().valid() ? "valid" : "broken");
        if (csv) {
            return response.contentType(CSV).body(AuditCsvWriter.write(result.entries()));
        }
        return response.contentType(MediaType.APPLICATION_JSON).body(AuditView.of(result));
    }

    private static AuditAction parse(String action) {
        if (action == null || action.isBlank()) {
            return null;
        }
        try {
            return AuditAction.valueOf(action.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException unknown) {
            throw new InvalidRequestException("Unknown action. Allowed: " + Arrays.toString(AuditAction.values()));
        }
    }

    private static int parseLimit(String limit) {
        try {
            return Integer.parseInt(limit.strip());
        } catch (NumberFormatException notANumber) {
            throw new InvalidRequestException("The page size must be a whole number");
        }
    }
}
