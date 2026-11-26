package com.amundi.foa.pretrade.application.copilot;

import java.util.List;
import java.util.Optional;

/**
 * A lightweight model that names the agent best suited to a question, among the declared ones.
 */
public interface RouterModel {

    boolean isAvailable();

    Optional<RouterAnswer> choose(String question, List<AgentId> agents);

    record RouterAnswer(String agentId, TokenUsage tokens) {
    }
}
