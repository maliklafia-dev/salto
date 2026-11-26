package com.amundi.foa.pretrade.application.opinion;

public final class OpinionUnavailableException extends RuntimeException {
    public OpinionUnavailableException() {
        super("Opinion evaluation is temporarily unavailable; retry later");
    }
}
