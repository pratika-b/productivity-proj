package com.athena.eoffice.productivity;

import com.athena.eoffice.common.util.Digest;
import com.athena.eoffice.eoffice.replay.MovementReplay.Ev;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Canonical encodings and digests of score inputs/results (deterministic; no JSON library involved). */
public final class ScoreProvenance {
    private ScoreProvenance() { }

    /** 128-bit leaf digest of one event, over every field the calculation can read. */
    public static String leaf(Ev e) {
        return Digest.sha256(String.join("|", String.valueOf(e.id()), String.valueOf(e.workItemId()), e.type().name(),
                String.valueOf(e.employeeId()), String.valueOf(e.targetEmployeeId()), String.valueOf(e.occurredAt().toEpochMilli()),
                String.valueOf(e.subject()), String.valueOf(e.category()))).substring(0, 32);
    }

    public record Leaf(long id, String digest) { }

    public static List<Leaf> leaves(List<Ev> events) {
        List<Leaf> out = new ArrayList<>();
        events.stream().sorted(Comparator.comparingLong(Ev::id)).forEach(e -> out.add(new Leaf(e.id(), leaf(e))));
        return out;
    }

    public static String eventsHash(List<Leaf> leaves) {
        StringBuilder sb = new StringBuilder();
        for (Leaf l : leaves) sb.append(l.id()).append(':').append(l.digest()).append(';');
        return Digest.sha256(sb.toString());
    }

    /** The parts of the input that are NOT in the immutable event log (goal progress, tasks) as canonical JSON. */
    public static String mutableJson(ScoreCalculator.Inputs in) {
        StringBuilder sb = new StringBuilder("{\"goals\":[");
        in.goals().stream().sorted(Comparator.comparingLong(ScoreCalculator.GoalIn::id)).forEach(g ->
                sb.append(sb.charAt(sb.length() - 1) == '[' ? "" : ",").append('[').append(g.id()).append(',').append(bits(g.progress())).append(']'));
        sb.append("],\"tasks\":[");
        in.tasks().stream().sorted(Comparator.comparingLong(ScoreCalculator.TaskIn::id)).forEach(t ->
                sb.append(sb.charAt(sb.length() - 1) == '[' ? "" : ",").append('[').append(t.id()).append(",\"").append(t.status())
                  .append("\",\"").append(t.dueDate()).append("\",").append(t.completedAt() == null ? "null" : t.completedAt().toEpochMilli()).append(']'));
        return sb.append("]}").toString();
    }

    /** Hash over everything the calculation reads: period, parameters, weights, rule set, mutable inputs, events. */
    public static String inputsHash(ScoreCalculator.Inputs in, String mutableJson, String eventsHash) {
        var w = in.weights();
        return Digest.sha256(String.join("|", String.valueOf(in.userId()), String.valueOf(in.from().toEpochMilli()), String.valueOf(in.to().toEpochMilli()),
                String.valueOf(in.params().capacity()), String.valueOf(in.params().maxForwards()), String.valueOf(in.params().defaultSlaDays()),
                String.valueOf(w.id()), bits(w.goal()), bits(w.timeliness()), bits(w.quality()), bits(w.workload()),
                String.valueOf(in.ruleSetVersion()), String.valueOf(in.ruleSetHash()), mutableJson, eventsHash));
    }

    /** Hash of a result (components, overall, applied weights) — doubles compared bit-exactly. */
    public static String resultHash(Double goal, Double timeliness, Double quality, Double workload, double overall,
                                    double wGoal, double wTimeliness, double wQuality, double wWorkload) {
        return Digest.sha256(String.join("|", bits(goal), bits(timeliness), bits(quality), bits(workload), bits(overall),
                bits(wGoal), bits(wTimeliness), bits(wQuality), bits(wWorkload)));
    }

    public static String resultHash(ScoreCalculator.Result r) {
        return resultHash(r.goal(), r.timeliness(), r.quality(), r.workload(), r.overall(), r.wGoal(), r.wTimeliness(), r.wQuality(), r.wWorkload());
    }

    static String bits(Double d) { return d == null ? "null" : Long.toHexString(Double.doubleToLongBits(d)); }
    static String bits(double d) { return Long.toHexString(Double.doubleToLongBits(d)); }

    /** Stored form: line 1 = mutable inputs JSON, line 2 = event leaves ("id:digest;..."). */
    public static String snapshot(String mutableJson, List<Leaf> leaves) {
        StringBuilder sb = new StringBuilder(mutableJson).append('\n');
        for (Leaf l : leaves) sb.append(l.id()).append(':').append(l.digest()).append(';');
        return sb.toString();
    }

    public record Snapshot(String mutableJson, List<Leaf> leaves, List<ScoreCalculator.GoalIn> goals, List<ScoreCalculator.TaskIn> tasks) { }

    private static final java.util.regex.Pattern GOAL = java.util.regex.Pattern.compile("\\[(\\d+),([0-9a-f]+)\\]");
    private static final java.util.regex.Pattern TASK = java.util.regex.Pattern.compile("\\[(\\d+),\"(\\w+)\",\"([^\"]*)\",(null|\\d+)\\]");

    public static Snapshot parse(String snapshot) {
        int nl = snapshot.indexOf('\n');
        String mutable = nl < 0 ? snapshot : snapshot.substring(0, nl);
        String leafPart = nl < 0 ? "" : snapshot.substring(nl + 1);
        List<Leaf> leaves = new ArrayList<>();
        for (String x : leafPart.split(";")) {
            if (x.isBlank()) continue;
            int c = x.indexOf(':');
            leaves.add(new Leaf(Long.parseLong(x.substring(0, c)), x.substring(c + 1)));
        }
        int ti = mutable.indexOf("\"tasks\"");
        String gpart = mutable.substring(0, ti), tpart = mutable.substring(ti);
        List<ScoreCalculator.GoalIn> goals = new ArrayList<>();
        var gm = GOAL.matcher(gpart);
        while (gm.find()) goals.add(new ScoreCalculator.GoalIn(Long.parseLong(gm.group(1)), Double.longBitsToDouble(Long.parseUnsignedLong(gm.group(2), 16))));
        List<ScoreCalculator.TaskIn> tasks = new ArrayList<>();
        var tm = TASK.matcher(tpart);
        while (tm.find()) tasks.add(new ScoreCalculator.TaskIn(Long.parseLong(tm.group(1)),
                com.athena.eoffice.goal.TaskStatus.valueOf(tm.group(2)),
                "null".equals(tm.group(3)) ? null : java.time.LocalDate.parse(tm.group(3)),
                "null".equals(tm.group(4)) ? null : java.time.Instant.ofEpochMilli(Long.parseLong(tm.group(4)))));
        return new Snapshot(mutable, leaves, goals, tasks);
    }
}
