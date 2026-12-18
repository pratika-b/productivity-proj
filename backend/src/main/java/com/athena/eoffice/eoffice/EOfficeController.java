package com.athena.eoffice.eoffice;

import com.athena.eoffice.audit.AuditService;
import com.athena.eoffice.common.exception.BusinessException;
import com.athena.eoffice.common.response.ApiResponse;
import com.athena.eoffice.common.security.CurrentUser;
import com.athena.eoffice.goal.KeyResultRepository;
import com.athena.eoffice.user.User;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/eoffice")
@RequiredArgsConstructor
@Tag(name = "e-Office integration")
public class EOfficeController {

    public record RuleRequest(String name, Integer priority, String category, String subjectRegex, Long keyResultId,
                              Boolean incrementOnDispose, Integer slaDays) { }
    public record EventsRequest(List<EOfficeEventDto> events) { }

    private final EOfficeAdapter adapter;
    private final IngestionService ingestion;
    private final RuleRepo rules;
    private final EventRepo events;
    private final WorkItemRepo workItems;
    private final KeyResultRepository keyResults;
    private final AuditService audit;
    private final CurrentUser currentUser;
    private final com.athena.eoffice.productivity.ScoreService scoreService;
    private final com.fasterxml.jackson.databind.ObjectMapper mapper;
    @org.springframework.beans.factory.annotation.Value("${app.scoring.rescore-on-ingest:true}") private boolean rescoreOnIngest;

    /** Pull from the configured adapter (idempotent: re-running never double counts). */
    @PostMapping("/sync")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Object> sync(@RequestParam(required = false) Instant since,
                                    @RequestParam(defaultValue = "5000") int limit) {
        var fetched = adapter.fetchEvents(since, Math.min(limit, IngestionService.MAX_BATCH));
        return ApiResponse.ok("Sync complete (" + adapter.name() + ")", ingestAndRescore(fetched, "adapter:" + adapter.name()));
    }

    /** Push events directly (webhook-style). Same idempotent pipeline as {@link #sync}. */
    @PostMapping("/events")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Map<String, Object>> push(@RequestBody EventsRequest req) {
        return ApiResponse.ok(ingestAndRescore(req.events(), "push"));
    }

    /**
     * Ingests, then (if enabled) incrementally rescores only the scores the new events can have changed.
     * Late and out-of-order events are handled the same way: replay is order-independent, so a rescore of the
     * affected scores equals a full recompute.
     */
    Map<String, Object> ingestAndRescore(List<EOfficeEventDto> batch, String source) {
        Long actor = currentUser.get().getId();
        var outcome = ingestion.ingestDetailed(batch, actor, source);
        Map<String, Object> out = new java.util.LinkedHashMap<>(mapper.convertValue(outcome.result(), new com.fasterxml.jackson.core.type.TypeReference<Map<String, Object>>() { }));
        if (rescoreOnIngest && !outcome.touchedWorkItems().isEmpty()) out.put("rescore", scoreService.rescoreAffected(outcome.touchedWorkItems(), actor));
        return out;
    }

    @GetMapping("/events")
    public ApiResponse<List<EOfficeEvent>> listEvents(@RequestParam Long employeeId, @RequestParam(defaultValue = "50") int limit) {
        User actor = currentUser.get();
        requireOwnOrAdmin(actor, employeeId);
        return ApiResponse.ok(events.findByEmployeeIdOrderByOccurredAtDesc(employeeId, PageRequest.of(0, Math.min(limit, 500))));
    }

    @GetMapping("/work-items")
    public ApiResponse<List<WorkItem>> listWorkItems(@RequestParam Long assigneeId, @RequestParam(defaultValue = "50") int limit) {
        requireOwnOrAdmin(currentUser.get(), assigneeId);
        return ApiResponse.ok(workItems.findByAssigneeIdOrderByIdDesc(assigneeId, PageRequest.of(0, Math.min(limit, 500))));
    }

    /** Replayed movement history of a file: who held it, when, for how long. Rebuilt from events, not from the work-item row. */
    @GetMapping("/work-items/{id}/movement")
    public ApiResponse<Map<String, Object>> movement(@PathVariable Long id) {
        WorkItem wi = workItems.findById(id).orElseThrow(() -> new com.athena.eoffice.common.exception.ResourceNotFoundException("Work item " + id + " not found"));
        List<EOfficeEvent> evs = events.findByWorkItemIdOrderByOccurredAtAscIdAsc(id);
        User actor = currentUser.get();
        boolean involved = evs.stream().anyMatch(e -> actor.getId().equals(e.getEmployeeId()) || actor.getId().equals(e.getTargetEmployeeId()));
        if (!involved) requireOwnOrAdmin(actor, -1L);
        var m = com.athena.eoffice.eoffice.replay.MovementReplay.replay(evs.stream().map(com.athena.eoffice.productivity.ScoreService::toEv).toList());
        List<Map<String, Object>> segs = new java.util.ArrayList<>();
        for (var sg : m.segments()) {
            Map<String, Object> row = new java.util.LinkedHashMap<>();
            row.put("employeeId", sg.employeeId()); row.put("from", sg.from()); row.put("to", sg.to());
            row.put("hours", sg.hours(m.disposedAt() != null ? m.disposedAt() : java.time.Instant.now()));
            segs.add(row);
        }
        Map<String, Object> out = new java.util.LinkedHashMap<>();
        out.put("workItemId", id); out.put("fileNumber", wi.getFileNumber());
        out.put("currentAssigneeId", wi.getAssigneeId());
        out.put("receivedAt", m.receivedAt()); out.put("disposedAt", m.disposedAt()); out.put("disposedBy", m.disposedBy());
        out.put("segments", segs); out.put("events", evs);
        return ApiResponse.ok(out);
    }

    @PostMapping("/rules")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public ResponseEntity<ApiResponse<LinkRule>> createRule(@RequestBody RuleRequest r) {
        if (r.name() == null || r.name().isBlank() || r.keyResultId() == null) throw new BusinessException("name and keyResultId are required");
        if (r.category() == null && r.subjectRegex() == null) throw new BusinessException("A rule needs a category and/or subjectRegex");
        if (!keyResults.existsById(r.keyResultId())) throw new BusinessException("Unknown key result " + r.keyResultId());
        if (r.subjectRegex() != null) {
            try { java.util.regex.Pattern.compile(r.subjectRegex()); } catch (Exception e) { throw new BusinessException("Invalid subjectRegex"); }
        }
        LinkRule saved = rules.save(LinkRule.builder().name(r.name()).priority(r.priority() == null ? 100 : r.priority())
                .category(r.category()).subjectRegex(r.subjectRegex()).keyResultId(r.keyResultId())
                .incrementOnDispose(r.incrementOnDispose() == null || r.incrementOnDispose()).slaDays(r.slaDays()).active(true).build());
        audit.append(currentUser.get().getId(), "CREATE", "LINK_RULE", saved.getId(),
                Map.of("name", saved.getName(), "keyResultId", saved.getKeyResultId(), "priority", saved.getPriority()));
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok("Rule created", saved));
    }

    @GetMapping("/rules")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<List<LinkRule>> listRules() {
        return ApiResponse.ok(rules.findAll());
    }

    private static void requireOwnOrAdmin(User actor, Long employeeId) {
        if (actor.getRole() != com.athena.eoffice.user.Role.ADMIN && !actor.getId().equals(employeeId)) {
            throw new com.athena.eoffice.common.exception.ForbiddenException("Only the employee or an admin may view this");
        }
    }
}
