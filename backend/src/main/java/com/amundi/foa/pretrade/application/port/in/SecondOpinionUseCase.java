package com.amundi.foa.pretrade.application.port.in;

import com.amundi.foa.pretrade.application.opinion.OpinionMode;
import com.amundi.foa.pretrade.domain.model.ProposedOrder;
import com.amundi.foa.pretrade.domain.opinion.DivergenceDecision;
import com.amundi.foa.pretrade.domain.opinion.OpinionThresholds;
import com.amundi.foa.pretrade.domain.opinion.OpinionWeights;
import com.amundi.foa.pretrade.domain.opinion.SecondOpinion;

import java.util.List;

public interface SecondOpinionUseCase {

    SecondOpinion evaluate(String portfolioId, List<ProposedOrder> simulatedOrders, OpinionWeights weights, OpinionThresholds thresholds, OpinionMode mode);

    void recordDivergence(DivergenceDecision decision);

    void recordDivergence(String portfolioId, String opinionId, String managerId, boolean proceed, String justification);
}
