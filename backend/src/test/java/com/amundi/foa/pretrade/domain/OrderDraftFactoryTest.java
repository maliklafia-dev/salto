package com.amundi.foa.pretrade.domain;

import static com.amundi.foa.pretrade.domain.MarketFixture.BRAVO;
import static com.amundi.foa.pretrade.domain.MarketFixture.CHARLIE;
import static com.amundi.foa.pretrade.domain.MarketFixture.PORTFOLIO_ID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.amundi.foa.pretrade.domain.compliance.ComplianceReport;
import com.amundi.foa.pretrade.domain.compliance.RuleResult;
import com.amundi.foa.pretrade.domain.model.Money;
import com.amundi.foa.pretrade.domain.model.ProposedOrder;
import com.amundi.foa.pretrade.domain.model.Side;
import com.amundi.foa.pretrade.domain.order.ComplianceNotApprovedException;
import com.amundi.foa.pretrade.domain.order.DraftLine;
import com.amundi.foa.pretrade.domain.order.OrderDraft;
import com.amundi.foa.pretrade.domain.order.OrderDraftFactory;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;

class OrderDraftFactoryTest {

    private static final Instant NOW = Instant.parse("2026-10-30T09:00:00Z");

    private final OrderDraftFactory factory = new OrderDraftFactory(
            MarketFixture.catalog(), Clock.fixed(NOW, ZoneOffset.UTC), () -> "DRAFT-1");

    private final List<ProposedOrder> orders = List.of(
            ProposedOrder.sell(CHARLIE, Money.millions("10")),
            new ProposedOrder(Side.BUY, BRAVO, Money.eur("1000020"), Money.eur("49.50")));

    @Test
    void an_approved_reallocation_becomes_a_draft_with_whole_quantities() {
        ComplianceReport approved = ComplianceReport.of(PORTFOLIO_ID, "mandate",
                List.of(new RuleResult("RULE", "rule", true, "ok")));

        OrderDraft draft = factory.create(PORTFOLIO_ID, orders, approved);

        assertThat(draft.draftId()).isEqualTo("DRAFT-1");
        assertThat(draft.createdAt()).isEqualTo(NOW);
        assertThat(draft.status()).isEqualTo("DRAFT");
        assertThat(draft.lines()).hasSize(2);
        DraftLine sell = draft.lines().get(0);
        assertThat(sell.side()).isEqualTo(Side.SELL);
        assertThat(sell.instrumentName()).isEqualTo("Charlie SA");
        assertThat(sell.quantity()).isEqualTo(500_000);
        assertThat(sell.estimatedAmount()).isEqualTo(Money.millions("10"));
        assertThat(sell.limitPrice()).isNull();
        DraftLine buy = draft.lines().get(1);
        assertThat(buy.quantity()).isEqualTo(20_000);
        assertThat(buy.estimatedAmount()).isEqualTo(Money.eur("1000000"));
        assertThat(buy.limitPrice()).isEqualTo(Money.eur("49.50"));
    }

    @Test
    void a_rejected_reallocation_never_becomes_a_draft() {
        ComplianceReport rejected = ComplianceReport.of(PORTFOLIO_ID, "mandate",
                List.of(new RuleResult("ISSUER_CONCENTRATION", "rule", false, "too much")));

        assertThatThrownBy(() -> factory.create(PORTFOLIO_ID, orders, rejected))
                .isInstanceOf(ComplianceNotApprovedException.class)
                .hasMessageContaining("ISSUER_CONCENTRATION");
    }
}
