package com.amundi.foa.pretrade.application.copilot;

import java.text.Normalizer;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Routes a free-text question to an agent with weighted keyword rules, asking the router model only when no agent or
 * several agents match equally. Keywords are matched on lower-case text without accents, as word prefixes; domain
 * words weigh 2 and generic trade words (swap, order, simulation) weigh 1, so "VaR after the swap" goes to risk. Short
 * keywords (four letters or less) must match a whole word, so "variation" is not "VaR".
 */
public final class AgentRouter {

    private static final Map<AgentId, List<String>> KEYWORDS = keywords();
    private static final List<String> TRADE_WORDS = List.of("simul", "swap", "ordre", "order", "brouillon", "draft", "respecte", "sanction");
    private static final int WHOLE_WORD_LENGTH = 4;

    private final List<AgentId> agents;
    private final RouterModel model;

    public AgentRouter(List<AgentId> agents, RouterModel model) {
        this.agents = List.copyOf(agents);
        this.model = model;
    }

    public RouteDecision route(String question) {
        return route(question, true);
    }

    public RouteDecision route(String question, boolean modelAllowed) {
        String text = " " + normalise(question) + " ";
        Map<AgentId, Integer> scores = new LinkedHashMap<>();
        for (AgentId agent : agents) {
            int score = 0;
            for (String keyword : KEYWORDS.getOrDefault(agent, List.of())) {
                String probe = keyword.strip().length() <= WHOLE_WORD_LENGTH ? " " + keyword.strip() + " " : " " + keyword;
                if (text.contains(probe)) {
                    score += TRADE_WORDS.contains(keyword) ? 1 : 2;
                }
            }
            scores.put(agent, score);
        }
        int best = scores.values().stream().max(Integer::compare).orElse(0);
        List<AgentId> leaders = scores.entrySet().stream().filter(entry -> entry.getValue() == best && best > 0)
                .map(Map.Entry::getKey).toList();
        if (leaders.size() == 1) {
            return new RouteDecision(leaders.get(0), false, TokenUsage.NONE);
        }
        return modelAllowed ? askModel(question) : new RouteDecision(fallback(), false, TokenUsage.NONE);
    }

    private RouteDecision askModel(String question) {
        if (model == null || !model.isAvailable() || agents.size() < 2) {
            return new RouteDecision(fallback(), false, TokenUsage.NONE);
        }
        Optional<RouterModel.RouterAnswer> answer;
        try {
            answer = model.choose(question, agents);
        } catch (RuntimeException failure) {
            answer = Optional.empty();
        }
        TokenUsage tokens = answer.map(RouterModel.RouterAnswer::tokens).orElse(TokenUsage.NONE);
        AgentId chosen = answer.map(RouterModel.RouterAnswer::agentId).map(String::strip)
                .flatMap(id -> agents.stream().filter(agent -> agent.value().equals(id)).findFirst())
                .orElse(fallback());
        return new RouteDecision(chosen, true, tokens);
    }

    private AgentId fallback() {
        return agents.contains(AgentId.COMPLIANCE) ? AgentId.COMPLIANCE : agents.get(0);
    }

    static String normalise(String text) {
        String withoutAccents = Normalizer.normalize(text == null ? "" : text, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return withoutAccents.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9/%]+", " ");
    }

    private static Map<AgentId, List<String>> keywords() {
        Map<AgentId, List<String>> keywords = new LinkedHashMap<>();
        keywords.put(AgentId.COMPLIANCE, List.of("conformi", "complian", "mandat", "mandate", "limite", "limit", "ucits", "carbone",
                "carbon", "emetteur", "issuer", "exclusion", "sanction russ", "simul", "swap", "ordre", "order", "brouillon", "draft",
                "tracking", "active share", "cockpit", "taille max", "maximum size", "exposition", "exposure", "respecte", "realloc",
                "sanction", "ecart sectoriel", "sector deviation", "look through", "transparence"));
        keywords.put(AgentId.QUANT_RISK, List.of("var", "cvar", "value at risk", "volatil", "drawdown", "stress", "beta",
                "correlation", "risque de marche", "market risk", "expected shortfall", "perte max"));
        keywords.put(AgentId.MARKET_CONTEXT, List.of("actualit", "news", "geopoliti", "guerre", "war", "conflit",
                "banque centrale", "central bank", "bce", "ecb", "fed", "election", "tarif", "douane", "opep", "opec", "decision",
                "gouvernement", "government", "evenement", "event"));
        keywords.put(AgentId.FUNDAMENTAL, List.of("fondamenta", "fundamental", "valorisation", "valuation", "per ", "p/e", "pe ",
                "marge ", "margin", "dette", "debt", "croissance", "growth", "dividende", "dividend", "bilan", "roe", "cher", "expensive",
                "pairs", "peers"));
        keywords.put(AgentId.TECHNICAL, List.of("technique", "technical", "rsi", "moyenne mobile", "moving average", "sma",
                "momentum", "tendance", "trend", "support", "resistance", "200 jours", "200 day", "surachat", "overbought", "variation"));
        return keywords;
    }
}
