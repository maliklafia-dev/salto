package com.amundi.foa.pretrade.application.port.in;

import com.amundi.foa.pretrade.domain.order.OrderDraft;
import java.util.List;

public interface PrepareOrderDraftUseCase {

    OrderDraft prepare(String portfolioId, List<OrderRequest> orders);
}
