package com.amundi.foa.pretrade.domain.opinion;

public record SynthesisTrace(String mode, int maxModelCalls, int maxInputTokens, int modelCalls,
                             long inputTokens, long outputTokens, long elapsedMillis, String outcome) {
}
