package com.athena.eoffice.audit;

import com.athena.eoffice.common.response.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/audit")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Audit")
public class AuditController {

    private final AuditService audit;
    private final AuditLogRepository logs;

    /** Recomputes the whole hash chain; {@code valid=false} names the first broken sequence number. */
    @GetMapping("/verify")
    public ApiResponse<AuditService.VerifyResult> verify() {
        return ApiResponse.ok(audit.verify());
    }

    @GetMapping
    public ApiResponse<List<AuditLog>> list(@RequestParam(defaultValue = "0") long afterSeq,
                                            @RequestParam(defaultValue = "100") int limit) {
        return ApiResponse.ok(logs.findBySeqGreaterThanOrderBySeqAsc(afterSeq, PageRequest.of(0, Math.min(limit, 1000))));
    }
}
