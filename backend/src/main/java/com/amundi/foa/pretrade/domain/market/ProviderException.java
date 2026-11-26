package com.amundi.foa.pretrade.domain.market;

public class ProviderException extends RuntimeException {

    public enum Reason {
        UNAVAILABLE,
        QUOTA,
        INVALID_PAYLOAD
    }

    private final Reason reason;

    public ProviderException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
