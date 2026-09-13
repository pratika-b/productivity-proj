package com.athena.eoffice.common.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.List;

/**
 * Standard error response envelope returned by the GlobalExceptionHandler.
 *
 * <pre>
 * {
 *   "success": false,
 *   "status": 400,
 *   "error": "BAD_REQUEST",
 *   "message": "Validation failed",
 *   "path": "/api/goals",
 *   "fieldErrors": [ { "field": "title", "message": "must not be blank" } ],
 *   "timestamp": "2026-09-13T10:00:00Z"
 * }
 * </pre>
 */
@Getter
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ApiError {

    private final boolean success = false;
    private final int status;
    private final String error;
    private final String message;
    private final String path;
    private final List<FieldError> fieldErrors;
    private final Instant timestamp;

    /**
     * Represents a per-field validation error.
     */
    @Getter
    @Builder
    public static class FieldError {
        private final String field;
        private final Object rejectedValue;
        private final String message;
    }
}
