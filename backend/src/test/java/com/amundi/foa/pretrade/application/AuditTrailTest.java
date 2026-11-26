package com.amundi.foa.pretrade.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.amundi.foa.pretrade.application.port.in.AuditQuery;
import com.amundi.foa.pretrade.application.service.AuditService;
import com.amundi.foa.pretrade.application.service.AuditTrail;
import com.amundi.foa.pretrade.domain.audit.AuditAction;
import com.amundi.foa.pretrade.domain.audit.AuditEntry;
import com.amundi.foa.pretrade.domain.audit.AuditFilter;
import com.amundi.foa.pretrade.domain.audit.AuditIntegrity;
import com.amundi.foa.pretrade.domain.port.AuditLog;
import com.amundi.foa.pretrade.infrastructure.audit.InMemoryAuditLog;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;

class AuditTrailTest {

    private final Clock clock = Clock.fixed(Instant.parse("2026-10-30T09:00:00Z"), ZoneOffset.UTC);
    private final InMemoryAuditLog log = new InMemoryAuditLog(100);
    private final AuditTrail trail = new AuditTrail(log, clock);
    private final AuditService service = new AuditService(log, true);

    @Test
    void entries_come_back_most_recent_first_with_their_content() {
        trail.record(AuditAction.SIMULATION, "FUND-1", "SIMULATED", false, "first", "d1");
        trail.record(AuditAction.COMPLIANCE_CHECK, "FUND-2", "REJECTED", true, "second", "d2");

        List<AuditEntry> entries = service.journal(AuditFilter.latest(10)).entries();

        assertThat(entries).extracting(AuditEntry::summary).containsExactly("second", "first");
        assertThat(entries.get(0).sandbox()).isTrue();
        assertThat(entries.get(0).verdict()).isEqualTo("REJECTED");
        assertThat(entries.get(0).at()).isEqualTo(Instant.parse("2026-10-30T09:00:00Z"));
    }

    @Test
    void the_journal_is_filtered_by_fund_and_action_and_bounded_by_the_limit() {
        trail.record(AuditAction.SIMULATION, "FUND-1", "SIMULATED", false, "a", "");
        trail.record(AuditAction.COMPLIANCE_CHECK, "FUND-1", "APPROVED", false, "b", "");
        trail.record(AuditAction.COMPLIANCE_CHECK, "FUND-2", "APPROVED", false, "c", "");

        assertThat(service.journal(AuditFilter.of("FUND-1", null, 10)).entries()).hasSize(2);
        assertThat(service.journal(AuditFilter.of(null, AuditAction.COMPLIANCE_CHECK, 10)).entries()).hasSize(2);
        assertThat(service.journal(AuditFilter.of("FUND-1", AuditAction.SIMULATION, 10)).entries()).extracting(AuditEntry::summary).containsExactly("a");
        assertThat(service.journal(AuditFilter.latest(1)).entries()).hasSize(1);
    }

    @Test
    void a_failing_store_never_reaches_the_caller() {
        AuditTrail failing = new AuditTrail(new FailingLog(), clock);

        failing.record(AuditAction.SIMULATION, "FUND-1", "SIMULATED", false, "x", "");

        assertThat(failing.isEnabled()).isTrue();
    }

    @Test
    void a_disabled_trail_records_nothing() {
        AuditTrail disabled = AuditTrail.disabled();

        disabled.record(AuditAction.SIMULATION, "FUND-1", "SIMULATED", false, "x", "");

        assertThat(disabled.isEnabled()).isFalse();
        assertThat(service.journal(AuditFilter.latest(10)).entries()).isEmpty();
    }

    @Test
    void the_integrity_is_valid_for_untouched_entries_and_reports_the_status() {
        trail.record(AuditAction.SIMULATION, "FUND-1", "SIMULATED", false, "a", "");
        trail.record(AuditAction.SIMULATION, "FUND-1", "SIMULATED", false, "b", "");

        AuditQuery.AuditJournal journal = service.journal(AuditFilter.latest(10));

        assertThat(journal.integrity().valid()).isTrue();
        assertThat(journal.integrity().checked()).isEqualTo(2);
        assertThat(journal.status().enabled()).isTrue();
        assertThat(journal.status().storage()).isEqualTo("memory");
    }

    @Test
    void a_disabled_journal_answers_empty_and_says_so() {
        AuditQuery.AuditJournal journal = new AuditService(log, false).journal(AuditFilter.latest(10));

        assertThat(journal.status().enabled()).isFalse();
        assertThat(journal.entries()).isEmpty();
    }

    @Test
    void the_memory_store_keeps_only_its_most_recent_entries() {
        InMemoryAuditLog small = new InMemoryAuditLog(3);
        AuditTrail smallTrail = new AuditTrail(small, clock);
        for (int index = 1; index <= 5; index++) {
            smallTrail.record(AuditAction.SIMULATION, "FUND-1", "SIMULATED", false, "n" + index, "");
        }

        assertThat(small.recent(AuditFilter.latest(10))).extracting(AuditEntry::summary).containsExactly("n5", "n4", "n3");
        assertThat(small.verify().valid()).isTrue();
    }

    private static final class FailingLog implements AuditLog {
        @Override
        public AuditEntry append(AuditEntry.Draft draft) {
            throw new IllegalStateException("store down");
        }

        @Override
        public List<AuditEntry> recent(AuditFilter filter) {
            throw new IllegalStateException("store down");
        }

        @Override
        public AuditIntegrity verify() {
            throw new IllegalStateException("store down");
        }

        @Override
        public String storage() {
            return "failing";
        }
    }
}
