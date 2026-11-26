package com.amundi.foa.pretrade.application.copilot;

import java.util.List;

/**
 * Result of checking an agent reply against the data of its tool results.
 */
public record Verification(boolean applicable, int numbersChecked, List<Flag> flags) {

    public enum Reason {
        NUMBER_NOT_IN_TOOL_RESULTS,
        SOURCE_NOT_IN_TOOL_RESULTS
    }

    public Verification {
        flags = List.copyOf(flags);
    }

    public static Verification notApplicable() {
        return new Verification(false, 0, List.of());
    }

    public boolean verified() {
        return flags.isEmpty();
    }

    public record Flag(String value, String passage, Reason reason) {
    }
}
