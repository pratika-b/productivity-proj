package com.athena.eoffice.goal;

import com.athena.eoffice.audit.AuditService;
import com.athena.eoffice.common.exception.BusinessException;
import com.athena.eoffice.common.exception.ForbiddenException;
import com.athena.eoffice.common.exception.ResourceNotFoundException;
import com.athena.eoffice.organization.DepartmentRepository;
import com.athena.eoffice.organization.Team;
import com.athena.eoffice.organization.TeamRepository;
import com.athena.eoffice.user.Role;
import com.athena.eoffice.user.User;
import com.athena.eoffice.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

/**
 * OKR engine. Invariants enforced here (not in the client):
 * <ul>
 *   <li>cascade ORGANIZATION → DEPARTMENT → TEAM → INDIVIDUAL; a parent must be exactly one level up and
 *       inside the child's enclosing organisational scope (same department / same team);</li>
 *   <li>progress is always computed server-side (KR = current/target, goal = weighted KRs or mean of active children);</li>
 *   <li>goals are cancelled, never deleted — cancellation cascades to descendants and drops out of roll-ups.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class GoalService {

    private final GoalRepository goals;
    private final KeyResultRepository keyResults;
    private final TaskRepository tasks;
    private final UserRepository users;
    private final TeamRepository teams;
    private final DepartmentRepository departments;
    private final AuditService audit;

    public record CreateGoal(GoalLevel level, String title, String description, LocalDate startDate, LocalDate dueDate,
                             Long parentGoalId, Long departmentId, Long teamId, Long ownerId, String cycle) { }

    // ── create ────────────────────────────────────────────────────────

    @Transactional
    public Goal create(CreateGoal r, User actor) {
        if (r.level() == null || r.title() == null || r.title().isBlank() || r.startDate() == null || r.dueDate() == null) {
            throw new BusinessException("level, title, startDate and dueDate are required");
        }
        if (r.dueDate().isBefore(r.startDate())) throw new BusinessException("dueDate must not be before startDate");

        Goal parent = null;
        if (r.level() == GoalLevel.ORGANIZATION) {
            if (r.parentGoalId() != null) throw new BusinessException("An organization goal cannot have a parent");
        } else {
            if (r.parentGoalId() == null) throw new BusinessException("A " + r.level() + " goal requires parentGoalId");
            parent = goals.findById(r.parentGoalId())
                    .orElseThrow(() -> new ResourceNotFoundException("Parent goal " + r.parentGoalId() + " not found"));
            if (parent.getLevel() != r.level().parentLevel()) {
                throw new BusinessException("Parent of a " + r.level() + " goal must be a " + r.level().parentLevel()
                        + " goal, but goal " + parent.getId() + " is " + parent.getLevel());
            }
            if (parent.getStatus() == GoalStatus.CANCELLED) throw new BusinessException("Parent goal is cancelled");
        }

        Long deptId = null, teamId = null, ownerId = actor.getId();
        switch (r.level()) {
            case ORGANIZATION -> requireRole(actor, Role.ADMIN);
            case DEPARTMENT -> {
                if (r.departmentId() == null || !departments.existsById(r.departmentId())) {
                    throw new BusinessException("A valid departmentId is required for a DEPARTMENT goal");
                }
                deptId = r.departmentId();
                if (!(actor.getRole() == Role.ADMIN
                        || (actor.getRole() == Role.DEPARTMENT_HEAD && deptId.equals(actor.getDepartmentId())))) {
                    throw new ForbiddenException("Not allowed to create goals for department " + deptId);
                }
            }
            case TEAM -> {
                if (r.teamId() == null) throw new BusinessException("teamId is required for a TEAM goal");
                Team t = teams.findById(r.teamId()).orElseThrow(() -> new BusinessException("Unknown team " + r.teamId()));
                if (!t.getDepartmentId().equals(parent.getDepartmentId())) {
                    throw new BusinessException("Team " + t.getId() + " is outside the parent goal's department "
                            + parent.getDepartmentId());
                }
                deptId = t.getDepartmentId();
                teamId = t.getId();
                boolean ok = actor.getRole() == Role.ADMIN
                        || (actor.getRole() == Role.DEPARTMENT_HEAD && deptId.equals(actor.getDepartmentId()))
                        || (actor.getRole() == Role.TEAM_HEAD && teamId.equals(actor.getTeamId()));
                if (!ok) throw new ForbiddenException("Not allowed to create goals for team " + teamId);
            }
            case INDIVIDUAL -> {
                ownerId = r.ownerId() != null ? r.ownerId() : actor.getId();
                User owner = users.findById(ownerId).orElseThrow(() -> new BusinessException("Unknown owner " + r.ownerId()));
                if (owner.getTeamId() == null || !owner.getTeamId().equals(parent.getTeamId())) {
                    throw new BusinessException("Owner " + ownerId + " is not a member of the parent goal's team "
                            + parent.getTeamId());
                }
                deptId = owner.getDepartmentId();
                teamId = owner.getTeamId();
                if (!CurrentUserScope.canAct(actor, owner)) {
                    throw new ForbiddenException("Not allowed to create goals for user " + ownerId);
                }
            }
        }

        Goal g = goals.save(Goal.builder().level(r.level()).title(r.title()).description(r.description())
                .status(GoalStatus.ACTIVE).progress(0).startDate(r.startDate()).dueDate(r.dueDate())
                .parentGoalId(parent == null ? null : parent.getId()).ownerId(ownerId)
                .departmentId(deptId).teamId(teamId).cycle(r.cycle()).createdAt(Instant.now()).build());
        audit.append(actor.getId(), "CREATE", "GOAL", g.getId(), Map.of("level", g.getLevel().name(), "title", g.getTitle(),
                "parentGoalId", String.valueOf(g.getParentGoalId()), "ownerId", g.getOwnerId()));
        if (parent != null) recompute(parent);
        return g;
    }

    // ── cancel (never delete) ─────────────────────────────────────────

    @Transactional
    public Goal cancel(Long goalId, String reason, User actor) {
        Goal g = get(goalId);
        requireManage(actor, g);
        if (g.getStatus() == GoalStatus.CANCELLED) return g;
        if (reason == null || reason.isBlank()) throw new BusinessException("A cancellation reason is required");
        Deque<Goal> queue = new ArrayDeque<>(List.of(g));
        List<Long> cancelled = new ArrayList<>();
        Instant now = Instant.now();
        while (!queue.isEmpty()) {
            Goal x = queue.poll();
            if (x.getStatus() == GoalStatus.CANCELLED) continue;
            x.setStatus(GoalStatus.CANCELLED);
            x.setCancelledAt(now);
            x.setCancelledBy(actor.getId());
            x.setCancelReason(x == g ? reason : "Parent goal " + g.getId() + " cancelled: " + reason);
            goals.save(x);
            cancelled.add(x.getId());
            queue.addAll(goals.findByParentGoalId(x.getId()));
        }
        audit.append(actor.getId(), "CANCEL", "GOAL", g.getId(), Map.of("reason", reason, "cancelledGoalIds", cancelled));
        if (g.getParentGoalId() != null) recompute(get(g.getParentGoalId()));
        return g;
    }

    // ── key results ───────────────────────────────────────────────────

    public record CreateKeyResult(String title, MetricType metricType, Double targetValue, Double currentValue,
                                  String unit, Double weight) { }

    @Transactional
    public KeyResult addKeyResult(Long goalId, CreateKeyResult r, User actor) {
        Goal g = get(goalId);
        requireManage(actor, g);
        requireActive(g);
        if (r.title() == null || r.title().isBlank() || r.metricType() == null || r.targetValue() == null || r.targetValue() <= 0) {
            throw new BusinessException("title, metricType and a positive targetValue are required");
        }
        double w = r.weight() == null ? 1.0 : r.weight();
        if (w <= 0) throw new BusinessException("weight must be positive");
        double cur = r.currentValue() == null ? 0 : r.currentValue();
        KeyResult kr = keyResults.save(KeyResult.builder().goalId(goalId).title(r.title()).metricType(r.metricType())
                .targetValue(r.targetValue()).currentValue(cur).unit(r.unit()).weight(w)
                .progress(KeyResult.computeProgress(r.metricType(), cur, r.targetValue())).build());
        audit.append(actor.getId(), "CREATE", "KEY_RESULT", kr.getId(),
                Map.of("goalId", goalId, "title", kr.getTitle(), "target", kr.getTargetValue()));
        recompute(g);
        return kr;
    }

    @Transactional
    public KeyResult updateKeyResultValue(Long krId, double currentValue, User actor) {
        KeyResult kr = keyResults.findById(krId).orElseThrow(() -> new ResourceNotFoundException("Key result " + krId + " not found"));
        Goal g = get(kr.getGoalId());
        requireManage(actor, g);
        requireActive(g);
        if (currentValue < 0) throw new BusinessException("currentValue must not be negative");
        double old = kr.getCurrentValue();
        applyKrValue(kr, currentValue);
        audit.append(actor.getId(), "UPDATE", "KEY_RESULT", krId, Map.of("old", old, "new", currentValue, "progress", kr.getProgress()));
        recompute(g);
        return kr;
    }

    /** System-path increment (e-Office disposals). Caller audits. Returns the goal to recompute. */
    @Transactional
    public void incrementKeyResult(Long krId, double delta) {
        keyResults.findById(krId).ifPresent(kr -> {
            Goal g = get(kr.getGoalId());
            if (g.getStatus() == GoalStatus.CANCELLED) return;
            applyKrValue(kr, kr.getCurrentValue() + delta);
            recompute(g);
        });
    }

    private void applyKrValue(KeyResult kr, double v) {
        kr.setCurrentValue(v);
        kr.setProgress(KeyResult.computeProgress(kr.getMetricType(), v, kr.getTargetValue()));
        keyResults.save(kr);
    }

    // ── tasks ─────────────────────────────────────────────────────────

    public record CreateTask(String title, Long assigneeId, LocalDate dueDate) { }

    @Transactional
    public Task addTask(Long krId, CreateTask r, User actor) {
        KeyResult kr = keyResults.findById(krId).orElseThrow(() -> new ResourceNotFoundException("Key result " + krId + " not found"));
        Goal g = get(kr.getGoalId());
        requireManage(actor, g);
        requireActive(g);
        if (r.title() == null || r.title().isBlank()) throw new BusinessException("title is required");
        if (r.assigneeId() != null && !users.existsById(r.assigneeId())) throw new BusinessException("Unknown assignee");
        Task t = tasks.save(Task.builder().keyResultId(krId).title(r.title()).assigneeId(r.assigneeId())
                .status(TaskStatus.TODO).dueDate(r.dueDate()).build());
        audit.append(actor.getId(), "CREATE", "TASK", t.getId(), Map.of("keyResultId", krId, "title", t.getTitle()));
        return t;
    }

    @Transactional
    public Task updateTaskStatus(Long taskId, TaskStatus status, User actor) {
        Task t = tasks.findById(taskId).orElseThrow(() -> new ResourceNotFoundException("Task " + taskId + " not found"));
        KeyResult kr = keyResults.findById(t.getKeyResultId()).orElseThrow();
        Goal g = get(kr.getGoalId());
        boolean assignee = actor.getId().equals(t.getAssigneeId());
        if (!assignee) requireManage(actor, g);
        requireActive(g);
        TaskStatus old = t.getStatus();
        t.setStatus(status);
        t.setCompletedAt(status == TaskStatus.DONE ? (old == TaskStatus.DONE ? t.getCompletedAt() : Instant.now()) : null);
        tasks.save(t);
        audit.append(actor.getId(), "UPDATE", "TASK", taskId, Map.of("old", old.name(), "new", status.name()));
        return t;
    }

    // ── roll-up ───────────────────────────────────────────────────────

    /** Recomputes {@code g} from its active children (or, for leaves, its KRs) and propagates to ancestors. */
    @Transactional
    public void recompute(Goal g) {
        Goal cur = g;
        while (cur != null) {
            List<Goal> kids = goals.findByParentGoalId(cur.getId()).stream()
                    .filter(k -> k.getStatus() == GoalStatus.ACTIVE).toList();
            double p;
            if (!kids.isEmpty()) {
                p = kids.stream().mapToDouble(Goal::getProgress).average().orElse(0);
            } else {
                List<KeyResult> krs = keyResults.findByGoalId(cur.getId());
                double wsum = krs.stream().mapToDouble(KeyResult::getWeight).sum();
                p = wsum == 0 ? 0 : krs.stream().mapToDouble(k -> k.getProgress() * k.getWeight()).sum() / wsum;
            }
            cur.setProgress(Math.round(p * 100.0) / 100.0);
            goals.save(cur);
            cur = cur.getParentGoalId() == null ? null : goals.findById(cur.getParentGoalId()).orElse(null);
        }
    }

    // ── tree ──────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public Map<String, Object> tree(Long goalId, int maxDepth) {
        return node(get(goalId), maxDepth);
    }

    private Map<String, Object> node(Goal g, int depth) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", g.getId());
        m.put("level", g.getLevel());
        m.put("title", g.getTitle());
        m.put("status", g.getStatus());
        m.put("progress", g.getProgress());
        if (depth > 0) {
            m.put("children", goals.findByParentGoalId(g.getId()).stream().map(c -> node(c, depth - 1)).toList());
        }
        return m;
    }

    // ── helpers ───────────────────────────────────────────────────────

    public Goal get(Long id) {
        return goals.findById(id).orElseThrow(() -> new ResourceNotFoundException("Goal " + id + " not found"));
    }

    private void requireActive(Goal g) {
        if (g.getStatus() == GoalStatus.CANCELLED) throw new BusinessException("Goal " + g.getId() + " is cancelled and read-only");
    }

    private void requireRole(User actor, Role role) {
        if (actor.getRole() != role) throw new ForbiddenException("Requires role " + role);
    }

    public void requireManage(User actor, Goal g) {
        if (!canManage(actor, g)) throw new ForbiddenException("Not allowed to modify goal " + g.getId());
    }

    public static boolean canManage(User actor, Goal g) {
        return switch (actor.getRole()) {
            case ADMIN -> true;
            case DEPARTMENT_HEAD -> g.getLevel() != GoalLevel.ORGANIZATION && g.getDepartmentId() != null
                    && g.getDepartmentId().equals(actor.getDepartmentId());
            case TEAM_HEAD -> (g.getLevel() == GoalLevel.TEAM || g.getLevel() == GoalLevel.INDIVIDUAL)
                    && g.getTeamId() != null && g.getTeamId().equals(actor.getTeamId());
            case EMPLOYEE -> g.getLevel() == GoalLevel.INDIVIDUAL && actor.getId().equals(g.getOwnerId());
        };
    }

    /** Scope check for acting on behalf of another user. */
    static final class CurrentUserScope {
        static boolean canAct(User actor, User target) {
            return com.athena.eoffice.common.security.CurrentUser.canAccessUser(actor, target);
        }
    }
}
