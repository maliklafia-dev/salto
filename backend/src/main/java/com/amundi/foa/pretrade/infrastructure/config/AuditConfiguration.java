package com.amundi.foa.pretrade.infrastructure.config;

import com.amundi.foa.pretrade.application.port.in.AuditQuery;
import com.amundi.foa.pretrade.application.service.AuditService;
import com.amundi.foa.pretrade.application.service.AuditTrail;
import com.amundi.foa.pretrade.domain.port.AuditLog;
import com.amundi.foa.pretrade.infrastructure.audit.InMemoryAuditLog;
import com.amundi.foa.pretrade.infrastructure.audit.JdbcAuditLog;
import java.time.Clock;
import org.h2.jdbcx.JdbcDataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Wires the pre-trade journal: an embedded H2 file by default, memory when the file cannot be opened, nothing when
 * the journal is switched off.
 */
@Configuration
public class AuditConfiguration {

    private static final Logger LOG = LoggerFactory.getLogger(AuditConfiguration.class);

    @Bean
    AuditLog auditLog(@Value("${copilot.audit.enabled:true}") boolean enabled,
                      @Value("${copilot.audit.url:jdbc:h2:file:./data/audit;DB_CLOSE_DELAY=-1}") String url,
                      @Value("${copilot.audit.retention:5000}") int retention) {
        if (!enabled) {
            return new InMemoryAuditLog(1);
        }
        try {
            JdbcDataSource dataSource = new JdbcDataSource();
            dataSource.setURL(url);
            return new JdbcAuditLog(dataSource, retention);
        } catch (RuntimeException failure) {
            LOG.warn("Audit database unavailable, the journal is kept in memory and lost at shutdown: {}", failure.getMessage());
            return new InMemoryAuditLog(retention);
        }
    }

    @Bean
    AuditTrail auditTrail(AuditLog auditLog, @Value("${copilot.audit.enabled:true}") boolean enabled) {
        return enabled ? new AuditTrail(auditLog, Clock.systemUTC()) : AuditTrail.disabled();
    }

    @Bean
    AuditQuery auditQuery(AuditLog auditLog, @Value("${copilot.audit.enabled:true}") boolean enabled) {
        return new AuditService(auditLog, enabled);
    }
}
