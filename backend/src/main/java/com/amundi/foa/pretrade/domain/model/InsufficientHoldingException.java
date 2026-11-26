package com.amundi.foa.pretrade.domain.model;

public class InsufficientHoldingException extends DomainException {

    public InsufficientHoldingException(InstrumentId instrumentId, Money requested, Money held) {
        super("Cannot sell " + requested + " of " + instrumentId + ": only " + held + " held");
    }
}
