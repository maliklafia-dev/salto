package com.amundi.foa.pretrade.domain.port;

import com.amundi.foa.pretrade.domain.compliance.Mandate;
import com.amundi.foa.pretrade.domain.model.PortfolioId;
import java.util.Optional;

public interface MandateRepository {

    Optional<Mandate> findByPortfolio(PortfolioId portfolioId);
}
