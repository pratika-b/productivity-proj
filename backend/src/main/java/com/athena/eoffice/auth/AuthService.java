package com.athena.eoffice.auth;

import com.athena.eoffice.auth.dto.*;
import com.athena.eoffice.common.exception.BusinessException;
import com.athena.eoffice.common.security.JwtTokenProvider;
import com.athena.eoffice.user.User;
import com.athena.eoffice.user.UserRepository;
import io.jsonwebtoken.JwtException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Handles authentication business logic.
 *
 * Design decisions:
 *  - Delegates credential verification to Spring Security's {@link AuthenticationManager}
 *    (which uses BCrypt under the hood via the DaoAuthenticationProvider).
 *  - Never checks passwords directly — always goes through AuthenticationManager.
 *  - Throws {@link BusinessException} for 400-level errors so the global
 *    exception handler maps them correctly.
 *  - For invalid credentials, intentionally returns a generic error message to
 *    prevent user enumeration attacks.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private final AuthenticationManager authenticationManager;
    private final JwtTokenProvider      jwtTokenProvider;
    private final UserRepository        userRepository;

    // ── Login ─────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        try {
            authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(
                            request.getEmail(), request.getPassword()));
        } catch (BadCredentialsException | DisabledException e) {
            // Generic message — do not reveal whether email or password was wrong
            throw new BusinessException("Invalid email or password.");
        }

        User user = userRepository.findByEmail(request.getEmail())
                .orElseThrow(() -> new BusinessException("User not found."));

        log.info("User '{}' (role={}) logged in successfully", user.getEmail(), user.getRole());
        return buildAuthResponse(user);
    }

    // ── Token refresh ──────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public AuthResponse refresh(RefreshTokenRequest request) {
        try {
            if (!jwtTokenProvider.isValidRefreshToken(request.getRefreshToken())) {
                throw new BusinessException("Invalid or expired refresh token.");
            }
        } catch (JwtException e) {
            throw new BusinessException("Invalid or expired refresh token.");
        }

        String email = jwtTokenProvider.extractEmail(request.getRefreshToken());
        User user = userRepository.findByEmail(email)
                .filter(User::isActive)
                .orElseThrow(() -> new BusinessException("User not found or inactive."));

        log.info("Refreshed tokens for user '{}'", user.getEmail());
        return buildAuthResponse(user);
    }

    // ── Profile ───────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public UserProfileResponse getProfile(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new BusinessException("User not found."));
        return toProfileResponse(user);
    }

    // ── Helpers ───────────────────────────────────────────────────────

    private AuthResponse buildAuthResponse(User user) {
        String access  = jwtTokenProvider.generateAccessToken(user);
        String refresh = jwtTokenProvider.generateRefreshToken(user);
        long expiresIn = jwtTokenProvider.getAccessTokenExpiryMillis() / 1000;

        return AuthResponse.builder()
                .accessToken(access)
                .refreshToken(refresh)
                .tokenType("Bearer")
                .expiresInSeconds(expiresIn)
                .userId(user.getId())
                .email(user.getEmail())
                .fullName(user.getFullName())
                .role(user.getRole().name())
                .active(user.isActive())
                .build();
    }

    private UserProfileResponse toProfileResponse(User user) {
        return UserProfileResponse.builder()
                .id(user.getId())
                .email(user.getEmail())
                .fullName(user.getFullName())
                .employeeId(user.getEmployeeId())
                .role(user.getRole().name())
                .active(user.isActive())
                .createdAt(user.getCreatedAt())
                .build();
    }
}
