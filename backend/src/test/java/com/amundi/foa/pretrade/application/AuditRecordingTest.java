package com.amundi.foa.pretrade.application;

import static com.amundi.foa.pretrade.application.ApplicationFixture.PORTFOLIO;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.amundi.foa.pretrade.application.port.in.OrderRequest;
import com.amundi.foa.pretrade.application.port.in.ScenarioRequest;
import com.amundi.foa.pretrade.application.service.AuditTrail;
import com.amundi.foa.pretrade.application.service.CapacityService;
import com.amundi.foa.pretrade.application.service.PreTradeService;
import com.amundi.foa.pretrade.application.service.ScenarioComparisonService;
import com.amundi.foa.pretrade.domain.audit.AuditAction;
import com.amundi.foa.pretrade.domain.audit.AuditEntry;
import com.amundi.foa.pretrade.domain.audit.AuditFilter;
import com.amundi.foa.pretrade.domain.capacity.CapacityEngine;
import com.amundi.foa.pretrade.domain.compliance.ComplianceEngine;
import com.amundi.foa.pretrade.domain.compliance.MandateOverrides;
import com.amundi.foa.pretrade.domain.order.ComplianceNotApprovedException;
import com.amundi.foa.pretrade.domain.order.OrderDraftFactory;
import com.amundi.foa.pretrade.domain.scenario.ScenarioAnalyzer;
import com.amundi.foa.pretrade.infrastructure.audit.InMemoryAuditLog;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class AuditRecordingTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-10-30T09:00:00Z"), ZoneOffset.UTC);

    private final ApplicationFixture fixture = new ApplicationFixture();
    private final InMemoryAuditLog log = new InMemoryAuditLog(100);
    private final AuditTrail trail = new AuditTrail(log, CLOCK);
    private final ComplianceEngine compliance = new ComplianceEngine(fixture.lookThrough, fixture.catalog);
    private final PreTradeService preTrade = new PreTradeService(fixture.loader, fixture.translator, fixture.simulation,
            compliance, new OrderDraftFactory(fixture.catalog, CLOCK, () -> "DRAFT-1"), trail);
    private final List<OrderRequest> tooBig = List.of(new OrderRequest("BUY", "Alpha", new BigDecimal("10000000"), null));
    private final List<OrderRequest> fitting = List.of(new OrderRequest("BUY", "Alpha", new BigDecimal("5000000"), null));

    private List<AuditEntry> entries() {
        return log.recent(AuditFilter.latest(50));
    }

    @Test
    void a_simulation_is_recorded_with_the_orders() {
        preTrade.simulate(PORTFOLIO, fitting);

        assertThat(entries()).singleElement().satisfies(entry -> {
            assertThat(entry.action()).isEqualTo(AuditAction.SIMULATION);
            assertThat(entry.portfolioId()).isEqualTo(PORTFOLIO);
            assertThat(entry.detail()).contains("BUY").contains("Alpha").contains("5000000");
        });
    }

    @Test
    void a_compliance_check_records_the_verdict_and_flags_the_sandbox() {
        preTrade.check(PORTFOLIO, tooBig, MandateOverrides.none());
        preTrade.check(PORTFOLIO, tooBig, MandateOverrides.of(Map.of("issuerLimit", new BigDecimal("50"))));

        List<AuditEntry> recorded = entries();
        assertThat(recorded).extracting(AuditEntry::verdict).containsExactly("APPROVED", "REJECTED");
        assertThat(recorded).extracting(AuditEntry::sandbox).containsExactly(true, false);
        assertThat(recorded).allSatisfy(entry -> assertThat(entry.action()).isEqualTo(AuditAction.COMPLIANCE_CHECK));
    }

    @Test
    void an_order_draft_is_recorded_and_so_is_a_refusal() {
        preTrade.prepare(PORTFOLIO, fitting);
        assertThatThrownBy(() -> preTrade.prepare(PORTFOLIO, tooBig)).isInstanceOf(ComplianceNotApprovedException.class);

        List<AuditEntry> recorded = entries();
        assertThat(recorded).extracting(AuditEntry::action).containsExactly(AuditAction.ORDER_DRAFT_REFUSED, AuditAction.ORDER_DRAFT);
        assertThat(recorded.get(0).verdict()).isEqualTo("REJECTED");
        assertThat(recorded.get(1).verdict()).isEqualTo("DRAFT");
    }

    @Test
    void a_maximum_size_search_is_recorded_with_its_outcome() {
        CapacityService capacity = new CapacityService(fixture.loader, fixture.translator, new CapacityEngine(compliance), trail);

        capacity.findMax(PORTFOLIO, tooBig, MandateOverrides.none());

        assertThat(entries()).singleElement().satisfies(entry -> {
            assertThat(entry.action()).isEqualTo(AuditAction.CAPACITY_SEARCH);
            assertThat(entry.verdict()).isEqualTo("REDUCED");
            assertThat(entry.sandbox()).isFalse();
        });
    }

    @Test
    void a_scenario_comparison_is_recorded_with_the_number_of_approved_scenarios() {
        ScenarioComparisonService scenarios = new ScenarioComparisonService(fixture.loader, fixture.translator,
                new ScenarioAnalyzer(fixture.simulation, compliance), trail);

        scenarios.compare(PORTFOLIO, List.of(new ScenarioRequest("Fits", fitting), new ScenarioRequest("Too big", tooBig)),
                MandateOverrides.none());

        assertThat(entries()).singleElement().satisfies(entry -> {
            assertThat(entry.action()).isEqualTo(AuditAction.SCENARIO_COMPARISON);
            assertThat(entry.verdict()).isEqualTo("1/2 APPROVED");
        });
    }

    @Test
    void services_built_without_a_trail_answer_as_before_and_record_nothing() {
        assertThat(fixture.preTrade.check(PORTFOLIO, tooBig, MandateOverrides.none()).isApproved()).isFalse();
        assertThat(entries()).isEmpty();
    }
}
