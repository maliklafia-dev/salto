package com.amundi.foa.pretrade.infrastructure.ai;

public class BudgetExhaustedException extends RuntimeException {

    public BudgetExhaustedException(String limit) {
        super("Agent budget exhausted: " + limit);
    }
}
