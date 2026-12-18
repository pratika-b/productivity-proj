package com.athena.eoffice.productivity;

import com.athena.eoffice.eoffice.LinkRule;
import com.athena.eoffice.eoffice.LinkingRuleEngine;
import com.athena.eoffice.eoffice.replay.MovementReplay;
import com.athena.eoffice.eoffice.replay.MovementReplay.Ev;
import com.athena.eoffice.eoffice.replay.MovementReplay.Movement;
import com.athena.eoffice.eoffice.replay.MovementReplay.Segment;
import com.athena.eoffice.goal.TaskStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * The productivity score as a <b>pure function</b> of its inputs: (event log slice, linking-rule set, weight set,
 * goal/task snapshot, period, parameters). No database, clock or randomness — the same inputs always give the same
 * result bit for bit, which is what makes a stored score independently re-computable and verifiable.
 *
 * <p>E-Office components use movement replay: every holder of a file is credited with the time they held it.
 */
public final class ScoreCalculator {
    private ScoreCalculator() { }

    public record Params(int capacity, int maxForwards, int defaultSlaDays) { }
    public record Weights(long id, double goal, double timeliness, double quality, double workload) { }
    public record GoalIn(long id, double progress) { }
    public record TaskIn(long id, TaskStatus status, LocalDate dueDate, Instant completedAt) { }
    public record Inputs(long userId, Instant from, Instant to, Params params, Weights weights,
                         Long ruleSetVersion, String ruleSetHash, List<LinkRule> rules,
                         List<GoalIn> goals, List<TaskIn> tasks, List<Ev> events) { }
    public record Src(Component component, String type, long id, String note) { }
    public record Result(Double goal, Double timeliness, Double quality, Double workload, double overall,
                         double wGoal, double wTimeliness, double wQuality, double wWorkload, List<Src> sources) { }

    public static Result calculate(Inputs in) {
        LocalDate fromDate = in.from().atZone(ZoneOffset.UTC).toLocalDate();
        LocalDate toDate = in.to().atZone(ZoneOffset.UTC).toLocalDate();
        long uid = in.userId();
        List<Src> src = new ArrayList<>();

        // goal achievement
        Double goalC = null;
        List<GoalIn> goals = new ArrayList<>(in.goals());
        goals.sort(Comparator.comparingLong(GoalIn::id));
        if (!goals.isEmpty()) {
            double sum = 0;
            for (GoalIn g : goals) { sum += g.progress(); src.add(new Src(Component.GOAL_ACHIEVEMENT, ScoreSource.GOAL, g.id(), "progress " + fmt(g.progress()))); }
            goalC = sum / goals.size();
        }

        // replay every file the employee touched
        Map<Long, List<Ev>> byFile = new TreeMap<>();
        for (Ev e : in.events()) byFile.computeIfAbsent(e.workItemId(), k -> new ArrayList<>()).add(e);

        double total = 0, onTime = 0;
        int qualN = 0, qualPass = 0;
        long held = 0;
        List<Src> timeSrc = new ArrayList<>(), qualSrc = new ArrayList<>(), loadSrc = new ArrayList<>();

        for (var entry : byFile.entrySet()) {
            Movement m = MovementReplay.replay(entry.getValue());
            Instant due = null;
            if (m.receivedAt() != null) {
                int sla = LinkingRuleEngine.match(in.rules(), m.category(), m.subject()).map(LinkRule::getSlaDays)
                        .orElse(in.params().defaultSlaDays());
                due = m.receivedAt().plus(sla, ChronoUnit.DAYS);
            }
            long wid = entry.getKey();

            if (m.disposed() && !m.disposedAt().isBefore(in.from()) && m.disposedAt().isBefore(in.to())) {
                long evId = m.disposalEventId();
                if (due != null) {
                    double w = creditShare(m, uid);
                    if (w > 0) {
                        boolean ok = !m.disposedAt().isAfter(due);
                        total += w; if (ok) onTime += w;
                        timeSrc.add(new Src(Component.TIMELINESS, ScoreSource.EVENT, evId, (ok ? "disposed on time" : "disposed late")
                                + ": disposed " + m.disposedAt() + ", due " + due + ", dwell credit " + fmt(w * 100) + "%"));
                    }
                }
                if (m.disposedBy() != null && m.disposedBy() == uid) {
                    boolean ok = m.noted() >= 1 && m.forwarded() <= in.params().maxForwards();
                    qualN++; if (ok) qualPass++;
                    qualSrc.add(new Src(Component.QUALITY, ScoreSource.EVENT, evId, (ok ? "pass" : "fail") + ": noted " + m.noted() + "x, forwarded " + m.forwarded() + "x"));
                }
            }
            Segment h = m.holderAt(in.to());
            if (h != null && h.employeeId() == uid && (!m.disposed() || !m.disposedAt().isBefore(in.to()))) {
                held++;
                loadSrc.add(new Src(Component.WORKLOAD, ScoreSource.WORK_ITEM, wid, "open item held at period end"));
                if (due != null && due.isBefore(in.to())) {
                    total += 1;
                    timeSrc.add(new Src(Component.TIMELINESS, ScoreSource.WORK_ITEM, wid, "open and past due " + due));
                }
            }
        }

        // tasks
        List<TaskIn> tasks = new ArrayList<>(in.tasks());
        tasks.sort(Comparator.comparingLong(TaskIn::id));
        long openTasks = 0;
        for (TaskIn t : tasks) {
            if (t.dueDate() != null && !t.dueDate().isBefore(fromDate) && t.dueDate().isBefore(toDate)) {
                total += 1;
                boolean ok = t.status() == TaskStatus.DONE && t.completedAt() != null
                        && !t.completedAt().isAfter(t.dueDate().plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC));
                if (ok) onTime += 1;
                timeSrc.add(new Src(Component.TIMELINESS, ScoreSource.TASK, t.id(), (ok ? "task done on time" : "task late or not done") + ", due " + t.dueDate()));
            }
            if (t.status() != TaskStatus.DONE) { openTasks++; loadSrc.add(new Src(Component.WORKLOAD, ScoreSource.TASK, t.id(), "open task")); }
        }

        Double timeC = total > 0 ? 100.0 * onTime / total : null;
        Double qualC = qualN > 0 ? 100.0 * qualPass / qualN : null;
        long load = held + openTasks;
        double workC = load <= in.params().capacity() ? 100.0 : 100.0 * in.params().capacity() / load;
        src.addAll(timeSrc); src.addAll(qualSrc); src.addAll(loadSrc);

        Weights w = in.weights();
        double wg = goalC == null ? 0 : w.goal(), wt = timeC == null ? 0 : w.timeliness(), wq = qualC == null ? 0 : w.quality(), ww = w.workload();
        double sum = wg + wt + wq + ww;
        if (sum <= 0) { wg = goalC == null ? 0 : 1; wt = timeC == null ? 0 : 1; wq = qualC == null ? 0 : 1; ww = 1; sum = wg + wt + wq + ww; }
        wg /= sum; wt /= sum; wq /= sum; ww /= sum;
        double overall = wg * nz(goalC) + wt * nz(timeC) + wq * nz(qualC) + ww * workC;
        return new Result(goalC, timeC, qualC, workC, overall, wg, wt, wq, ww, src);
    }

    /** Share of a disposed file's holding time attributed to {@code uid} (1.0 for a sole holder). */
    static double creditShare(Movement m, long uid) {
        double totalH = 0, mine = 0;
        for (Segment s : m.segments()) {
            double h = s.hours(m.disposedAt());
            totalH += h;
            if (s.employeeId() != null && s.employeeId() == uid) mine += h;
        }
        if (totalH <= 0) return m.disposedBy() != null && m.disposedBy() == uid ? 1.0 : 0.0;
        return mine / totalH;
    }

    private static double nz(Double d) { return d == null ? 0 : d; }
    private static String fmt(double d) { return String.format(Locale.ROOT, "%.1f", d); }
}
