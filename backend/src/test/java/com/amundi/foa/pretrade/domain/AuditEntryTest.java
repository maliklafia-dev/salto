package com.amundi.foa.pretrade.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.amundi.foa.pretrade.domain.audit.AuditAction;
import com.amundi.foa.pretrade.domain.audit.AuditEntry;
import com.amundi.foa.pretrade.domain.audit.AuditFilter;
import com.amundi.foa.pretrade.domain.model.DomainException;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class AuditEntryTest {

    private static final Instant AT = Instant.parse("2026-10-30T09:00:00Z");

    private static AuditEntry.Draft draft(String summary) {
        return new AuditEntry.Draft(AT, AuditAction.COMPLIANCE_CHECK, "FUND-1", "REJECTED", false, summary, "BUY Alpha 10000000");
    }

    @Test
    void an_entry_is_chained_to_the_hash_of_the_previous_one() {
        AuditEntry first = AuditEntry.chain(1, draft("first"), AuditEntry.GENESIS_HASH);
        AuditEntry second = AuditEntry.chain(2, draft("second"), first.hash());

        assertThat(first.hash()).hasSize(64).isNotEqualTo(second.hash());
        assertThat(second.previousHash()).isEqualTo(first.hash());
        assertThat(first.isIntact()).isTrue();
        assertThat(second.isIntact()).isTrue();
    }

    @Test
    void the_same_content_after_a_different_previous_entry_gives_a_different_hash() {
        AuditEntry afterGenesis = AuditEntry.chain(1, draft("same"), AuditEntry.GENESIS_HASH);
        AuditEntry afterOther = AuditEntry.chain(1, draft("same"), "a".repeat(64));

        assertThat(afterGenesis.hash()).isNotEqualTo(afterOther.hash());
    }

    @Test
    void an_altered_entry_is_no_longer_intact() {
        AuditEntry original = AuditEntry.chain(1, draft("original"), AuditEntry.GENESIS_HASH);
        AuditEntry altered = new AuditEntry(original.sequence(), original.at(), original.action(), original.portfolioId(),
                "APPROVED", original.sandbox(), original.summary(), original.detail(), original.previousHash(), original.hash());

        assertThat(altered.isIntact()).isFalse();
    }

    @Test
    void long_texts_are_cut_and_missing_texts_become_empty() {
        AuditEntry.Draft longDraft = new AuditEntry.Draft(AT, AuditAction.SIMULATION, "FUND-1", "SIMULATED", false,
                "s".repeat(900), "d".repeat(5000));
        AuditEntry.Draft emptyDraft = new AuditEntry.Draft(AT, AuditAction.SIMULATION, "FUND-1", null, false, null, null);

        assertThat(longDraft.summary()).hasSize(AuditEntry.Draft.MAX_SUMMARY);
        assertThat(longDraft.detail()).hasSize(AuditEntry.Draft.MAX_DETAIL);
        assertThat(emptyDraft.summary()).isEmpty();
        assertThat(emptyDraft.detail()).isEmpty();
        assertThat(emptyDraft.verdict()).isEmpty();
    }

    @Test
    void an_entry_needs_a_time_an_action_and_a_fund() {
        assertThatThrownBy(() -> new AuditEntry.Draft(null, AuditAction.SIMULATION, "FUND-1", "", false, "", "")).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> new AuditEntry.Draft(AT, null, "FUND-1", "", false, "", "")).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> new AuditEntry.Draft(AT, AuditAction.SIMULATION, " ", "", false, "", "")).isInstanceOf(DomainException.class);
    }

    @Test
    void the_filter_keeps_a_bounded_page_size_and_matches_fund_and_action() {
        AuditEntry entry = AuditEntry.chain(1, draft("x"), AuditEntry.GENESIS_HASH);

        assertThat(AuditFilter.latest(10).limit()).isEqualTo(10);
        assertThat(AuditFilter.of("FUND-1", AuditAction.COMPLIANCE_CHECK, 5).matches(entry)).isTrue();
        assertThat(AuditFilter.of("FUND-2", null, 5).matches(entry)).isFalse();
        assertThat(AuditFilter.of(null, AuditAction.SIMULATION, 5).matches(entry)).isFalse();
        assertThatThrownBy(() -> AuditFilter.latest(0)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> AuditFilter.latest(AuditFilter.MAX_LIMIT + 1)).isInstanceOf(DomainException.class);
    }
}
