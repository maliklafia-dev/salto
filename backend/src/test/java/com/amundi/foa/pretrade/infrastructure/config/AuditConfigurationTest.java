package com.amundi.foa.pretrade.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.amundi.foa.pretrade.application.port.in.AuditQuery;
import com.amundi.foa.pretrade.application.service.AuditTrail;
import com.amundi.foa.pretrade.domain.audit.AuditAction;
import com.amundi.foa.pretrade.domain.audit.AuditFilter;
import com.amundi.foa.pretrade.domain.port.AuditLog;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class AuditConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner().withUserConfiguration(AuditConfiguration.class);

    @Test
    void by_default_the_journal_is_stored_in_an_embedded_database() {
        runner.withPropertyValues("copilot.audit.url=jdbc:h2:mem:audit-config-default;DB_CLOSE_DELAY=-1").run(context -> {
            assertThat(context.getBean(AuditLog.class).storage()).isEqualTo("h2");
            assertThat(context.getBean(AuditTrail.class).isEnabled()).isTrue();
        });
    }

    @Test
    void entries_written_to_a_file_database_are_there_after_a_restart(@TempDir Path folder) {
        String url = "copilot.audit.url=jdbc:h2:file:" + folder.resolve("audit").toAbsolutePath() + ";DB_CLOSE_DELAY=-1";
        runner.withPropertyValues(url).run(context ->
                context.getBean(AuditTrail.class).record(AuditAction.SIMULATION, "FUND-1", "SIMULATED", false, "kept", ""));

        runner.withPropertyValues(url).run(context ->
                assertThat(context.getBean(AuditQuery.class).journal(AuditFilter.latest(10)).entries()).hasSize(1));
    }

    @Test
    void an_unreachable_database_falls_back_to_memory() {
        runner.withPropertyValues("copilot.audit.url=jdbc:h2:tcp://localhost:1/none").run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getBean(AuditLog.class).storage()).isEqualTo("memory");
            assertThat(context.getBean(AuditTrail.class).isEnabled()).isTrue();
        });
    }

    @Test
    void a_disabled_journal_records_nothing_and_says_so() {
        runner.withPropertyValues("copilot.audit.enabled=false").run(context -> {
            assertThat(context.getBean(AuditTrail.class).isEnabled()).isFalse();
            assertThat(context.getBean(AuditQuery.class).journal(AuditFilter.latest(10)).status().enabled()).isFalse();
        });
    }
}
