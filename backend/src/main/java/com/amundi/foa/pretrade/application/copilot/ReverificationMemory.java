package com.amundi.foa.pretrade.application.copilot;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Bounded memory of the agent replies that can be re-verified once; the oldest entries are dropped first.
 */
public final class ReverificationMemory {

    public static final int CAPACITY = 500;

    public record Pending(AgentId agent, String conversationId, String portfolioId, String question, Verification verification,
                          boolean reverified) {
    }

    private final Map<String, Pending> pending = new LinkedHashMap<>(64, 0.75f, false) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Pending> eldest) {
            return size() > CAPACITY;
        }
    };

    public synchronized void remember(String answerId, Pending entry) {
        pending.put(answerId, entry);
    }

    public synchronized Optional<Pending> find(String answerId) {
        return Optional.ofNullable(pending.get(answerId));
    }

    /**
     * Returns the pending reply and marks it as re-verified in one step, or nothing when it is unknown or already used.
     */
    public synchronized Optional<Pending> claim(String answerId) {
        Pending entry = pending.get(answerId);
        if (entry == null || entry.reverified()) {
            return Optional.empty();
        }
        markReverified(answerId);
        return Optional.of(entry);
    }

    public synchronized void markReverified(String answerId) {
        pending.computeIfPresent(answerId, (id, entry) -> new Pending(entry.agent(), entry.conversationId(), entry.portfolioId(),
                entry.question(), entry.verification(), true));
    }

    public synchronized int size() {
        return pending.size();
    }
}
