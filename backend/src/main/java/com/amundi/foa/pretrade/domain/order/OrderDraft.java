package com.amundi.foa.pretrade.domain.order;

import com.amundi.foa.pretrade.domain.model.PortfolioId;
import java.time.Instant;
import java.util.List;

public record OrderDraft(String draftId, PortfolioId portfolioId, Instant createdAt, String status, List<DraftLine> lines) {

    public static final String DRAFT_STATUS = "DRAFT";

    public OrderDraft {
        lines = List.copyOf(lines);
    }
}
