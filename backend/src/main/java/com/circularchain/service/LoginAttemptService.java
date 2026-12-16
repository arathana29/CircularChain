package com.circularchain.service;

import com.circularchain.config.CircularChainProperties;
import com.circularchain.entity.Account;
import com.circularchain.exception.ApiException;
import com.circularchain.repository.AccountRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * Persists the failed-attempt counter and the lockout in its own transaction.
 *
 * <p>The login flow must fail with an exception, and an exception rolls back
 * the surrounding transaction. If the counter update happened in that same
 * transaction it would be lost, and the lockout would never trigger. Each
 * method here runs with {@link Propagation#REQUIRES_NEW}: it commits before the
 * caller throws.</p>
 *
 * <p>Every write takes a row lock on the account. Ten simultaneous wrong PINs
 * therefore count once each, in order, and the lockout cannot be bypassed by
 * sending requests in parallel.</p>
 */
@Service
public class LoginAttemptService {

    private static final Logger log = LoggerFactory.getLogger(LoginAttemptService.class);

    public enum Outcome {
        /** The failure was counted and the account is not locked yet. */
        COUNTED,
        /** The account was already locked before this attempt. */
        ALREADY_LOCKED,
        /** This attempt reached the threshold and started the lockout. */
        LOCKED_NOW
    }

    public record AttemptResult(Outcome outcome, int attempts, Instant lockedUntil) {
    }

    private final AccountRepository accountRepository;
    private final CircularChainProperties properties;

    public LoginAttemptService(AccountRepository accountRepository,
                              CircularChainProperties properties) {
        this.accountRepository = accountRepository;
        this.properties = properties;
    }

    /** Counts one wrong PIN and starts the lockout when the limit is reached. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public AttemptResult registerFailure(Long accountId) {
        Account account = accountRepository.findByIdForUpdate(accountId)
                .orElseThrow(() -> ApiException.unauthorized("Phone number or PIN is incorrect."));

        // Re-read under the lock: a parallel request may have locked it already.
        if (account.isLocked()) {
            return new AttemptResult(Outcome.ALREADY_LOCKED, account.getFailedAttempts(),
                    account.getLockedUntil());
        }

        int attempts = account.getFailedAttempts() + 1;
        if (attempts >= Math.max(1, properties.getAuth().getMaxFailedAttempts())) {
            Instant lockedUntil = Instant.now()
                    .plus(properties.getAuth().getLockoutMinutes(), ChronoUnit.MINUTES);
            account.setFailedAttempts(0);
            account.setLockedUntil(lockedUntil);
            accountRepository.save(account);
            log.warn("Account {} locked after {} failed attempts", accountId, attempts);
            return new AttemptResult(Outcome.LOCKED_NOW, attempts, lockedUntil);
        }

        account.setFailedAttempts(attempts);
        accountRepository.save(account);
        return new AttemptResult(Outcome.COUNTED, attempts, null);
    }

    /**
     * Clears the failure counter after a correct PIN.
     *
     * @param legacyFourDigitPin a legacy 4-digit PIN is accepted once and then
     *                           requires the owner to set a 6-digit PIN
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void registerSuccess(Long accountId, boolean legacyFourDigitPin) {
        accountRepository.findByIdForUpdate(accountId).ifPresent(account -> {
            account.setFailedAttempts(0);
            account.setLockedUntil(null);
            account.setLastLoginAt(Instant.now());
            if (legacyFourDigitPin) {
                account.setMustChangePin(true);
            }
            accountRepository.save(account);
        });
    }
}
