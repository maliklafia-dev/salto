package com.amundi.foa.pretrade.application.copilot;

public record Budget(int maxToolCalls, int maxModelCalls) {

    public static final Budget DEFAULT = new Budget(8, 4);

    public Budget {
        if (maxToolCalls < 1 || maxModelCalls < 1) {
            throw new IllegalArgumentException("Budget limits must be at least 1");
        }
    }
}
