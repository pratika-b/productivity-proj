package com.athena.eoffice.common.security;

import com.athena.eoffice.user.User;
import io.jsonwebtoken.*;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;

/**
 * Stateless JWT token provider.
 *
 * Access token  — short-lived (default 30 min), used for API authentication.
 * Refresh token — long-lived (default 7 days), used to obtain a new access token.
 *
 * Both tokens are signed with the same HMAC-SHA256 key.
 * A "type" claim distinguishes them to prevent refresh tokens being used as access tokens.
 */
@Slf4j
@Component
public class JwtTokenProvider {

    private static final String CLAIM_ROLE       = "role";
    private static final String CLAIM_FULL_NAME  = "fullName";
    private static final String CLAIM_TYPE       = "type";
    private static final String TYPE_ACCESS      = "access";
    private static final String TYPE_REFRESH     = "refresh";

    private final SecretKey signingKey;
    private final long      accessTokenMillis;
    private final long      refreshTokenMillis;

    public JwtTokenProvider(
            @Value("${app.jwt.secret}") String secret,
            @Value("${app.jwt.access-token-expiry-minutes:30}") long accessMinutes,
            @Value("${app.jwt.refresh-token-expiry-days:7}")   long refreshDays) {

        // Ensure key is Base64-encoded or use UTF-8 bytes padded to 256 bits
        byte[] keyBytes = Decoders.BASE64.decode(
                java.util.Base64.getEncoder().encodeToString(secret.getBytes()));
        this.signingKey        = Keys.hmacShaKeyFor(keyBytes);
        this.accessTokenMillis = accessMinutes * 60 * 1000L;
        this.refreshTokenMillis = refreshDays * 24 * 60 * 60 * 1000L;
    }

    // ── Token generation ──────────────────────────────────────────────

    /** Generate a short-lived access token for the given user. */
    public String generateAccessToken(User user) {
        return buildToken(user, TYPE_ACCESS, accessTokenMillis);
    }

    /** Generate a long-lived refresh token for the given user. */
    public String generateRefreshToken(User user) {
        return buildToken(user, TYPE_REFRESH, refreshTokenMillis);
    }

    private String buildToken(User user, String type, long ttlMillis) {
        Date now = new Date();
        Map<String, Object> claims = new HashMap<>();
        claims.put(CLAIM_ROLE,      user.getRole().name());
        claims.put(CLAIM_FULL_NAME, user.getFullName());
        claims.put(CLAIM_TYPE,      type);

        return Jwts.builder()
                .claims(claims)
                .subject(user.getEmail())           // subject = email (unique identifier)
                .issuedAt(now)
                .expiration(new Date(now.getTime() + ttlMillis))
                .signWith(signingKey)
                .compact();
    }

    // ── Token validation ──────────────────────────────────────────────

    /**
     * Parse and validate a token.
     * @throws JwtException if the token is expired, malformed, or has an invalid signature.
     */
    public Claims validateAndExtractClaims(String token) {
        return Jwts.parser()
                .verifyWith(signingKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    /** Returns true only if the token validates and is of type "access". */
    public boolean isValidAccessToken(String token) {
        try {
            Claims claims = validateAndExtractClaims(token);
            return TYPE_ACCESS.equals(claims.get(CLAIM_TYPE, String.class));
        } catch (JwtException | IllegalArgumentException e) {
            log.debug("JWT access token validation failed: {}", e.getMessage());
            return false;
        }
    }

    /** Returns true only if the token validates and is of type "refresh". */
    public boolean isValidRefreshToken(String token) {
        try {
            Claims claims = validateAndExtractClaims(token);
            return TYPE_REFRESH.equals(claims.get(CLAIM_TYPE, String.class));
        } catch (JwtException | IllegalArgumentException e) {
            log.debug("JWT refresh token validation failed: {}", e.getMessage());
            return false;
        }
    }

    // ── Claim extractors ──────────────────────────────────────────────

    public String extractEmail(String token) {
        return validateAndExtractClaims(token).getSubject();
    }

    public String extractRole(String token) {
        return validateAndExtractClaims(token).get(CLAIM_ROLE, String.class);
    }

    public long getAccessTokenExpiryMillis() {
        return accessTokenMillis;
    }
}
