package com.athena.eoffice.eoffice;

import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/** Ordered first-match rule evaluation (pure; the ingestion service supplies the active rules). */
public final class LinkingRuleEngine {
    private LinkingRuleEngine() { }

    public static Optional<LinkRule> match(List<LinkRule> orderedActiveRules, String category, String subject) {
        for (LinkRule r : orderedActiveRules) {
            if (r.getCategory() != null && (category == null || !r.getCategory().equalsIgnoreCase(category))) continue;
            if (r.getSubjectRegex() != null) {
                if (subject == null || !Pattern.compile(r.getSubjectRegex(), Pattern.CASE_INSENSITIVE).matcher(subject).find()) continue;
            }
            if (r.getCategory() == null && r.getSubjectRegex() == null) continue; // a rule must constrain something
            return Optional.of(r);
        }
        return Optional.empty();
    }
}
