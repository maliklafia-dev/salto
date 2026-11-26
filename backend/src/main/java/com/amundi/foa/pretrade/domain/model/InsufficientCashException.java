package com.amundi.foa.pretrade.domain.model;

public class InsufficientCashException extends DomainException {

    public InsufficientCashException(Money required, Money available) {
        super("Buys require " + required + " but only " + available + " of cash is available after sells");
    }
}
