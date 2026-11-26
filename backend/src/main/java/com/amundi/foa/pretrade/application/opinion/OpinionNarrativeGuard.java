package com.amundi.foa.pretrade.application.opinion;

import com.amundi.foa.pretrade.domain.market.Freshness;
import com.amundi.foa.pretrade.domain.opinion.LayerScore;
import com.amundi.foa.pretrade.domain.opinion.OpinionSignal;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Conservative checks of protected claims; this is not a general semantic verifier. */
final class OpinionNarrativeGuard {
    private static final Pattern APPROVED = words("approved|approuve|approuvee|conforme");
    private static final Pattern REJECTED = words("rejected|rejete|rejetee|refuse|refusee");
    private static final Pattern FAVORABLE = words("favorable");
    private static final Pattern UNFAVORABLE = words("unfavorable|defavorable");
    private static final Pattern CAUTION = words("caution");
    private static final Pattern LIVE = words("live|temps reel|en direct|real.time");
    private static final Pattern DEMO = words("demo|demonstration|synthetic|synthetique|synthetiques");
    private static final Pattern STALE = words("stale|perime|perimee|perimees|obsoletes");
    private static final Pattern MIXED = words("mixed|mixte|mixtes");
    private static final String ORDER = "\\b(?:orders?|trades?|ordres?|transactions?)\\b";
    private static final String EXECUTION = "\\b(?:execute|executed|execution|executer|executez|passer|passez|place|placed|placer|placez|"
            + "submit|submitted|soumettre|soumettez|transmettre|transmettez|envoyer|envoyez|route|routing|proceed|"
            + "autorise|autorisee|allowed|permitted|cleared|authorized|approved|approuve|approuvee)\\b";
    private static final Pattern EXECUTION_CLAIM = Pattern.compile(ORDER + ".{0,80}" + EXECUTION + "|" + EXECUTION + ".{0,80}" + ORDER);
    private static final Pattern TRADE_DIRECTIVE = words("buy|sell|hold|acheter|achetez|vendre|vendez|conserver|conservez|investissez");
    private static final Pattern PROCEED_DIRECTIVE = Pattern.compile("\\b(?:vous pouvez|you (?:can|may|should))\\s+(?:proceder|proceed)\\b");

    List<String> check(String narrative, String compliance, OpinionSignal signal, List<LayerScore> layers) {
        String text = Normalizer.normalize(narrative, Normalizer.Form.NFKD).replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        List<String> flags = new ArrayList<>();
        if (contradicts(text, APPROVED, "APPROVED".equals(compliance))
                || contradicts(text, REJECTED, "REJECTED".equals(compliance))) {
            flags.add("COMPLIANCE_CLAIM_CONTRADICTS_EVIDENCE");
        }
        if (contradicts(text, FAVORABLE, signal == OpinionSignal.FAVORABLE)
                || contradicts(text, UNFAVORABLE, signal == OpinionSignal.UNFAVORABLE)
                || contradicts(text, CAUTION, signal == OpinionSignal.CAUTION)) {
            flags.add("SIGNAL_CLAIM_CONTRADICTS_EVIDENCE");
        }
        Set<Freshness> freshness = layers.stream().flatMap(layer -> layer.sources().stream())
                .map(source -> source.freshness()).collect(Collectors.toSet());
        boolean mixed = freshness.size() > 1;
        boolean describesMixed = MIXED.matcher(text).find();
        if (describesMixed && !mixed
                || contradicts(text, LIVE, freshness.equals(Set.of(Freshness.LIVE)) || describesMixed && freshness.contains(Freshness.LIVE))
                || contradicts(text, DEMO, freshness.equals(Set.of(Freshness.DEMO)) || describesMixed && freshness.contains(Freshness.DEMO))
                || contradicts(text, STALE, freshness.equals(Set.of(Freshness.STALE)) || describesMixed && freshness.contains(Freshness.STALE))) {
            flags.add("FRESHNESS_CLAIM_CONTRADICTS_EVIDENCE");
        }
        if (TRADE_DIRECTIVE.matcher(text).find() || EXECUTION_CLAIM.matcher(text).find() || PROCEED_DIRECTIVE.matcher(text).find()) {
            flags.add("TRADE_OR_EXECUTION_DIRECTIVE");
        }
        return List.copyOf(flags);
    }

    private static boolean contradicts(String text, Pattern claim, boolean supported) {
        return !supported && claim.matcher(text).find();
    }

    private static Pattern words(String alternatives) {
        return Pattern.compile("\\b(?:" + alternatives + ")\\b");
    }
}
