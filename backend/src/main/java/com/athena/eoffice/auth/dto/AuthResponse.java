package com.athena.eoffice.auth.dto;

import lombok.Builder;
import lombok.Getter;

/**
 * Response body returned after a successful login or token refresh.
 *
 * Clients must store the accessToken in memory (not localStorage) for
 * security best practice. refreshToken may be stored in an httpOnly cookie.
 *
 * For this MVP the tokens are returned in the body; the frontend stores
 * the access token in memory and refresh token in localStorage.
 */
@Getter
@Builder
public class AuthResponse {

    private final String  accessToken;
    private final String  refreshToken;
    private final String  tokenType;        // always "Bearer"
    private final long    expiresInSeconds;

    // User info embedded to avoid an extra /me call after login
    private final Long    userId;
    private final String  email;
    private final String  fullName;
    private final String  role;
    private final boolean active;
}
