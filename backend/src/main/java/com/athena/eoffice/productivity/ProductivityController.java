package com.athena.eoffice.productivity;

import com.athena.eoffice.common.exception.ForbiddenException;
import com.athena.eoffice.common.exception.ResourceNotFoundException;
import com.athena.eoffice.common.response.ApiResponse;
import com.athena.eoffice.common.security.CurrentUser;
import com.athena.eoffice.eoffice.EventRepo;
import com.athena.eoffice.eoffice.WorkItemRepo;
import com.athena.eoffice.goal.GoalRepository;
import com.athena.eoffice.goal.TaskRepository;
import com.athena.eoffice.user.User;
import com.athena.eoffice.user.UserRepository;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/productivity")
@RequiredArgsConstructor
@Tag(name = "Productivity")
public class ProductivityController {

    public record WeightsRequest(double goalAchievement, double timeliness, double quality, double workload) { }
    public record ComputeRequest(Instant from, Instant to, String cycle, List<Long> userIds) { }

    private static final int TRACE_LIMIT = 500;

    private final ScoreService service;
    private final ScoreVerifier verifier;
    private final ScoreRepository scores;
    private final ScoreSourceRepository sources;
    private final UserRepository users;
    private final EventRepo events;
    private final WorkItemRepo workItems;
    private final TaskRepository tasks;
    private final GoalRepository goals;
    private final CurrentUser currentUser;

    @GetMapping("/weights")
    public ApiResponse<ScoreWeightSet> weights() { return ApiResponse.ok(service.activeWeights()); }

    @PutMapping("/weights")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<ScoreWeightSet> setWeights(@RequestBody WeightsRequest r) {
        return ApiResponse.ok("Weights updated",
                service.setWeights(r.goalAchievement(), r.timeliness(), r.quality(), r.workload(), currentUser.get().getId()));
    }

    @PostMapping("/scores/compute")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<ScoreService.ComputeResult> compute(@RequestBody ComputeRequest r) {
        return ApiResponse.ok(service.compute(r.from(), r.to(), r.cycle(), r.userIds(), currentUser.get().getId()));
    }

    @GetMapping("/scores")
    public ApiResponse<List<ProductivityScore>> history(@RequestParam(required = false) Long userId,
                                                        @RequestParam(defaultValue = "12") int limit) {
        User actor = currentUser.get();
        Long target = userId == null ? actor.getId() : userId;
        assertCanSee(actor, target);
        return ApiResponse.ok(scores.findByUserIdOrderByPeriodEndDesc(target, PageRequest.of(0, Math.min(limit, 100))));
    }

    @GetMapping("/scores/{id}")
    public ApiResponse<ProductivityScore> one(@PathVariable Long id) {
        ProductivityScore s = load(id);
        assertCanSee(currentUser.get(), s.getUserId());
        return ApiResponse.ok(s);
    }

    /** Recomputes the score from the event log, rule set and weights it was computed from, and reports any divergence. */
    @GetMapping("/scores/{id}/verify")
    public ApiResponse<ScoreVerifier.Verification> verify(@PathVariable Long id) {
        ProductivityScore s = load(id);
        assertCanSee(currentUser.get(), s.getUserId());
        return ApiResponse.ok(verifier.verify(id));
    }

    /** Full provenance: weights applied, each component, and the source records behind it. */
    @GetMapping("/scores/{id}/trace")
    public ApiResponse<Map<String, Object>> trace(@PathVariable Long id) {
        ProductivityScore s = load(id);
        assertCanSee(currentUser.get(), s.getUserId());
        List<ScoreSource> all = sources.findByScoreIdOrderByComponentAscIdAsc(id);

        Map<String, List<Long>> idsByType = new HashMap<>();
        for (ScoreSource x : all) idsByType.computeIfAbsent(x.getSourceType(), k -> new ArrayList<>()).add(x.getSourceId());
        Map<Long, Object> ev = events.findByIdIn(idsByType.getOrDefault(ScoreSource.EVENT, List.of())).stream()
                .collect(Collectors.toMap(e -> e.getId(), e -> (Object) e));
        Map<Long, Object> wi = workItems.findAllById(idsByType.getOrDefault(ScoreSource.WORK_ITEM, List.of())).stream()
                .collect(Collectors.toMap(e -> e.getId(), e -> (Object) e));
        Map<Long, Object> tk = tasks.findAllById(idsByType.getOrDefault(ScoreSource.TASK, List.of())).stream()
                .collect(Collectors.toMap(e -> e.getId(), e -> (Object) e));
        Map<Long, Object> gl = goals.findAllById(idsByType.getOrDefault(ScoreSource.GOAL, List.of())).stream()
                .collect(Collectors.toMap(e -> e.getId(), e -> (Object) e));

        Map<String, Object> components = new LinkedHashMap<>();
        for (Component c : Component.values()) {
            List<ScoreSource> mine = all.stream().filter(x -> x.getComponent() == c).toList();
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("value", s.component(c));
            m.put("appliedWeight", switch (c) { case GOAL_ACHIEVEMENT -> s.getWGoal(); case TIMELINESS -> s.getWTimeliness();
                case QUALITY -> s.getWQuality(); case WORKLOAD -> s.getWWorkload(); });
            m.put("sourceCount", mine.size());
            m.put("sources", mine.stream().limit(TRACE_LIMIT).map(x -> {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("type", x.getSourceType());
                row.put("id", x.getSourceId());
                row.put("note", x.getNote());
                Object rec = switch (x.getSourceType()) {
                    case ScoreSource.EVENT -> ev.get(x.getSourceId());
                    case ScoreSource.WORK_ITEM -> wi.get(x.getSourceId());
                    case ScoreSource.TASK -> tk.get(x.getSourceId());
                    default -> gl.get(x.getSourceId());
                };
                row.put("record", rec);
                return row;
            }).toList());
            components.put(c.name(), m);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("score", s);
        out.put("weightSetId", s.getWeightSetId());
        out.put("formula", "overall = sum(appliedWeight * value); configured weights renormalised over components with data");
        out.put("components", components);
        return ApiResponse.ok(out);
    }

    private ProductivityScore load(Long id) {
        return scores.findById(id).orElseThrow(() -> new ResourceNotFoundException("Score " + id + " not found"));
    }

    private void assertCanSee(User actor, Long targetId) {
        User target = users.findById(targetId).orElseThrow(() -> new ResourceNotFoundException("User not found"));
        if (!CurrentUser.canAccessUser(actor, target)) throw new ForbiddenException("Not allowed to view this user's scores");
    }
}
