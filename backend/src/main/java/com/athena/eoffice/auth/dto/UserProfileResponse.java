package com.athena.eoffice.auth.dto;

import lombok.Builder;
import lombok.Getter;

import java.time.Instant;

/**
 * Response body for GET /api/auth/me — the current authenticated user's profile.
 */
@Getter
@Builder
public class UserProfileResponse {

    private final Long    id;
    private final String  email;
    private final String  fullName;
    private final String  employeeId;
    private final String  role;
    private final boolean active;
    private final Instant createdAt;
}
