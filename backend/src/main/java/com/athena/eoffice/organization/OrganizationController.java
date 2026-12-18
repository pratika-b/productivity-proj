package com.athena.eoffice.organization;

import com.athena.eoffice.audit.AuditService;
import com.athena.eoffice.common.exception.BusinessException;
import com.athena.eoffice.common.exception.ResourceNotFoundException;
import com.athena.eoffice.common.response.ApiResponse;
import com.athena.eoffice.common.security.CurrentUser;
import com.athena.eoffice.user.User;
import com.athena.eoffice.user.UserRepository;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** Minimal organisation management: departments, teams, and employee assignment (ADMIN only). */
@RestController
@RequestMapping("/org")
@RequiredArgsConstructor
@Tag(name = "Organization")
public class OrganizationController {

    public record NameRequest(@NotBlank String name) { }
    public record TeamRequest(@NotBlank String name, @NotNull Long departmentId) { }
    public record AssignRequest(@NotNull Long userId, Long departmentId, Long teamId) { }

    private final DepartmentRepository departments;
    private final TeamRepository teams;
    private final UserRepository users;
    private final AuditService audit;
    private final CurrentUser currentUser;

    @PostMapping("/departments")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public ResponseEntity<ApiResponse<Department>> createDepartment(@Valid @RequestBody NameRequest req) {
        Department d = departments.save(Department.builder().name(req.name()).build());
        audit.append(currentUser.get().getId(), "CREATE", "DEPARTMENT", d.getId(), Map.of("name", d.getName()));
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok("Department created", d));
    }

    @PostMapping("/teams")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public ResponseEntity<ApiResponse<Team>> createTeam(@Valid @RequestBody TeamRequest req) {
        departments.findById(req.departmentId())
                .orElseThrow(() -> new ResourceNotFoundException("Department " + req.departmentId() + " not found"));
        Team t = teams.save(Team.builder().name(req.name()).departmentId(req.departmentId()).build());
        audit.append(currentUser.get().getId(), "CREATE", "TEAM", t.getId(),
                Map.of("name", t.getName(), "departmentId", t.getDepartmentId()));
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok("Team created", t));
    }

    @PutMapping("/assignments")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public ApiResponse<Map<String, Object>> assign(@Valid @RequestBody AssignRequest req) {
        User u = users.findById(req.userId())
                .orElseThrow(() -> new ResourceNotFoundException("User " + req.userId() + " not found"));
        Long dept = req.departmentId();
        if (req.teamId() != null) {
            Team t = teams.findById(req.teamId())
                    .orElseThrow(() -> new ResourceNotFoundException("Team " + req.teamId() + " not found"));
            if (dept != null && !dept.equals(t.getDepartmentId())) {
                throw new BusinessException("Team " + t.getId() + " does not belong to department " + dept);
            }
            dept = t.getDepartmentId();
        } else if (dept != null && !departments.existsById(dept)) {
            throw new ResourceNotFoundException("Department " + dept + " not found");
        }
        u.setDepartmentId(dept);
        u.setTeamId(req.teamId());
        users.save(u);
        audit.append(currentUser.get().getId(), "UPDATE", "USER_ASSIGNMENT", u.getId(),
                Map.of("departmentId", String.valueOf(dept), "teamId", String.valueOf(req.teamId())));
        return ApiResponse.ok("Assignment updated",
                Map.of("userId", u.getId(), "departmentId", String.valueOf(dept), "teamId", String.valueOf(req.teamId())));
    }

    @GetMapping("/departments")
    public ApiResponse<List<Department>> listDepartments() {
        return ApiResponse.ok(departments.findAll());
    }

    @GetMapping("/teams")
    public ApiResponse<List<Team>> listTeams(@RequestParam(required = false) Long departmentId) {
        return ApiResponse.ok(departmentId == null ? teams.findAll() : teams.findByDepartmentId(departmentId));
    }
}
