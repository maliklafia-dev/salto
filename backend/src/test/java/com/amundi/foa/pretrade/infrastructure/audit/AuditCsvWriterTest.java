package com.amundi.foa.pretrade.infrastructure.audit;

import static org.assertj.core.api.Assertions.assertThat;

import com.amundi.foa.pretrade.domain.audit.AuditAction;
import com.amundi.foa.pretrade.domain.audit.AuditEntry;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class AuditCsvWriterTest {

    private static AuditEntry entry(String summary, String detail) {
        return AuditEntry.chain(1, new AuditEntry.Draft(Instant.parse("2026-10-30T09:00:00Z"), AuditAction.COMPLIANCE_CHECK,
                "FUND-1", "REJECTED", true, summary, detail), AuditEntry.GENESIS_HASH);
    }

    @Test
    void the_file_starts_with_a_header_and_holds_one_line_per_entry() {
        String csv = AuditCsvWriter.write(List.of(entry("Checked 1 order", "BUY Alpha 100")));

        List<String> lines = csv.lines().toList();
        assertThat(lines.get(0)).isEqualTo("time,action,portfolio,verdict,sandbox,summary,detail,hash");
        assertThat(lines).hasSize(2);
        assertThat(lines.get(1)).startsWith("2026-10-30T09:00:00Z,COMPLIANCE_CHECK,FUND-1,REJECTED,true,Checked 1 order,BUY Alpha 100,");
    }

    @Test
    void cells_with_separators_quotes_or_line_breaks_are_quoted() {
        String csv = AuditCsvWriter.write(List.of(entry("a, b", "say \"hi\"\nsecond line")));

        assertThat(csv).contains("\"a, b\"").contains("\"say \"\"hi\"\"\nsecond line\"");
    }

    @Test
    void cells_starting_with_a_formula_character_are_neutralised() {
        for (String payload : List.of("=HYPERLINK(\"http://x\")", "+1+1", "-2+3", "@SUM(A1)", "\tcmd", "\rcmd")) {
            String csv = AuditCsvWriter.write(List.of(entry(payload, "")));

            assertThat(csv).as(payload).contains("'" + payload.charAt(0));
            assertThat(csv.lines().skip(1).findFirst().orElseThrow()).doesNotContain(",=").doesNotContain(",+").doesNotContain(",@");
        }
    }

    @Test
    void text_that_does_not_start_with_a_formula_character_is_left_alone() {
        assertThat(AuditCsvWriter.write(List.of(entry("Checked 5-year view", "")))).contains(",Checked 5-year view,");
    }
}
