package com.athena.eoffice.health;

import com.athena.eoffice.common.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Map;

/**
 * Simple health/ping endpoint for readiness verification.
 * Accessible without authentication (no Spring Security configured yet).
 *
 * GET /api/health/ping
 */
@RestController
@RequestMapping("/health")
@RequiredArgsConstructor
@Tag(name = "Health", description = "Service liveness and readiness checks")
public class HealthController {

    @GetMapping("/ping")
    @Operation(summary = "Ping", description = "Returns 'pong' if the service is running.")
    public ResponseEntity<ApiResponse<Map<String, Object>>> ping() {
        Map<String, Object> payload = Map.of(
                "status", "UP",
                "service", "athena-eoffice",
                "timestamp", Instant.now().toString()
        );
        return ResponseEntity.ok(ApiResponse.ok("pong", payload));
    }
}
