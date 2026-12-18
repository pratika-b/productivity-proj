package com.athena.eoffice.productivity;

import com.athena.eoffice.alert.Alert;
import com.athena.eoffice.alert.AlertRepository;
import com.athena.eoffice.alert.AlertService;
import com.athena.eoffice.audit.AuditService;
import com.athena.eoffice.common.exception.BusinessException;
import com.athena.eoffice.eoffice.WorkItem;
import com.athena.eoffice.eoffice.WorkItemRepo;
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
    private final WorkItemRepo workItems;
    private final UserRepository users;
    private final AlertService alertService;
    private final AlertRepository alertRepo;
    private final AuditService audit;
    private final TransactionTemplate tx;

    @Value("${app.productivity.workload-capacity:15}") private int capacity;
    @Value("${app.productivity.max-forwards-for-quality:3}") private int maxForwards;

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

    public ComputeResult compute(Instant from, Instant to, String cycle, Collection<Long> userIds, Long actorId) {
        if (from == null || to == null || !to.isAfter(from)) throw new BusinessException("'to' must be after 'from'");
        long t0 = System.nanoTime();
        ScoreWeightSet w = activeWeights();
        List<Long> ids = userIds == null || userIds.isEmpty() ? users.findActiveIds() : new ArrayList<>(userIds);
        String label = cycle != null && !cycle.isBlank() ? (cycle.length() > 80 ? cycle.substring(0, 80) : cycle) : from.toString().substring(0, 10) + ".." + to.toString().substring(0, 10);
        int computed = 0, raised = 0;
        for (int i = 0; i < ids.size(); i += CHUNK) {
            List<Long> chunk = ids.subList(i, Math.min(ids.size(), i + CHUNK));
            int[] r = tx.execute(s -> computeChunk(chunk, from, to, label, w));
            computed += r[0];
            raised += r[1];
        }
        int c = computed, a = raised;
        tx.executeWithoutResult(s -> audit.append(actorId, "COMPUTE", "PRODUCTIVITY_SCORES", null,
                Map.of("from", from.toString(), "to", to.toString(), "cycle", label, "scores", c, "alerts", a, "weightSetId", w.getId())));
        return new ComputeResult(computed, raised, w.getId(), (System.nanoTime() - t0) / 1_000_000);
    }

    private int[] computeChunk(List<Long> ids, Instant from, Instant to, String label, ScoreWeightSet w) {
        LocalDate fromDate = from.atZone(ZoneOffset.UTC).toLocalDate();
        LocalDate toDate = to.atZone(ZoneOffset.UTC).toLocalDate();

        Map<Long, List<Goal>> goalsBy = goals.findActiveIndividualGoals(ids, fromDate, toDate).stream()
                .collect(Collectors.groupingBy(Goal::getOwnerId));
        Map<Long, List<WorkItem>> disposedBy = workItems.findDisposedBetween(ids, from, to).stream()
                .collect(Collectors.groupingBy(WorkItem::getDisposedById));
        Map<Long, List<WorkItem>> heldBy = workItems.findHeldAt(ids, to).stream()
                .collect(Collectors.groupingBy(WorkItem::getAssigneeId));
        Map<Long, List<Task>> tasksBy = tasks.findByAssigneeIdIn(ids).stream()
                .collect(Collectors.groupingBy(Task::getAssigneeId));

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
            List<ScoreSource> src = new ArrayList<>();
            Double goalC = null, timeC = null, qualC = null;

            List<Goal> gl = goalsBy.getOrDefault(uid, List.of());
            if (!gl.isEmpty()) {
                goalC = gl.stream().mapToDouble(Goal::getProgress).average().orElse(0);
                for (Goal g : gl) src.add(src(Component.GOAL_ACHIEVEMENT, ScoreSource.GOAL, g.getId(), "progress " + fmt(g.getProgress())));
            }

            List<WorkItem> disposed = disposedBy.getOrDefault(uid, List.of());
            List<WorkItem> held = heldBy.getOrDefault(uid, List.of());
            List<Task> myTasks = tasksBy.getOrDefault(uid, List.of());

            int total = 0, onTime = 0;
            for (WorkItem wi : disposed) {
                if (wi.getDueAt() == null) continue;
                total++;
                boolean ok = !wi.getDisposedAt().isAfter(wi.getDueAt());
                if (ok) onTime++;
                src.add(evtSrc(Component.TIMELINESS, wi, (ok ? "disposed on time" : "disposed late") + ": disposed " + wi.getDisposedAt() + ", due " + wi.getDueAt()));
            }
            for (WorkItem wi : held) {
                if (wi.getDueAt() != null && wi.getDueAt().isBefore(to)) {
                    total++;
                    src.add(src(Component.TIMELINESS, ScoreSource.WORK_ITEM, wi.getId(), "open and past due " + wi.getDueAt()));
                }
            }
            for (Task t : myTasks) {
                if (t.getDueDate() == null || t.getDueDate().isBefore(fromDate) || !t.getDueDate().isBefore(toDate)) continue;
                total++;
                boolean ok = t.getStatus() == TaskStatus.DONE && t.getCompletedAt() != null
                        && !t.getCompletedAt().isAfter(t.getDueDate().plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC));
                if (ok) onTime++;
                src.add(src(Component.TIMELINESS, ScoreSource.TASK, t.getId(), (ok ? "task done on time" : "task late or not done") + ", due " + t.getDueDate()));
            }
            if (total > 0) timeC = 100.0 * onTime / total;

            if (!disposed.isEmpty()) {
                int pass = 0;
                for (WorkItem wi : disposed) {
                    boolean ok = wi.getNotedCount() >= 1 && wi.getForwardCount() <= maxForwards;
                    if (ok) pass++;
                    src.add(evtSrc(Component.QUALITY, wi, (ok ? "pass" : "fail") + ": noted " + wi.getNotedCount() + "x, forwarded " + wi.getForwardCount() + "x"));
                }
                qualC = 100.0 * pass / disposed.size();
            }

            long openTasks = myTasks.stream().filter(t -> t.getStatus() != TaskStatus.DONE).count();
            long load = held.size() + openTasks;
            double workC = load <= capacity ? 100.0 : 100.0 * capacity / load;
            for (WorkItem wi : held) src.add(src(Component.WORKLOAD, ScoreSource.WORK_ITEM, wi.getId(), "open item held at period end"));
            for (Task t : myTasks) if (t.getStatus() != TaskStatus.DONE) src.add(src(Component.WORKLOAD, ScoreSource.TASK, t.getId(), "open task"));

            // effective weights: renormalise over components that have data
            double wg = goalC == null ? 0 : w.getGoalAchievement();
            double wt = timeC == null ? 0 : w.getTimeliness();
            double wq = qualC == null ? 0 : w.getQuality();
            double ww = w.getWorkload();
            double sum = wg + wt + wq + ww;
            if (sum <= 0) { wg = goalC == null ? 0 : 1; wt = timeC == null ? 0 : 1; wq = qualC == null ? 0 : 1; ww = 1; sum = wg + wt + wq + ww; }
            wg /= sum; wt /= sum; wq /= sum; ww /= sum;
            double overall = wg * nz(goalC) + wt * nz(timeC) + wq * nz(qualC) + ww * workC;

            ProductivityScore s = existing.get(uid);
            if (s == null) s = ProductivityScore.builder().userId(uid).periodStart(from).periodEnd(to).build();
            s.setCycle(label); s.setGoalAchievement(goalC); s.setTimeliness(timeC); s.setQuality(qualC); s.setWorkload(workC);
            s.setOverall(overall); s.setWGoal(wg); s.setWTimeliness(wt); s.setWQuality(wq); s.setWWorkload(ww);
            s.setWeightSetId(w.getId()); s.setComputedAt(now);
            out.add(s);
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
        for (ProductivityScore p : scores.findEarlier(ids, from)) prev.putIfAbsent(p.getUserId(), p);   // ordered newest first
        List<Alert> raised = new ArrayList<>();
        for (ProductivityScore s : out) raised.addAll(alertService.evaluate(s, prev.get(s.getUserId())));
        alertRepo.saveAll(raised);
        return new int[]{out.size(), raised.size()};
    }

    private static ScoreSource src(Component c, String type, Long id, String note) {
        return ScoreSource.builder().component(c).sourceType(type).sourceId(id).note(note.length() > 160 ? note.substring(0, 160) : note).build();
    }

    /** Disposal-derived sources point at the disposal EVENT (falls back to the work item). */
    private static ScoreSource evtSrc(Component c, WorkItem wi, String note) {
        return wi.getDisposalEventId() != null ? src(c, ScoreSource.EVENT, wi.getDisposalEventId(), note)
                : src(c, ScoreSource.WORK_ITEM, wi.getId(), note);
    }

    private static double nz(Double d) { return d == null ? 0 : d; }

    private static String fmt(double d) { return String.format(Locale.ROOT, "%.1f", d); }
}
