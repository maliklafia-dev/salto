package com.amundi.foa.pretrade.domain.model;

public class UnknownInstrumentException extends DomainException {

    public UnknownInstrumentException(String reference) {
        super("Unknown instrument: " + reference);
    }
}
