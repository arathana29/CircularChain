package com.circularchain.service;

import com.circularchain.config.CircularChainProperties;
import com.circularchain.entity.Account;
import com.circularchain.entity.RefreshToken;
import com.circularchain.exception.ApiException;
import com.circularchain.repository.RefreshTokenRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;

/**
 * Opaque refresh tokens.
 *
 * <p>The client receives a random 32-byte value. The database stores only its
 * SHA-256 hash, so a database leak does not expose usable tokens. Every refresh
 * rotates the token: the old row is revoked and linked to the new hash, which
 * detects replay of a stolen token.</p>
 */
@Service
public class TokenService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final RefreshTokenRepository repository;
    private final CircularChainProperties properties;
    private final TransactionTemplate revocationTransaction;

    public TokenService(RefreshTokenRepository repository, CircularChainProperties properties,
                        PlatformTransactionManager transactionManager) {
        this.repository = repository;
        this.properties = properties;
        // The theft response must survive the rollback of the rejected refresh,
        // so it commits in its own transaction before the exception is thrown.
        this.revocationTransaction = new TransactionTemplate(transactionManager);
        this.revocationTransaction.setPropagationBehavior(
                TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Transactional
    public String issue(Account account, String userAgent) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);

        RefreshToken token = new RefreshToken();
        token.setAccount(account);
        token.setTokenHash(hash(raw));
        token.setExpiresAt(Instant.now().plus(properties.getJwt().getRefreshDays(), ChronoUnit.DAYS));
        token.setUserAgent(userAgent == null ? null
                : userAgent.substring(0, Math.min(userAgent.length(), 200)));
        repository.save(token);
        return raw;
    }

    @Transactional
    public Account rotate(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            throw ApiException.unauthorized("Your session has expired. Please log in again.");
        }
        RefreshToken token = repository.findByTokenHash(hash(rawToken))
                .orElseThrow(() -> ApiException.unauthorized(
                        "Your session has expired. Please log in again."));
        if (!token.isUsable()) {
            if (token.getRevokedAt() != null && token.getReplacedBy() != null) {
                // This token was already rotated. Presenting it again means the
                // value is in a second pair of hands: end every session.
                Long accountId = token.getAccount().getId();
                revocationTransaction.executeWithoutResult(status ->
                        repository.revokeAllForAccount(accountId, Instant.now()));
            }
            throw ApiException.unauthorized("Your session has expired. Please log in again.");
        }
        Account account = token.getAccount();
        if (!account.isActive()) {
            throw ApiException.forbidden("This account has been deactivated. Please contact support.");
        }

        token.setRevokedAt(Instant.now());
        repository.save(token);

        String next = issue(account, token.getUserAgent());
        token.setReplacedBy(hash(next));
        repository.save(token);
        return account;
    }

    @Transactional
    public void revoke(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return;
        }
        repository.findByTokenHash(hash(rawToken)).ifPresent(token -> {
            if (token.getRevokedAt() == null) {
                token.setRevokedAt(Instant.now());
                repository.save(token);
            }
        });
    }

    @Transactional
    public void revokeAll(Long accountId) {
        repository.revokeAllForAccount(accountId, Instant.now());
    }

    public static String hash(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("Cannot hash token", ex);
        }
    }
}
