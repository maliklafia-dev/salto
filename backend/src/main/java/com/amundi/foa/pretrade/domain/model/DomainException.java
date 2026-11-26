package com.amundi.foa.pretrade.domain.model;

/**
 * Business rule violation whose message is safe to show to the portfolio manager.
 */
public class DomainException extends RuntimeException {

    public DomainException(String message) {
        super(message);
    }
}
