package com.amundi.foa.pretrade.application.copilot;

public record TokenUsage(Long input, Long output) {

    public static final TokenUsage NONE = new TokenUsage(null, null);

    public TokenUsage plus(TokenUsage other) {
        return new TokenUsage(sum(input, other.input), sum(output, other.output));
    }

    private static Long sum(Long left, Long right) {
        if (left == null) {
            return right;
        }
        return right == null ? left : left + right;
    }
}
