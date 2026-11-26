package com.amundi.foa.pretrade.application.copilot;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;

class CapabilityRegistryTest {

    private static final AgentId MARKET = new AgentId("market");

    private final CapabilityRegistry registry = new CapabilityRegistry(List.of(
            new CapabilityDescriptor("get_mandate_cockpit", AgentId.COMPLIANCE, "Mandate gauges"),
            new CapabilityDescriptor("check_pretrade_compliance", AgentId.COMPLIANCE, "Pre-trade rules"),
            new CapabilityDescriptor("get_quotes", MARKET, "Quotes")));

    @Test
    void capabilities_keep_their_registration_order() {
        assertThat(registry.ids()).containsExactly("get_mandate_cockpit", "check_pretrade_compliance", "get_quotes");
    }

    @Test
    void an_agent_only_owns_its_own_capabilities() {
        assertThat(registry.ownedBy(AgentId.COMPLIANCE)).extracting(CapabilityDescriptor::id)
                .containsExactly("get_mandate_cockpit", "check_pretrade_compliance");
        assertThat(registry.ownedBy(MARKET)).extracting(CapabilityDescriptor::id).containsExactly("get_quotes");
    }

    @Test
    void a_capability_is_found_by_its_id_and_unknown_ids_are_absent() {
        assertThat(registry.find("get_quotes")).isPresent();
        assertThat(registry.find("delete_everything")).isEmpty();
    }

    @Test
    void duplicate_capability_ids_are_refused() {
        assertThatThrownBy(() -> new CapabilityRegistry(List.of(
                new CapabilityDescriptor("get_quotes", MARKET, "a"),
                new CapabilityDescriptor("get_quotes", AgentId.COMPLIANCE, "b"))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("get_quotes");
    }
}
