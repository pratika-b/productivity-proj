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

    /** Pull from the configured adapter (idempotent: re-running never double counts). */
    @PostMapping("/sync")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Object> sync(@RequestParam(required = false) Instant since,
                                    @RequestParam(defaultValue = "5000") int limit) {
        var fetched = adapter.fetchEvents(since, Math.min(limit, IngestionService.MAX_BATCH));
        var result = ingestion.ingest(fetched, currentUser.get().getId(), "adapter:" + adapter.name());
        return ApiResponse.ok("Sync complete (" + adapter.name() + ")", result);
    }

    /** Push events directly (webhook-style). Same idempotent pipeline as {@link #sync}. */
    @PostMapping("/events")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<IngestionService.IngestResult> push(@RequestBody EventsRequest req) {
        return ApiResponse.ok(ingestion.ingest(req.events(), currentUser.get().getId(), "push"));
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
