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
            LOW_SCORE = "LOW_SCORE", OVERLOAD = "OVERLOAD";
    static final String DISCLAIMER = " Advisory only: this may reflect leave, a change in work mix or missing data, "
            + "and triggers no automatic action.";

    private final AlertRepository alerts;

    @Value("${app.alerts.score-drop-points:15.0}") private double scoreDrop;
    @Value("${app.alerts.component-drop-points:25.0}") private double componentDrop;
    @Value("${app.alerts.low-score:50.0}") private double lowScore;
    @Value("${app.alerts.overload-below:60.0}") private double overloadBelow;

    /** Evaluates all rules for one score against the user's previous-period score (may be null). */
    public List<Alert> evaluate(ProductivityScore cur, ProductivityScore prev) {
        List<Alert> out = new ArrayList<>();
        Instant now = Instant.now();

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

    private Alert make(ProductivityScore s, String code, Alert.Severity sev, Instant now, String why) {
        return Alert.builder().userId(s.getUserId()).scoreId(s.getId()).ruleCode(code).severity(sev)
                .explanation(why + DISCLAIMER).advisory(true).status(Alert.Status.OPEN).createdAt(now).build();
    }
}
