package com.circularchain.security;

import com.circularchain.config.CircularChainProperties;
import com.circularchain.entity.Account;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.List;
import java.util.UUID;

/**
 * Issues and validates JWTs.
 *
 * <p>The signing secret comes from configuration only. Startup fails when the
 * secret is missing, blank, shorter than 32 bytes, a known development value or
 * when the configured lifetime is longer than the allowed maximum. Known
 * development values are accepted only under the {@code demo} or {@code test}
 * profile, so a local demo stays usable without weakening production.</p>
 */
@Service
public class JwtService {

    private static final Logger log = LoggerFactory.getLogger(JwtService.class);

    /** Publicly documented development secrets that must never sign production tokens. */
    private static final List<String> KNOWN_DEV_SECRETS = List.of(
            "circularchain-dev-secret-key-change-me-in-production-2026",
            "demo-only-insecure-secret-key-for-local-development-2026",
            "replace-this-with-a-long-random-secret-at-least-32-chars");

    private static final List<String> WEAK_MARKERS = List.of(
            "change-me", "changeme", "demo-only", "dev-secret", "example-secret",
            "replace-this", "default-secret", "your-secret");

    private final SecretKey key;
    private final long ttlMinutes;

    public JwtService(CircularChainProperties properties, Environment environment) {
        String secret = properties.getJwt().getSecret();
        boolean localProfile = environment.acceptsProfiles(Profiles.of("demo", "test"));

        validateSecret(secret, localProfile);

        long configuredTtl = properties.getJwt().getTtlMinutes();
        long maxTtl = properties.getJwt().getMaxTtlMinutes() <= 0 ? 60 : properties.getJwt().getMaxTtlMinutes();
        if (configuredTtl <= 0 || configuredTtl > maxTtl) {
            throw new IllegalStateException(
                    "circularchain.jwt.ttl-minutes must be between 1 and " + maxTtl
                            + ". Access tokens may not live longer than " + maxTtl + " minutes.");
        }

        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        this.key = Keys.hmacShaKeyFor(bytes);
        this.ttlMinutes = configuredTtl;
        log.info("JWT signing key accepted ({} bytes, {}-minute access tokens).", bytes.length, ttlMinutes);
    }

    private void validateSecret(String secret, boolean localProfile) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException(
                    "JWT_SECRET is not set. Set the JWT_SECRET environment variable to a random value "
                            + "of at least 32 bytes. Generate one with: openssl rand -base64 48");
        }
        String trimmed = secret.trim();
        if (trimmed.length() < 32) {
            throw new IllegalStateException(
                    "JWT_SECRET is too short (" + trimmed.length()
                            + " characters). Use at least 32 characters.");
        }
        String lower = trimmed.toLowerCase();
        if (KNOWN_DEV_SECRETS.contains(trimmed) || WEAK_MARKERS.stream().anyMatch(lower::contains)) {
            if (!localProfile) {
                throw new IllegalStateException(
                        "JWT_SECRET is a known development value. Generate a unique secret with: "
                                + "openssl rand -base64 48");
            }
            log.warn("A known development JWT_SECRET is in use. This is only allowed in demo/test profiles.");
        }
    }

    public String generate(Account account) {
        Instant now = Instant.now();
        return Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(account.getPhone())
                .claim("role", account.getRole().name())
                .claim("accountId", account.getId())
                .claim("tv", account.getTokenVersion())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(ttlMinutes, ChronoUnit.MINUTES)))
                .signWith(key)
                .compact();
    }

    public long ttlSeconds() {
        return ttlMinutes * 60;
    }

    public byte[] signingKeyBytes() {
        return key.getEncoded();
    }

    /** @return the parsed claims when the token is valid, otherwise null. */
    public TokenClaims extract(String token) {
        try {
            Claims claims = Jwts.parser().verifyWith(key).build()
                    .parseSignedClaims(token).getPayload();
            Number accountId = claims.get("accountId", Number.class);
            Number version = claims.get("tv", Number.class);
            return new TokenClaims(
                    claims.getSubject(),
                    accountId == null ? null : accountId.longValue(),
                    version == null ? 0 : version.intValue(),
                    claims.getId());
        } catch (JwtException | IllegalArgumentException ex) {
            return null;
        }
    }

    /** @return the subject (phone) when the token is valid, otherwise null. */
    public String extractSubject(String token) {
        TokenClaims claims = extract(token);
        return claims == null ? null : claims.phone();
    }

    public record TokenClaims(String phone, Long accountId, int tokenVersion, String jwtId) {
    }
}
