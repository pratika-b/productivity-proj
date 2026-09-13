package com.athena.eoffice.auth;

import com.athena.eoffice.auth.dto.*;
import com.athena.eoffice.common.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

/**
 * Authentication endpoints.
 *
 * Public:
 *   POST /api/auth/login    — exchange credentials for tokens
 *   POST /api/auth/refresh  — exchange a refresh token for a new access token
 *
 * Protected (requires valid access token):
 *   GET  /api/auth/me       — return the current user's profile
 */
@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
@Tag(name = "Authentication", description = "Login, token refresh, and current-user profile")
public class AuthController {

    private final AuthService authService;

    // ── POST /auth/login ──────────────────────────────────────────────

    @PostMapping("/login")
    @Operation(
        summary = "Login",
        description = "Authenticate with email and password. Returns access + refresh tokens."
    )
    public ResponseEntity<ApiResponse<AuthResponse>> login(
            @Valid @RequestBody LoginRequest request) {

        AuthResponse auth = authService.login(request);
        return ResponseEntity.ok(ApiResponse.ok("Login successful", auth));
    }

    // ── POST /auth/refresh ────────────────────────────────────────────

    @PostMapping("/refresh")
    @Operation(
        summary = "Refresh access token",
        description = "Exchange a valid refresh token for a new access + refresh token pair."
    )
    public ResponseEntity<ApiResponse<AuthResponse>> refresh(
            @Valid @RequestBody RefreshTokenRequest request) {

        AuthResponse auth = authService.refresh(request);
        return ResponseEntity.ok(ApiResponse.ok("Token refreshed", auth));
    }

    // ── GET /auth/me ──────────────────────────────────────────────────

    @GetMapping("/me")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(
        summary = "Current user profile",
        description = "Returns the authenticated user's profile. Requires a valid access token."
    )
    public ResponseEntity<ApiResponse<UserProfileResponse>> me(Authentication authentication) {
        String email = (String) authentication.getPrincipal();
        UserProfileResponse profile = authService.getProfile(email);
        return ResponseEntity.ok(ApiResponse.ok(profile));
    }
}
