package com.amundi.foa.pretrade.application.service;

import com.amundi.foa.pretrade.application.port.in.OrderRequest;
import com.amundi.foa.pretrade.domain.audit.AuditAction;
import com.amundi.foa.pretrade.domain.audit.AuditEntry;
import com.amundi.foa.pretrade.domain.port.AuditLog;
import java.time.Clock;
import java.util.List;
import java.util.stream.Collectors;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Records what the pre-trade use cases did. A failing store is reported to the operator and never to the caller,
 * so the journal can never block a pre-trade answer.
 */
public class AuditTrail {

    private static final Logger LOG = Logger.getLogger(AuditTrail.class.getName());

    private final AuditLog log;
    private final Clock clock;

    public AuditTrail(AuditLog log, Clock clock) {
        this.log = log;
        this.clock = clock;
    }

    public static AuditTrail disabled() {
        return new AuditTrail(null, null);
    }

    public boolean isEnabled() {
        return log != null;
    }

    public void record(AuditAction action, String portfolioId, String verdict, boolean sandbox, String summary, String detail) {
        if (!isEnabled()) {
            return;
        }
        try {
            log.append(new AuditEntry.Draft(clock.instant(), action, portfolioId, verdict, sandbox, summary, detail));
        } catch (RuntimeException failure) {
            LOG.log(Level.WARNING, "Audit entry could not be recorded: " + failure.getMessage(), failure);
        }
    }

    /** One line per order, as the caller expressed it. */
    public static String describe(List<OrderRequest> orders) {
        if (orders == null) {
            return "";
        }
        return orders.stream()
                .map(order -> order == null ? "-" : order.side() + " " + order.instrument() + " " + order.amountEur())
                .collect(Collectors.joining("; "));
    }

    public static int count(List<?> items) {
        return items == null ? 0 : items.size();
    }
}
