package com.circularchain.service;

import com.circularchain.dto.AuthDtos;
import com.circularchain.entity.Account;
import com.circularchain.entity.Collector;
import com.circularchain.entity.Role;
import com.circularchain.exception.ApiException;
import com.circularchain.repository.AccountRepository;
import com.circularchain.repository.CollectorRepository;
import com.circularchain.support.PostgresIntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Proves that a rejected login still writes the failed-attempt counter.
 *
 * <p>The login method throws an exception, and an exception normally rolls the
 * surrounding transaction back. These tests read the counter from a separate
 * query after the failure, so a rollback would be visible immediately.</p>
 */
class AuthLockoutTest extends PostgresIntegrationTest {

    private static final String PHONE = "9876543400";
    private static final String PIN = "123456";

    @Autowired
    private AuthService authService;
    @Autowired
    private AccountRepository accountRepository;
    @Autowired
    private CollectorRepository collectorRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private Long accountId;

    @BeforeEach
    void setUp() {
        cleanDatabase();
        Collector collector = new Collector();
        collector.setName("Lockout Tester");
        collector.setPhone(PHONE);
        collector.setCity("Coimbatore");
        collector = collectorRepository.save(collector);

        Account account = new Account();
        account.setPhone(PHONE);
        account.setPinHash(passwordEncoder.encode(PIN));
        account.setRole(Role.COLLECTOR);
        account.setCollector(collector);
        account = accountRepository.save(account);
        accountId = account.getId();
    }

    @AfterEach
    void tearDown() {
        cleanDatabase();
    }

    private void loginWith(String pin) {
        authService.login(new AuthDtos.LoginRequest(PHONE, pin), "test-agent");
    }

    @Test
    void failedAttemptsPersistEvenThoughLoginThrows() {
        for (int i = 0; i < 3; i++) {
            assertThatThrownBy(() -> loginWith("999999"))
                    .isInstanceOf(ApiException.class);
        }

        // A separate read after the exception: the row must already be committed.
        Account account = accountRepository.findById(accountId).orElseThrow();
        assertThat(account.getFailedAttempts()).isEqualTo(3);
    }

    @Test
    void accountLocksAtTheConfiguredLimitAndCorrectPinIsRefused() {
        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> loginWith("999999")).isInstanceOf(ApiException.class);
        }

        Account locked = accountRepository.findById(accountId).orElseThrow();
        assertThat(locked.getLockedUntil()).isNotNull();

        assertThatThrownBy(() -> loginWith(PIN))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("Too many incorrect attempts");
        assertThat(accountRepository.findById(accountId).orElseThrow().getLockedUntil()).isNotNull();
    }

    @Test
    void successfulLoginClearsTheCounterAndSetsLastLogin() {
        assertThatThrownBy(() -> loginWith("999999")).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> loginWith("888888")).isInstanceOf(ApiException.class);

        authService.login(new AuthDtos.LoginRequest(PHONE, PIN), "test-agent");

        Account account = accountRepository.findById(accountId).orElseThrow();
        assertThat(account.getFailedAttempts()).isZero();
        assertThat(account.getLockedUntil()).isNull();
        assertThat(account.getLastLoginAt()).isNotNull();
    }

    @Test
    void concurrentWrongPinsCannotBypassTheLockout() throws Exception {
        int threads = 10;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threads);
        AtomicInteger unauthorized = new AtomicInteger();
        AtomicInteger throttled = new AtomicInteger();
        AtomicInteger unexpected = new AtomicInteger();

        for (int i = 0; i < threads; i++) {
            final int attempt = i;
            pool.submit(() -> {
                try {
                    start.await();
                    loginWith(attempt % 2 == 0 ? "999999" : "888888");
                } catch (ApiException ex) {
                    if (ex.getStatus().value() == 401) {
                        unauthorized.incrementAndGet();
                    } else if (ex.getStatus().value() == 429) {
                        throttled.incrementAndGet();
                    } else {
                        unexpected.incrementAndGet();
                    }
                } catch (Exception ex) {
                    unexpected.incrementAndGet();
                } finally {
                    done.countDown();
                }
            });
        }

        start.countDown();
        assertThat(done.await(30, TimeUnit.SECONDS)).isTrue();
        pool.shutdown();

        assertThat(unexpected.get()).isZero();
        assertThat(throttled.get()).isGreaterThan(0);
        assertThat(accountRepository.findById(accountId).orElseThrow().getLockedUntil()).isNotNull();

        // The correct PIN is refused while the lock is active.
        assertThatThrownBy(() -> loginWith(PIN)).isInstanceOf(ApiException.class)
                .hasMessageContaining("Too many incorrect attempts");
    }
}
