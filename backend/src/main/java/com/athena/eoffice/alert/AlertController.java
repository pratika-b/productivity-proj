package com.athena.eoffice.alert;

import com.athena.eoffice.audit.AuditService;
import com.athena.eoffice.common.exception.ForbiddenException;
import com.athena.eoffice.common.exception.ResourceNotFoundException;
import com.athena.eoffice.common.response.ApiResponse;
import com.athena.eoffice.common.security.CurrentUser;
import com.athena.eoffice.user.Role;
import com.athena.eoffice.user.User;
import com.athena.eoffice.user.UserRepository;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/** Read + acknowledge only. There is deliberately no endpoint through which an alert changes any other data. */
@RestController
@RequestMapping("/alerts")
@RequiredArgsConstructor
@Tag(name = "Alerts (advisory)")
public class AlertController {

    private final AlertRepository alerts;
    private final UserRepository users;
    private final CurrentUser currentUser;
    private final AuditService audit;

    @GetMapping
    public ApiResponse<List<Alert>> list(@RequestParam(required = false) Long userId,
                                         @RequestParam(required = false) Alert.Status status,
                                         @RequestParam(defaultValue = "100") int limit) {
        User actor = currentUser.get();
        if (userId == null && actor.getRole() != Role.ADMIN) userId = actor.getId();
        if (userId != null) assertCanSee(actor, userId);
        return ApiResponse.ok(alerts.search(userId, status, PageRequest.of(0, Math.min(limit, 500))));
    }

    @PostMapping("/{id}/acknowledge")
    @Transactional
    public ApiResponse<Alert> acknowledge(@PathVariable Long id) {
        User actor = currentUser.get();
        Alert a = alerts.findById(id).orElseThrow(() -> new ResourceNotFoundException("Alert " + id + " not found"));
        assertCanSee(actor, a.getUserId());
        a.setStatus(Alert.Status.ACKNOWLEDGED);
        a.setAcknowledgedBy(actor.getId());
        a.setAcknowledgedAt(Instant.now());
        alerts.save(a);
        audit.append(actor.getId(), "ACK", "ALERT", id, Map.of("ruleCode", a.getRuleCode()));
        return ApiResponse.ok(a);
    }

    private void assertCanSee(User actor, Long targetUserId) {
        User target = users.findById(targetUserId).orElseThrow(() -> new ResourceNotFoundException("User not found"));
        if (!CurrentUser.canAccessUser(actor, target)) throw new ForbiddenException("Not allowed to view this user's alerts");
    }
}
