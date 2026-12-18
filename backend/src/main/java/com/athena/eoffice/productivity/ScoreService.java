package com.athena.eoffice.productivity;

import com.athena.eoffice.alert.Alert;
import com.athena.eoffice.alert.AlertRepository;
import com.athena.eoffice.alert.AlertService;
import com.athena.eoffice.audit.AuditService;
import com.athena.eoffice.common.exception.BusinessException;
import com.athena.eoffice.eoffice.EOfficeEvent;
import com.athena.eoffice.eoffice.EventRepo;
import com.athena.eoffice.eoffice.RuleSetService;
import com.athena.eoffice.eoffice.replay.MovementReplay.Ev;
import com.athena.eoffice.goal.*;
import com.athena.eoffice.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Computes the productivity score:
 * <pre>overall = Σ weight(c) · component(c)   for c in {GOAL_ACHIEVEMENT, TIMELINESS, QUALITY, WORKLOAD}</pre>
 * Weights default to 0.40 / 0.25 / 0.20 / 0.15, are configurable (versioned, must sum to 1) and are
 * renormalised over components that have data in the period (the applied weights are stored on the score).
 * All components are stored, and each contributing record is stored as a {@link ScoreSource}.
 */
@Service
@RequiredArgsConstructor
public class ScoreService {

    static final int CHUNK = 1000;

    private final WeightSetRepository weightSets;
    private final ScoreRepository scores;
    private final ScoreSourceRepository sources;
    private final GoalRepository goals;
    private final TaskRepository tasks;
    private final EventRepo events;
    private final RuleSetService ruleSets;
    private final UserRepository users;
    private final AlertService alertService;
    private final AlertRepository alertRepo;
    private final AuditService audit;
    private final TransactionTemplate tx;

    @Value("${app.productivity.workload-capacity:15}") private int capacity;
    @Value("${app.productivity.max-forwards-for-quality:3}") private int maxForwards;
    @Value("${app.productivity.default-sla-days:5}") private int defaultSlaDays;

    public record ComputeResult(int scoresComputed, int alertsRaised, Long weightSetId, long millis) { }

    // ── weights ───────────────────────────────────────────────────────

    @Transactional
    public ScoreWeightSet activeWeights() {
        return weightSets.findFirstByOrderByIdDesc().orElseGet(() -> weightSets.save(ScoreWeightSet.builder()
                .goalAchievement(ScoreWeightSet.W_GOAL).timeliness(ScoreWeightSet.W_TIMELINESS)
                .quality(ScoreWeightSet.W_QUALITY).workload(ScoreWeightSet.W_WORKLOAD)
                .createdAt(Instant.now()).build()));
    }

    @Transactional
    public ScoreWeightSet setWeights(double goal, double timeliness, double quality, double workload, Long actorId) {
        for (double w : new double[]{goal, timeliness, quality, workload}) {
            if (Double.isNaN(w) || w < 0 || w > 1) throw new BusinessException("Each weight must be between 0 and 1");
        }
        double sum = goal + timeliness + quality + workload;
        if (Math.abs(sum - 1.0) > 1e-6) throw new BusinessException("Weights must sum to 1.0 (got " + sum + ")");
        ScoreWeightSet w = weightSets.save(ScoreWeightSet.builder().goalAchievement(goal).timeliness(timeliness)
                .quality(quality).workload(workload).createdAt(Instant.now()).createdBy(actorId).build());
        audit.append(actorId, "UPDATE", "SCORE_WEIGHTS", w.getId(), Map.of("goalAchievement", goal, "timeliness", timeliness,
                "quality", quality, "workload", workload));
        return w;
    }

    // ── compute ───────────────────────────────────────────────────────

    public ScoreCalculator.Params params() { return new ScoreCalculator.Params(capacity, maxForwards, defaultSlaDays); }

    public static ScoreCalculator.Weights toWeights(ScoreWeightSet w) {
        return new ScoreCalculator.Weights(w.getId(), w.getGoalAchievement(), w.getTimeliness(), w.getQuality(), w.getWorkload());
    }

    public static Ev toEv(EOfficeEvent e) {
        return new Ev(e.getId(), e.getWorkItemId(), e.getType(), e.getEmployeeId(), e.getTargetEmployeeId(), e.getOccurredAt(), e.getSubject(), e.getCategory());
    }

    public ComputeResult compute(Instant from, Instant to, String cycle, Collection<Long> userIds, Long actorId) {
        if (from == null || to == null || !to.isAfter(from)) throw new BusinessException("'to' must be after 'from'");
        long t0 = System.nanoTime();
        ScoreWeightSet w = activeWeights();
        RuleSetService.RuleSet rs = ruleSets.current();
        Instant cutoff = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.MILLIS);
        List<Long> ids = userIds == null || userIds.isEmpty() ? users.findActiveIds() : new ArrayList<>(userIds);
        String label = cycle != null && !cycle.isBlank() ? (cycle.length() > 80 ? cycle.substring(0, 80) : cycle) : from.toString().substring(0, 10) + ".." + to.toString().substring(0, 10);
        int computed = 0, raised = 0;
        for (int i = 0; i < ids.size(); i += CHUNK) {
            List<Long> chunk = ids.subList(i, Math.min(ids.size(), i + CHUNK));
            int[] r = tx.execute(s -> computeChunk(chunk, from, to, label, w, rs, cutoff));
            computed += r[0];
            raised += r[1];
        }
        int c = computed, a = raised;
        tx.executeWithoutResult(s -> audit.append(actorId, "COMPUTE", "PRODUCTIVITY_SCORES", null,
                Map.of("from", from.toString(), "to", to.toString(), "cycle", label, "scores", c, "alerts", a, "weightSetId", w.getId(),
                        "ruleSetVersion", rs.version(), "ingestCutoff", cutoff.toString())));
        return new ComputeResult(computed, raised, w.getId(), (System.nanoTime() - t0) / 1_000_000);
    }

    public record IncrementalResult(int touchedFiles, int affectedEmployees, int scoresRecomputed, long millis) { }

    /**
     * Incremental rescoring: after events were ingested, recompute only the scores that can have changed -
     * those of employees involved in a touched file, for periods ending after the earliest touched valid time.
     * Everything else keeps its stored score (and provenance) untouched.
     */
    public IncrementalResult rescoreAffected(Map<Long, Instant> touchedFiles, Long actorId) {
        long t0 = System.nanoTime();
        if (touchedFiles == null || touchedFiles.isEmpty()) return new IncrementalResult(0, 0, 0, 0);
        List<Long> files = new ArrayList<>(touchedFiles.keySet());
        Map<Long, Instant> userMin = new HashMap<>();
        for (int i = 0; i < files.size(); i += 5000) {
            for (Object[] r : events.findInvolvement(files.subList(i, Math.min(files.size(), i + 5000)))) {
                Instant tmin = touchedFiles.get((Long) r[0]);
                for (int k = 1; k <= 2; k++) if (r[k] != null) userMin.merge((Long) r[k], tmin, (a, b) -> a.isBefore(b) ? a : b);
            }
        }
        Instant global = userMin.values().stream().min(Comparator.naturalOrder()).orElse(null);
        if (global == null) return new IncrementalResult(files.size(), 0, 0, 0);
        List<Long> uids = new ArrayList<>(userMin.keySet());
        Map<List<Object>, Set<Long>> groups = new LinkedHashMap<>();
        for (int i = 0; i < uids.size(); i += 5000) {
            for (ProductivityScore s : scores.findAffectedBy(uids.subList(i, Math.min(uids.size(), i + 5000)), global)) {
                if (s.getPeriodEnd().isAfter(userMin.get(s.getUserId())))
                    groups.computeIfAbsent(Arrays.asList(s.getPeriodStart(), s.getPeriodEnd(), s.getCycle()), k -> new TreeSet<>()).add(s.getUserId());
            }
        }
        int recomputed = 0;
        for (var g : groups.entrySet()) {
            recomputed += compute((Instant) g.getKey().get(0), (Instant) g.getKey().get(1), (String) g.getKey().get(2), g.getValue(), actorId).scoresComputed();
        }
        return new IncrementalResult(files.size(), userMin.size(), recomputed, (System.nanoTime() - t0) / 1_000_000);
    }

    /** Loads the calculator inputs of many users at once (batched queries). */
    public Map<Long, ScoreCalculator.Inputs> loadInputs(List<Long> ids, Instant from, Instant to, ScoreWeightSet w,
                                                       RuleSetService.RuleSet rs, Instant cutoff) {
        LocalDate fromDate = from.atZone(ZoneOffset.UTC).toLocalDate();
        LocalDate toDate = to.atZone(ZoneOffset.UTC).toLocalDate();
        Map<Long, List<Goal>> goalsBy = goals.findActiveIndividualGoals(ids, fromDate, toDate).stream()
                .collect(Collectors.groupingBy(Goal::getOwnerId));
        Map<Long, List<Task>> tasksBy = tasks.findByAssigneeIdIn(ids).stream()
                .collect(Collectors.groupingBy(Task::getAssigneeId));

        List<Long> files = events.findTouchedWorkItems(ids, cutoff);
        Set<Long> idSet = new HashSet<>(ids);
        Map<Long, List<Ev>> evByUser = new HashMap<>();
        for (int i = 0; i < files.size(); i += 5000) {
            List<EOfficeEvent> evs = events.findForScoring(files.subList(i, Math.min(files.size(), i + 5000)), cutoff, to);
            Map<Long, List<EOfficeEvent>> byFile = evs.stream().collect(Collectors.groupingBy(EOfficeEvent::getWorkItemId));
            for (List<EOfficeEvent> fe : byFile.values()) {
                Set<Long> actors = new HashSet<>();
                for (EOfficeEvent e : fe) {
                    if (e.getEmployeeId() != null && idSet.contains(e.getEmployeeId())) actors.add(e.getEmployeeId());
                    if (e.getTargetEmployeeId() != null && idSet.contains(e.getTargetEmployeeId())) actors.add(e.getTargetEmployeeId());
                }
                List<Ev> conv = fe.stream().map(ScoreService::toEv).toList();
                for (Long u : actors) evByUser.computeIfAbsent(u, k -> new ArrayList<>()).addAll(conv);
            }
        }
        ScoreCalculator.Weights cw = toWeights(w);
        Map<Long, ScoreCalculator.Inputs> out = new LinkedHashMap<>();
        for (Long uid : ids) {
            List<ScoreCalculator.GoalIn> g = goalsBy.getOrDefault(uid, List.of()).stream().map(x -> new ScoreCalculator.GoalIn(x.getId(), x.getProgress())).toList();
            List<ScoreCalculator.TaskIn> t = tasksBy.getOrDefault(uid, List.of()).stream()
                    .map(x -> new ScoreCalculator.TaskIn(x.getId(), x.getStatus(), x.getDueDate(), x.getCompletedAt() == null ? null : x.getCompletedAt().truncatedTo(java.time.temporal.ChronoUnit.MILLIS))).toList();
            out.put(uid, new ScoreCalculator.Inputs(uid, from, to, params(), cw, rs.version(), rs.hash(), rs.rules(), g, t,
                    evByUser.getOrDefault(uid, List.of())));
        }
        return out;
    }

    private int[] computeChunk(List<Long> ids, Instant from, Instant to, String label, ScoreWeightSet w,
                               RuleSetService.RuleSet rs, Instant cutoff) {
        Map<Long, ScoreCalculator.Inputs> inputs = loadInputs(ids, from, to, w, rs, cutoff);

        Map<Long, ProductivityScore> existing = scores.findByUserIdInAndPeriodStartAndPeriodEnd(ids, from, to).stream()
                .collect(Collectors.toMap(ProductivityScore::getUserId, x -> x));
        if (!existing.isEmpty()) {
            List<Long> sids = existing.values().stream().map(ProductivityScore::getId).toList();
            sources.deleteByScoreIds(sids);
            alertRepo.deleteByScoreIds(sids);
        }

        Instant now = Instant.now();
        List<ProductivityScore> out = new ArrayList<>(ids.size());
        Map<Long, List<ScoreSource>> srcByUser = new HashMap<>();

        for (Long uid : ids) {
            ScoreCalculator.Inputs in = inputs.get(uid);
            ScoreCalculator.Result r = ScoreCalculator.calculate(in);
            List<ScoreProvenance.Leaf> leaves = ScoreProvenance.leaves(in.events());
            String evHash = ScoreProvenance.eventsHash(leaves);
            String mutable = ScoreProvenance.mutableJson(in);

            ProductivityScore s = existing.get(uid);
            if (s == null) s = ProductivityScore.builder().userId(uid).periodStart(from).periodEnd(to).build();
            s.setCycle(label); s.setGoalAchievement(r.goal()); s.setTimeliness(r.timeliness()); s.setQuality(r.quality()); s.setWorkload(r.workload());
            s.setOverall(r.overall()); s.setWGoal(r.wGoal()); s.setWTimeliness(r.wTimeliness()); s.setWQuality(r.wQuality()); s.setWWorkload(r.wWorkload());
            s.setWeightSetId(w.getId()); s.setComputedAt(now);
            s.setRuleSetVersion(rs.version()); s.setIngestCutoff(cutoff);
            s.setEventsHash(evHash); s.setInputsHash(ScoreProvenance.inputsHash(in, mutable, evHash));
            s.setResultHash(ScoreProvenance.resultHash(r));
            s.setSnapshotJson(ScoreProvenance.snapshot(mutable, leaves));
            out.add(s);
            List<ScoreSource> src = new ArrayList<>();
            for (ScoreCalculator.Src x : r.sources()) src.add(src(x.component(), x.type(), x.id(), x.note()));
            srcByUser.put(uid, src);
        }
        scores.saveAll(out);
        List<ScoreSource> allSrc = new ArrayList<>();
        for (ProductivityScore s : out) {
            for (ScoreSource x : srcByUser.get(s.getUserId())) { x.setScoreId(s.getId()); allSrc.add(x); }
        }
        sources.saveAll(allSrc);

        // alerts vs previous period
        Map<Long, ProductivityScore> prev = new HashMap<>();
        Map<Long, List<ProductivityScore>> hist = new HashMap<>();
        for (ProductivityScore p : scores.findEarlier(ids, from)) {              // ordered newest first
            prev.putIfAbsent(p.getUserId(), p);
            List<ProductivityScore> l = hist.computeIfAbsent(p.getUserId(), k -> new ArrayList<>());
            if (l.size() < 12) l.add(p);
        }
        List<Alert> raised = new ArrayList<>();
        for (ProductivityScore s : out) raised.addAll(alertService.evaluate(s, prev.get(s.getUserId()), hist.getOrDefault(s.getUserId(), List.of())));
        alertRepo.saveAll(raised);
        return new int[]{out.size(), raised.size()};
    }

    private static ScoreSource src(Component c, String type, Long id, String note) {
        return ScoreSource.builder().component(c).sourceType(type).sourceId(id).note(note.length() > 160 ? note.substring(0, 160) : note).build();
    }
}
