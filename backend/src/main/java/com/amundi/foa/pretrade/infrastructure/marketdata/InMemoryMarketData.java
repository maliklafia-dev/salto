package com.amundi.foa.pretrade.infrastructure.marketdata;

import com.amundi.foa.pretrade.domain.compliance.Mandate;
import com.amundi.foa.pretrade.domain.model.Benchmark;
import com.amundi.foa.pretrade.domain.model.BenchmarkId;
import com.amundi.foa.pretrade.domain.model.FundHoldings;
import com.amundi.foa.pretrade.domain.model.Instrument;
import com.amundi.foa.pretrade.domain.model.InstrumentId;
import com.amundi.foa.pretrade.domain.model.Portfolio;
import com.amundi.foa.pretrade.domain.model.PortfolioId;
import com.amundi.foa.pretrade.domain.port.BenchmarkRepository;
import com.amundi.foa.pretrade.domain.port.InstrumentCatalog;
import com.amundi.foa.pretrade.domain.port.MandateRepository;
import com.amundi.foa.pretrade.domain.port.PortfolioRepository;
import java.util.List;
import java.util.Optional;

/**
 * Outbound adapter serving the demo dataset. A real deployment would replace it with adapters to the
 * position-keeping system, index provider and ESG data provider.
 */
public class InMemoryMarketData implements InstrumentCatalog, PortfolioRepository, BenchmarkRepository, MandateRepository {

    private final DemoDataset dataset;

    public InMemoryMarketData(DemoDataset dataset) {
        this.dataset = dataset;
    }

    @Override
    public Optional<Instrument> findById(InstrumentId id) {
        return Optional.ofNullable(dataset.instruments().get(id));
    }

    @Override
    public List<Instrument> all() {
        return List.copyOf(dataset.instruments().values());
    }

    @Override
    public Optional<FundHoldings> holdingsOf(InstrumentId fundId) {
        return Optional.ofNullable(dataset.fundHoldings().get(fundId));
    }

    @Override
    public Optional<Portfolio> findById(PortfolioId id) {
        return Optional.ofNullable(dataset.portfolios().get(id));
    }

    @Override
    public List<Portfolio> findAll() {
        return List.copyOf(dataset.portfolios().values());
    }

    @Override
    public Optional<Benchmark> findById(BenchmarkId id) {
        return Optional.ofNullable(dataset.benchmarks().get(id));
    }

    @Override
    public Optional<Mandate> findByPortfolio(PortfolioId portfolioId) {
        return Optional.ofNullable(dataset.mandates().get(portfolioId));
    }
}
