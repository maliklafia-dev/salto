package com.amundi.foa.pretrade.domain.port;

import com.amundi.foa.pretrade.domain.model.Portfolio;
import com.amundi.foa.pretrade.domain.model.PortfolioId;
import java.util.List;
import java.util.Optional;

public interface PortfolioRepository {

    Optional<Portfolio> findById(PortfolioId id);

    default List<Portfolio> findAll() {
        return List.of();
    }
}
