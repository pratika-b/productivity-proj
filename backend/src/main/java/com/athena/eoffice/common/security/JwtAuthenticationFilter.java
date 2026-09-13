package com.athena.eoffice.common.security;

import com.athena.eoffice.user.UserRepository;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * Per-request JWT filter.
 *
 * Execution order:
 *  1. Extract Bearer token from Authorization header.
 *  2. Validate the token using {@link JwtTokenProvider}.
 *  3. Load the user to verify they are still active.
 *  4. Set the {@link org.springframework.security.core.Authentication} in the
 *     SecurityContext so downstream filters and controllers see an authenticated principal.
 *
 * If any step fails the request continues unauthenticated — Spring Security
 * will then apply the configured access rules (and call {@link CustomAuthEntryPoint}).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtTokenProvider jwtTokenProvider;
    private final UserRepository   userRepository;

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String token = extractToken(request);

        if (StringUtils.hasText(token)) {
            try {
                if (!jwtTokenProvider.isValidAccessToken(token)) {
                    log.debug("Token is not a valid access token for path: {}", request.getRequestURI());
                } else {
                    String email = jwtTokenProvider.extractEmail(token);
                    String role  = jwtTokenProvider.extractRole(token);

                    // Verify the user still exists and is active
                    boolean userActive = userRepository.findByEmail(email)
                            .map(u -> u.isActive())
                            .orElse(false);

                    if (userActive && SecurityContextHolder.getContext().getAuthentication() == null) {
                        var authorities = List.of(new SimpleGrantedAuthority("ROLE_" + role));
                        var authentication = new UsernamePasswordAuthenticationToken(
                                email, null, authorities);
                        authentication.setDetails(
                                new WebAuthenticationDetailsSource().buildDetails(request));
                        SecurityContextHolder.getContext().setAuthentication(authentication);
                        log.debug("Authenticated user '{}' with role '{}' on path '{}'",
                                email, role, request.getRequestURI());
                    }
                }
            } catch (JwtException ex) {
                log.debug("JWT processing failed for path {}: {}", request.getRequestURI(), ex.getMessage());
                // Don't set authentication — Spring Security will handle the 401
            }
        }

        filterChain.doFilter(request, response);
    }

    // ── Helper ────────────────────────────────────────────────────────

    /**
     * Extracts the raw JWT from the {@code Authorization: Bearer <token>} header.
     * Returns null if the header is absent or malformed.
     */
    private String extractToken(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        if (StringUtils.hasText(header) && header.startsWith(BEARER_PREFIX)) {
            return header.substring(BEARER_PREFIX.length());
        }
        return null;
    }
}
