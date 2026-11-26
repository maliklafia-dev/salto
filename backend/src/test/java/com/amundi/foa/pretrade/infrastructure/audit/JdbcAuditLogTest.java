package com.amundi.foa.pretrade.infrastructure.audit;

import static org.assertj.core.api.Assertions.assertThat;

import com.amundi.foa.pretrade.domain.audit.AuditAction;
import com.amundi.foa.pretrade.domain.audit.AuditEntry;
import com.amundi.foa.pretrade.domain.audit.AuditFilter;
import com.amundi.foa.pretrade.domain.audit.AuditIntegrity;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;

class JdbcAuditLogTest {

    private final DataSource dataSource = newDataSource();

    private static DataSource newDataSource() {
        JdbcDataSource source = new JdbcDataSource();
        source.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1");
        return source;
    }

    private static AuditEntry.Draft draft(String summary) {
        return new AuditEntry.Draft(Instant.parse("2026-10-30T09:00:00Z"), AuditAction.COMPLIANCE_CHECK, "FUND-1", "REJECTED",
                true, summary, "detail of " + summary);
    }

    private void execute(String sql) throws SQLException {
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            statement.executeUpdate(sql);
        }
    }

    @Test
    void entries_are_stored_and_read_back_most_recent_first_with_all_fields() {
        JdbcAuditLog log = new JdbcAuditLog(dataSource, 100);
        log.append(draft("first"));
        log.append(draft("second"));

        List<AuditEntry> entries = log.recent(AuditFilter.latest(10));

        assertThat(entries).extracting(AuditEntry::summary).containsExactly("second", "first");
        assertThat(entries.get(0).at()).isEqualTo(Instant.parse("2026-10-30T09:00:00Z"));
        assertThat(entries.get(0).action()).isEqualTo(AuditAction.COMPLIANCE_CHECK);
        assertThat(entries.get(0).sandbox()).isTrue();
        assertThat(entries.get(0).detail()).isEqualTo("detail of second");
        assertThat(entries.get(0).previousHash()).isEqualTo(entries.get(1).hash());
        assertThat(log.storage()).isEqualTo("h2");
    }

    @Test
    void entries_and_the_chain_survive_a_restart() {
        new JdbcAuditLog(dataSource, 100).append(draft("before restart"));

        JdbcAuditLog restarted = new JdbcAuditLog(dataSource, 100);
        restarted.append(draft("after restart"));

        assertThat(restarted.recent(AuditFilter.latest(10))).extracting(AuditEntry::summary)
                .containsExactly("after restart", "before restart");
        assertThat(restarted.verify().valid()).isTrue();
        assertThat(restarted.verify().checked()).isEqualTo(2);
    }

    @Test
    void filters_apply_in_the_database() {
        JdbcAuditLog log = new JdbcAuditLog(dataSource, 100);
        log.append(draft("a"));
        log.append(new AuditEntry.Draft(Instant.now(), AuditAction.SIMULATION, "FUND-2", "SIMULATED", false, "b", ""));

        assertThat(log.recent(AuditFilter.of("FUND-2", null, 10))).extracting(AuditEntry::summary).containsExactly("b");
        assertThat(log.recent(AuditFilter.of(null, AuditAction.COMPLIANCE_CHECK, 10))).extracting(AuditEntry::summary).containsExactly("a");
        assertThat(log.recent(AuditFilter.latest(1))).hasSize(1);
    }

    @Test
    void only_the_most_recent_entries_are_kept_and_the_chain_stays_valid() {
        JdbcAuditLog log = new JdbcAuditLog(dataSource, 5);
        for (int index = 1; index <= 8; index++) {
            log.append(draft("n" + index));
        }

        assertThat(log.recent(AuditFilter.latest(50))).extracting(AuditEntry::summary).containsExactly("n8", "n7", "n6", "n5", "n4");
        assertThat(log.verify().valid()).isTrue();
        assertThat(log.verify().checked()).isEqualTo(5);
    }

    @Test
    void an_altered_entry_is_detected() throws SQLException {
        JdbcAuditLog log = new JdbcAuditLog(dataSource, 100);
        log.append(draft("one"));
        log.append(draft("two"));
        log.append(draft("three"));

        execute("UPDATE AUDIT_ENTRY SET VERDICT = 'APPROVED' WHERE SUMMARY = 'two'");

        AuditIntegrity integrity = log.verify();
        assertThat(integrity.valid()).isFalse();
        assertThat(integrity.brokenAt()).isEqualTo(1);
    }

    @Test
    void an_entry_removed_from_the_middle_is_detected() throws SQLException {
        JdbcAuditLog log = new JdbcAuditLog(dataSource, 100);
        log.append(draft("one"));
        log.append(draft("two"));
        log.append(draft("three"));

        execute("DELETE FROM AUDIT_ENTRY WHERE SUMMARY = 'two'");

        assertThat(log.verify().valid()).isFalse();
    }

    @Test
    void text_with_sql_and_markup_is_stored_verbatim() {
        JdbcAuditLog log = new JdbcAuditLog(dataSource, 100);
        String hostile = "x'); DROP TABLE AUDIT_ENTRY; --<script>";
        log.append(draft(hostile));

        assertThat(log.recent(AuditFilter.latest(10))).extracting(AuditEntry::summary).containsExactly(hostile);
        assertThat(log.verify().valid()).isTrue();
    }
}
