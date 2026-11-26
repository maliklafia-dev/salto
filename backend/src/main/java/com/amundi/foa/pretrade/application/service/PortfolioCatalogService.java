package com.amundi.foa.pretrade.application.service;

import com.amundi.foa.pretrade.application.InvalidRequestException;
import com.amundi.foa.pretrade.application.port.in.InstrumentSearchQuery;
import com.amundi.foa.pretrade.application.port.in.PortfolioCatalogQuery;
import com.amundi.foa.pretrade.application.port.in.PortfolioSummary;
import com.amundi.foa.pretrade.domain.model.Instrument;
import com.amundi.foa.pretrade.domain.model.Portfolio;
import com.amundi.foa.pretrade.domain.port.BenchmarkRepository;
import com.amundi.foa.pretrade.domain.port.InstrumentCatalog;
import com.amundi.foa.pretrade.domain.port.MandateRepository;
import com.amundi.foa.pretrade.domain.port.PortfolioRepository;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

public class PortfolioCatalogService implements PortfolioCatalogQuery, InstrumentSearchQuery {

    public static final int MAX_RESULTS = 20;
    static final int MAX_TEXT_LENGTH = 50;

    private final PortfolioRepository portfolios;
    private final BenchmarkRepository benchmarks;
    private final MandateRepository mandates;
    private final InstrumentCatalog catalog;

    public PortfolioCatalogService(PortfolioRepository portfolios, BenchmarkRepository benchmarks,
                                   MandateRepository mandates, InstrumentCatalog catalog) {
        this.portfolios = Objects.requireNonNull(portfolios, "portfolios");
        this.benchmarks = Objects.requireNonNull(benchmarks, "benchmarks");
        this.mandates = Objects.requireNonNull(mandates, "mandates");
        this.catalog = Objects.requireNonNull(catalog, "catalog");
    }

    @Override
    public List<PortfolioSummary> portfolios() {
        return portfolios.findAll().stream().map(this::summary).toList();
    }

    @Override
    public List<Instrument> search(String text) {
        if (text == null || text.isBlank() || text.length() > MAX_TEXT_LENGTH) {
            throw new InvalidRequestException("Search text must contain between 1 and " + MAX_TEXT_LENGTH + " characters");
        }
        String needle = text.strip().toLowerCase(Locale.ROOT);
        return catalog.all().stream()
                .filter(instrument -> matches(instrument, needle))
                .sorted(Comparator.comparing((Instrument instrument) -> !instrument.id().value().toLowerCase(Locale.ROOT).startsWith(needle))
                        .thenComparing(instrument -> instrument.id().value()))
                .limit(MAX_RESULTS)
                .toList();
    }

    private PortfolioSummary summary(Portfolio portfolio) {
        String benchmark = benchmarks.findById(portfolio.benchmarkId()).map(b -> b.name()).orElse("");
        String mandate = mandates.findByPortfolio(portfolio.id()).map(m -> m.name()).orElse("");
        return new PortfolioSummary(portfolio.id().value(), portfolio.name(), benchmark, mandate, portfolio.totalValue());
    }

    private static boolean matches(Instrument instrument, String needle) {
        return instrument.id().value().toLowerCase(Locale.ROOT).contains(needle)
                || instrument.name().toLowerCase(Locale.ROOT).contains(needle)
                || instrument.issuer().toLowerCase(Locale.ROOT).contains(needle);
    }
}
