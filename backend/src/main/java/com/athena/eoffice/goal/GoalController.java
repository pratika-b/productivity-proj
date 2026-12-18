package com.athena.eoffice.goal;

import com.athena.eoffice.common.response.ApiResponse;
import com.athena.eoffice.common.security.CurrentUser;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * Goals / Key Results / Tasks. There is intentionally no DELETE mapping anywhere in this controller:
 * goals are cancelled via {@code POST /goals/{id}/cancel}. Progress fields are read-only.
 */
@RestController
@RequiredArgsConstructor
@Tag(name = "Goals & OKRs")
public class GoalController {

    public record CancelRequest(String reason) { }
    public record KrValueRequest(@NotNull Double currentValue) { }
    public record TaskStatusRequest(@NotNull TaskStatus status) { }

    private final GoalService service;
    private final GoalRepository goals;
    private final KeyResultRepository keyResults;
    private final TaskRepository tasks;
    private final CurrentUser currentUser;

    @PostMapping("/goals")
    public ResponseEntity<ApiResponse<Goal>> create(@RequestBody GoalService.CreateGoal req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok("Goal created", service.create(req, currentUser.get())));
    }

    @GetMapping("/goals/{id}")
    public ApiResponse<Goal> get(@PathVariable Long id) {
        return ApiResponse.ok(service.get(id));
    }

    @GetMapping("/goals")
    public ApiResponse<List<Goal>> search(@RequestParam(required = false) GoalLevel level,
                                          @RequestParam(required = false) GoalStatus status,
                                          @RequestParam(required = false) Long ownerId,
                                          @RequestParam(required = false) Long departmentId,
                                          @RequestParam(required = false) Long teamId,
                                          @RequestParam(defaultValue = "100") int limit) {
        return ApiResponse.ok(goals.search(level, status, ownerId, departmentId, teamId, PageRequest.of(0, Math.min(limit, 500))));
    }

    @GetMapping("/goals/{id}/tree")
    public ApiResponse<Map<String, Object>> tree(@PathVariable Long id, @RequestParam(defaultValue = "4") int depth) {
        return ApiResponse.ok(service.tree(id, Math.min(depth, 6)));
    }

    @PostMapping("/goals/{id}/cancel")
    public ApiResponse<Goal> cancel(@PathVariable Long id, @RequestBody CancelRequest req) {
        return ApiResponse.ok("Goal cancelled", service.cancel(id, req.reason(), currentUser.get()));
    }

    @PostMapping("/goals/{id}/key-results")
    public ResponseEntity<ApiResponse<KeyResult>> addKr(@PathVariable Long id, @RequestBody GoalService.CreateKeyResult req) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Key result created", service.addKeyResult(id, req, currentUser.get())));
    }

    @GetMapping("/goals/{id}/key-results")
    public ApiResponse<List<KeyResult>> listKr(@PathVariable Long id) {
        return ApiResponse.ok(keyResults.findByGoalId(id));
    }

    @PutMapping("/key-results/{id}/value")
    public ApiResponse<KeyResult> updateKr(@PathVariable Long id, @RequestBody KrValueRequest req) {
        return ApiResponse.ok(service.updateKeyResultValue(id, req.currentValue(), currentUser.get()));
    }

    @PostMapping("/key-results/{id}/tasks")
    public ResponseEntity<ApiResponse<Task>> addTask(@PathVariable Long id, @RequestBody GoalService.CreateTask req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok("Task created", service.addTask(id, req, currentUser.get())));
    }

    @GetMapping("/key-results/{id}/tasks")
    public ApiResponse<List<Task>> listTasks(@PathVariable Long id) {
        return ApiResponse.ok(tasks.findByKeyResultId(id));
    }

    @PutMapping("/tasks/{id}/status")
    public ApiResponse<Task> taskStatus(@PathVariable Long id, @RequestBody TaskStatusRequest req) {
        return ApiResponse.ok(service.updateTaskStatus(id, req.status(), currentUser.get()));
    }
}
