package com.amundi.foa.pretrade.application.service;

import com.amundi.foa.pretrade.application.InvalidRequestException;
import com.amundi.foa.pretrade.domain.model.Instrument;
import com.amundi.foa.pretrade.domain.model.UnknownInstrumentException;
import com.amundi.foa.pretrade.domain.port.InstrumentCatalog;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Finds an instrument from what a portfolio manager or a language model typed: ticker, full name or issuer.
 * Exact matches win over partial ones; an ambiguous partial match is refused rather than guessed.
 */
public class InstrumentResolver {

    private final InstrumentCatalog catalog;

    public InstrumentResolver(InstrumentCatalog catalog) {
        this.catalog = Objects.requireNonNull(catalog, "catalog");
    }

    public Instrument resolve(String reference) {
        String query = normalize(reference);
        List<Instrument> exact = matching(instrument -> normalize(instrument.id().value()).equals(query)
                || normalize(instrument.name()).equals(query)
                || normalize(instrument.issuer()).equals(query));
        if (exact.size() == 1) {
            return exact.getFirst();
        }
        List<Instrument> partial = exact.isEmpty()
                ? matching(instrument -> normalize(instrument.id().value()).startsWith(query)
                        || normalize(instrument.name()).contains(query))
                : exact;
        if (partial.size() == 1) {
            return partial.getFirst();
        }
        if (partial.isEmpty()) {
            throw new UnknownInstrumentException(reference);
        }
        throw new InvalidRequestException("Instrument reference '" + reference + "' is ambiguous: "
                + partial.stream().map(i -> i.name() + " (" + i.id() + ")").collect(Collectors.joining(", ")));
    }

    private List<Instrument> matching(Predicate<Instrument> predicate) {
        return catalog.all().stream().filter(predicate).toList();
    }

    private static String normalize(String text) {
        return text.strip().toLowerCase(Locale.ROOT);
    }
}
