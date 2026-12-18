package com.athena.eoffice.alert;

import com.athena.eoffice.productivity.Component;
import com.athena.eoffice.productivity.ProductivityScore;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Rule-based, explainable, advisory alerts. Each rule is a pure threshold comparison on stored score components
 * (no learned model); the explanation quotes the exact numbers and thresholds that triggered it.
 */
@Service
@RequiredArgsConstructor
public class AlertService {

    public static final String SCORE_DROP = "SCORE_DROP", COMPONENT_DROP = "COMPONENT_DROP",
            LOW_SCORE = "LOW_SCORE", OVERLOAD = "OVERLOAD", BASELINE_DEVIATION = "BASELINE_DEVIATION";
    static final String DISCLAIMER = " Advisory only: this may reflect leave, a change in work mix or missing data, "
            + "and triggers no automatic action.";

    private final AlertRepository alerts;

    @Value("${app.alerts.score-drop-points:15.0}") private double scoreDrop;
    @Value("${app.alerts.component-drop-points:25.0}") private double componentDrop;
    @Value("${app.alerts.low-score:50.0}") private double lowScore;
    @Value("${app.alerts.overload-below:60.0}") private double overloadBelow;
    /** Per-employee baseline rule. Parameters were fixed before the evaluation and not tuned on it. */
    @Value("${app.alerts.baseline.min-history:3}") private int baselineMinHistory;
    @Value("${app.alerts.baseline.max-history:6}") private int baselineMaxHistory;
    @Value("${app.alerts.baseline.z:2.0}") private double baselineZ;
    @Value("${app.alerts.baseline.sd-floor-points:3.0}") private double baselineSdFloor;

    /** Evaluates all rules for one score against the user's previous-period score (may be null). */
    public List<Alert> evaluate(ProductivityScore cur, ProductivityScore prev) {
        return evaluate(cur, prev, List.of());
    }

    /**
     * @param history this employee's own earlier overall scores (any order of recency is accepted; the newest
     *                {@code max-history} are used) - the baseline for BASELINE_DEVIATION
     */
    public List<Alert> evaluate(ProductivityScore cur, ProductivityScore prev, List<ProductivityScore> history) {
        List<Alert> out = new ArrayList<>();
        Instant now = Instant.now();
        baselineDeviation(cur, history).ifPresent(why -> out.add(make(cur, BASELINE_DEVIATION, Alert.Severity.WARN, now, why)));

        if (prev != null && prev.getOverall() - cur.getOverall() >= scoreDrop) {
            double drop = prev.getOverall() - cur.getOverall();
            Component worst = null; double worstDrop = 0;
            for (Component c : Component.values()) {
                Double a = prev.component(c), b = cur.component(c);
                if (a != null && b != null && a - b > worstDrop) { worstDrop = a - b; worst = c; }
            }
            out.add(make(cur, SCORE_DROP, drop >= 2 * scoreDrop ? Alert.Severity.HIGH : Alert.Severity.WARN, now,
                    String.format(Locale.ROOT, "Overall score fell from %.1f to %.1f (-%.1f points; rule fires on a fall of %.1f or more).%s",
                            prev.getOverall(), cur.getOverall(), drop, scoreDrop,
                            worst == null ? "" : String.format(Locale.ROOT, " Largest component decline: %s %.1f -> %.1f.",
                                    worst, prev.component(worst), cur.component(worst)))));
        }
        if (prev != null) {
            for (Component c : Component.values()) {
                Double a = prev.component(c), b = cur.component(c);
                if (a != null && b != null && a - b >= componentDrop) {
                    out.add(make(cur, COMPONENT_DROP + "_" + c.name().substring(0, 3), Alert.Severity.WARN, now,
                            String.format(Locale.ROOT, "%s component fell from %.1f to %.1f (-%.1f points; rule fires on a fall of %.1f or more).",
                                    c, a, b, a - b, componentDrop)));
                }
            }
        }
        if (cur.getOverall() < lowScore) {
            out.add(make(cur, LOW_SCORE, Alert.Severity.WARN, now,
                    String.format(Locale.ROOT, "Overall score %.1f is below the low-score threshold of %.1f.", cur.getOverall(), lowScore)));
        }
        if (cur.getWorkload() != null && cur.getWorkload() < overloadBelow) {
            out.add(make(cur, OVERLOAD, Alert.Severity.INFO, now,
                    String.format(Locale.ROOT, "Workload component %.1f is below %.1f: the employee is holding more open items than the configured capacity.",
                            cur.getWorkload(), overloadBelow)));
        }
        return out;
    }

    /**
     * Compares the score with the employee's OWN history: fires when it is at least {@code z} standard deviations
     * below the mean of up to {@code max-history} earlier periods (needs {@code min-history}); the standard deviation
     * is floored at {@code sd-floor-points} so a very steady history does not make tiny dips look extreme.
     */
    java.util.Optional<String> baselineDeviation(ProductivityScore cur, List<ProductivityScore> history) {
        List<Double> h = history.stream().filter(x -> !x.getPeriodEnd().isAfter(cur.getPeriodStart()))
                .sorted(java.util.Comparator.comparing(ProductivityScore::getPeriodEnd).reversed())
                .limit(baselineMaxHistory).map(ProductivityScore::getOverall).toList();
        if (h.size() < baselineMinHistory) return java.util.Optional.empty();
        double mean = h.stream().mapToDouble(Double::doubleValue).average().orElse(0);
        double var = h.stream().mapToDouble(x -> (x - mean) * (x - mean)).sum() / (h.size() - 1);
        double sd = Math.max(Math.sqrt(var), baselineSdFloor);
        double z = (mean - cur.getOverall()) / sd;
        if (z < baselineZ) return java.util.Optional.empty();
        return java.util.Optional.of(String.format(Locale.ROOT,
                "Overall score %.1f is %.1f standard deviations below this employee's own average of %.1f over the previous %d periods "
                + "(sd %.1f, floored at %.1f; rule fires at %.1f or more).",
                cur.getOverall(), z, mean, h.size(), sd, baselineSdFloor, baselineZ));
    }

    private Alert make(ProductivityScore s, String code, Alert.Severity sev, Instant now, String why) {
        return Alert.builder().userId(s.getUserId()).scoreId(s.getId()).ruleCode(code).severity(sev)
                .explanation(why + DISCLAIMER).advisory(true).status(Alert.Status.OPEN).createdAt(now).build();
    }
}
