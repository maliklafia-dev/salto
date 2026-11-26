package com.amundi.foa.pretrade.application.service;

import com.amundi.foa.pretrade.application.InvalidRequestException;
import com.amundi.foa.pretrade.application.NotFoundException;
import com.amundi.foa.pretrade.domain.compliance.Mandate;
import com.amundi.foa.pretrade.domain.model.Benchmark;
import com.amundi.foa.pretrade.domain.model.Portfolio;
import com.amundi.foa.pretrade.domain.model.PortfolioId;
import com.amundi.foa.pretrade.domain.port.BenchmarkRepository;
import com.amundi.foa.pretrade.domain.port.MandateRepository;
import com.amundi.foa.pretrade.domain.port.PortfolioRepository;
import java.util.Objects;

/**
 * Loads the portfolio with its benchmark and mandate, the three inputs every pre-trade use case needs.
 */
public class PreTradeContextLoader {

    private static final int MAX_ID_LENGTH = 64;

    private final PortfolioRepository portfolios;
    private final BenchmarkRepository benchmarks;
    private final MandateRepository mandates;

    public PreTradeContextLoader(PortfolioRepository portfolios, BenchmarkRepository benchmarks, MandateRepository mandates) {
        this.portfolios = Objects.requireNonNull(portfolios, "portfolios");
        this.benchmarks = Objects.requireNonNull(benchmarks, "benchmarks");
        this.mandates = Objects.requireNonNull(mandates, "mandates");
    }

    PreTradeContext load(String portfolioId) {
        if (portfolioId == null || portfolioId.isBlank() || portfolioId.length() > MAX_ID_LENGTH) {
            throw new InvalidRequestException("A portfolio id of at most " + MAX_ID_LENGTH + " characters is required");
        }
        PortfolioId id = PortfolioId.of(portfolioId);
        Portfolio portfolio = portfolios.findById(id)
                .orElseThrow(() -> new NotFoundException("Portfolio " + portfolioId + " not found"));
        Benchmark benchmark = benchmarks.findById(portfolio.benchmarkId())
                .orElseThrow(() -> new NotFoundException("Benchmark of portfolio " + portfolioId + " not found"));
        Mandate mandate = mandates.findByPortfolio(id)
                .orElseThrow(() -> new NotFoundException("Mandate of portfolio " + portfolioId + " not found"));
        return new PreTradeContext(portfolio, benchmark, mandate);
    }
}
