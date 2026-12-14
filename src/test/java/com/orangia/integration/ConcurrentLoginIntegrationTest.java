package com.orangia.integration;

import com.orangia.TestDatabase;
import com.orangia.exception.AuthenticationException;
import com.orangia.model.Role;
import com.orangia.security.SessionManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Integration tests for concurrent login.
 *
 * <p>Each attempt uses its own {@link Sprint4Fixture} (and thus its own
 * {@link SessionManager}) to simulate distinct clients while sharing the same
 * local {@code orangia_test_disposable*} database. This verifies that concurrent writes
 * (attempts/journal/last login) do not corrupt state and that auth rules remain consistent.</p>
 */
class ConcurrentLoginIntegrationTest {

    @BeforeEach
    void setUp() {
        TestDatabase.assumeSchemaReady();
        TestDatabase.reset();
    }

    @Test
    @DisplayName("Concurrent valid logins on same account: all succeed and DB remains consistent")
    void should_handle_parallel_successful_logins() throws Exception {
        int threads = 6;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger success = new AtomicInteger();
        AtomicInteger failures = new AtomicInteger();
        List<Future<Void>> futures = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit((Callable<Void>) () -> {
                Sprint4Fixture f = new Sprint4Fixture();
                ready.countDown();
                assertTrue(start.await(10, TimeUnit.SECONDS));
                try {
                    SessionManager.UserSession s = f.authService.login(
                            TestDatabase.RH_IDENTIFIANT,
                            TestDatabase.RH_MOT_DE_PASSE.toCharArray(),
                            Role.RH);
                    if (s != null && s.identifiant().equals(TestDatabase.RH_IDENTIFIANT) && f.sessionManager.isAuthenticated()) {
                        success.incrementAndGet();
                    } else {
                        failures.incrementAndGet();
                    }
                } catch (Exception e) {
                    failures.incrementAndGet();
                } finally {
                    f.sessionManager.invalidate();
                }
                return null;
            }));
        }

        assertTrue(ready.await(10, TimeUnit.SECONDS));
        start.countDown();
        for (Future<Void> f : futures) {
            f.get(30, TimeUnit.SECONDS);
        }
        pool.shutdown();
        assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS));

        assertEquals(threads, success.get(), "All valid logins must succeed");
        assertEquals(0, failures.get());
        assertNotNull(TestDatabase.findUser(TestDatabase.RH_IDENTIFIANT));
    }

    @Test
    @DisplayName("Concurrent wrong-password logins: all rejected, no session opened")
    void should_handle_parallel_failed_logins_without_false_success() throws Exception {
        int threads = 8;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger rejected = new AtomicInteger();
        AtomicInteger unexpectedSuccess = new AtomicInteger();
        List<String> errors = Collections.synchronizedList(new ArrayList<>());

        List<Future<Void>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit((Callable<Void>) () -> {
                Sprint4Fixture f = new Sprint4Fixture();
                ready.countDown();
                assertTrue(start.await(10, TimeUnit.SECONDS));
                try {
                    f.authService.login(
                            TestDatabase.RH_IDENTIFIANT,
                            "WrongPass1!".toCharArray(),
                            Role.RH);
                    unexpectedSuccess.incrementAndGet();
                } catch (AuthenticationException expected) {
                    // generic message expected (wrong password or rate limit depending on timing)
                    String msg = expected.getMessage() == null ? "" : expected.getMessage();
                    if (msg.contains("incorrect") || msg.toLowerCase().contains("tentatives")) {
                        rejected.incrementAndGet();
                    } else {
                        errors.add("Unexpected message: " + msg);
                    }
                } catch (Exception e) {
                    errors.add("Unexpected exception: " + e);
                } finally {
                    if (f.sessionManager.isAuthenticated()) {
                        errors.add("Session opened despite failure");
                        f.sessionManager.invalidate();
                    }
                }
                return null;
            }));
        }

        assertTrue(ready.await(10, TimeUnit.SECONDS));
        start.countDown();
        for (Future<Void> f : futures) {
            f.get(30, TimeUnit.SECONDS);
        }
        pool.shutdown();
        assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS));

        assertEquals(0, unexpectedSuccess.get(), "No invalid login must succeed");
        assertEquals(threads, rejected.get(), "All attempts must be rejected cleanly");
        assertTrue(errors.isEmpty(), "Unexpected errors: " + errors);
        assertEquals(TestDatabase.RH_IDENTIFIANT, TestDatabase.findUser(TestDatabase.RH_IDENTIFIANT).getIdentifiant());
    }

    @Test
    @DisplayName("After concurrent failures, valid credentials still work (DB reset to avoid rate-limit)")
    void should_accept_valid_login_after_concurrent_failures() throws Exception {
        int threads = 6;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger invalidRejected = new AtomicInteger();
        AtomicInteger invalidAccepted = new AtomicInteger();

        List<Future<Void>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit((Callable<Void>) () -> {
                Sprint4Fixture f = new Sprint4Fixture();
                ready.countDown();
                assertTrue(start.await(10, TimeUnit.SECONDS));
                try {
                    f.authService.login(
                            TestDatabase.COMPTABLE_IDENTIFIANT,
                            "BadPass123!".toCharArray(),
                            Role.COMPTABLE);
                    invalidAccepted.incrementAndGet();
                } catch (AuthenticationException expected) {
                    invalidRejected.incrementAndGet();
                } finally {
                    f.sessionManager.invalidate();
                }
                return null;
            }));
        }

        assertTrue(ready.await(10, TimeUnit.SECONDS));
        start.countDown();
        for (Future<Void> f : futures) {
            f.get(30, TimeUnit.SECONDS);
        }
        pool.shutdown();
        assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS));

        assertEquals(0, invalidAccepted.get(), "A wrong password must never pass");
        assertEquals(threads, invalidRejected.get());

        // Reset to clear rate-limit counters so we can assert the valid login is still accepted.
        TestDatabase.reset();

        Sprint4Fixture fresh = new Sprint4Fixture();
        SessionManager.UserSession session = fresh.authService.login(
                TestDatabase.COMPTABLE_IDENTIFIANT,
                TestDatabase.COMPTABLE_MOT_DE_PASSE.toCharArray(),
                Role.COMPTABLE);
        assertAll(
                () -> assertEquals(Role.COMPTABLE, session.role()),
                () -> assertEquals(TestDatabase.COMPTABLE_IDENTIFIANT, session.identifiant()),
                () -> assertTrue(fresh.sessionManager.isAuthenticated())
        );
    }
}
