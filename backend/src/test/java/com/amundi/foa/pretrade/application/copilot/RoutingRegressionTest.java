package com.amundi.foa.pretrade.application.copilot;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class RoutingRegressionTest {

    private final AgentRouter router = new AgentRouter(List.of(AgentId.COMPLIANCE, AgentId.QUANT_RISK, AgentId.MARKET_CONTEXT,
            AgentId.FUNDAMENTAL, AgentId.TECHNICAL), null);

    @Test
    void the_console_demo_questions_stay_with_the_compliance_agent() {
        List<String> demos = List.of(
                "Quelle est notre exposition réelle au secteur de l'énergie en tenant compte de nos fonds diversifiés ?",
                "Quelle est notre exposition réelle par pays, en tenant compte de l'ETF monde détenu ?",
                "Si je fais le swap TotalEnergies → ASML, 5 M€, quel impact sur ma tracking error ? Est-ce conforme à notre mandat ?",
                "Quelle est la taille maximale conforme pour le swap TotalEnergies → ASML, 5 M€ ?",
                "Montre-moi le cockpit du mandat : où sont les marges les plus faibles ?",
                "Compare ces trois options de réallocation : TotalEnergies → ASML, 5 M€ ; Achat ETF Matériaux, 3 M€.",
                "Et si la limite par émetteur passait à 15 %, le swap TotalEnergies → ASML, 5 M€ serait-il conforme ?",
                "C'est validé, prépare le brouillon d'ordres pour TotalEnergies → Siemens, 2 M€.",
                "Le portefeuille respecte-t-il les sanctions russes ?",
                "Quel est l'écart sectoriel par rapport au benchmark ?");

        assertThat(demos).allSatisfy(question -> assertThat(router.route(question).agent()).isEqualTo(AgentId.COMPLIANCE));
    }

    @Test
    void short_keywords_only_match_whole_words() {
        assertThat(router.route("Quelle variation du cours de Siemens sur 3 mois ?").agent()).isEqualTo(AgentId.TECHNICAL);
        assertThat(router.route("Quelle est la VaR ?").agent()).isEqualTo(AgentId.QUANT_RISK);
    }
}
