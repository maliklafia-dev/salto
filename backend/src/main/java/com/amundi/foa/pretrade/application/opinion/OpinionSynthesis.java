package com.amundi.foa.pretrade.application.opinion;

public interface OpinionSynthesis {
    SynthesisResult synthesize(String evidence, OpinionMode mode, long timeoutMillis);

    record SynthesisResult(String text, String modelId, String promptVersion, int modelCalls,
                           long inputTokens, long outputTokens, String outcome) {
    }
}
