package com.rehand.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Plain unit test with a hand-moved clock: no Spring context, no sleeping. */
class LoginAttemptServiceTest {

    private static final String IP = "203.0.113.7";

    private MutableClock clock;
    private LoginAttemptService service;

    @BeforeEach
    void setUp() {
        clock = new MutableClock(Instant.parse("2026-12-06T10:00:00Z"));
        service = new LoginAttemptService(clock);
    }

    private void fail(String email, String ip, int times) {
        for (int i = 0; i < times; i++) {
            service.loginFailed(email, ip);
        }
    }

    @Test
    void fiveFailuresForOneEmailLockThatEmailOnly() {
        fail("ausra@rehand.test", IP, 4);
        assertThat(service.isBlocked("ausra@rehand.test", IP)).isFalse();

        service.loginFailed("ausra@rehand.test", IP);

        assertThat(service.isBlocked("ausra@rehand.test", "198.51.100.1")).isTrue();
        assertThat(service.isBlocked("mikel@rehand.test", IP)).isFalse();
    }

    @Test
    void emailKeyIgnoresCaseAndSpaces() {
        fail(" Ausra@Rehand.TEST ", IP, 5);

        assertThat(service.isBlocked("ausra@rehand.test", "198.51.100.1")).isTrue();
    }

    @Test
    void lockLastsFifteenMinutes() {
        fail("ausra@rehand.test", IP, 5);

        clock.advance(Duration.ofMinutes(14));
        assertThat(service.isBlocked("ausra@rehand.test", IP)).isTrue();

        clock.advance(Duration.ofMinutes(1));
        assertThat(service.isBlocked("ausra@rehand.test", IP)).isFalse();
    }

    @Test
    void failuresOutsideTheSlidingWindowDoNotCount() {
        fail("ausra@rehand.test", IP, 4);
        clock.advance(Duration.ofMinutes(16));

        service.loginFailed("ausra@rehand.test", IP);

        assertThat(service.isBlocked("ausra@rehand.test", IP)).isFalse();
    }

    @Test
    void twentyFailuresFromOneIpLockEveryEmailFromThatIp() {
        for (int i = 0; i < 20; i++) {
            service.loginFailed("user" + i + "@rehand.test", IP);
        }

        assertThat(service.isBlocked("someone-else@rehand.test", IP)).isTrue();
        assertThat(service.isBlocked("someone-else@rehand.test", "198.51.100.1")).isFalse();
    }

    @Test
    void successClearsTheEmailCounterButNotTheIpCounter() {
        fail("ausra@rehand.test", IP, 4);
        service.loginSucceeded("AUSRA@rehand.test");
        fail("ausra@rehand.test", IP, 4);
        assertThat(service.isBlocked("ausra@rehand.test", IP)).isFalse();

        for (int i = 0; i < 12; i++) {
            service.loginFailed("other" + i + "@rehand.test", IP);
        }
        service.loginSucceeded("ausra@rehand.test");
        assertThat(service.isBlocked("new@rehand.test", IP)).isTrue();
    }

    @Test
    void registrationIsLimitedToTenPerIpAndHour() {
        for (int i = 0; i < 10; i++) {
            assertThat(service.tryRegistration(IP)).isTrue();
        }
        assertThat(service.tryRegistration(IP)).isFalse();
        assertThat(service.tryRegistration("198.51.100.1")).isTrue();

        clock.advance(Duration.ofMinutes(61));
        assertThat(service.tryRegistration(IP)).isTrue();
    }

    @Test
    void missingEmailOrIpIsNeverBlockedAndNotTracked() {
        service.loginFailed(null, null);
        service.loginFailed("  ", "");

        assertThat(service.isBlocked(null, null)).isFalse();
        assertThat(service.trackedKeys()).isZero();
    }

    @Test
    void purgeDropsIdleCountersButKeepsRunningLocks() {
        fail("idle@rehand.test", "198.51.100.1", 1);
        fail("locked@rehand.test", IP, 5);
        clock.advance(Duration.ofMinutes(16));

        service.purgeExpired();

        // the idle e-mail, the idle IPs and the expired lock are gone
        assertThat(service.trackedKeys()).isZero();
    }

    @Test
    void purgeKeepsALockThatIsStillRunning() {
        fail("locked@rehand.test", IP, 5);
        clock.advance(Duration.ofMinutes(5));

        service.purgeExpired();

        assertThat(service.isBlocked("locked@rehand.test", IP)).isTrue();
    }

    /** A clock the test moves by hand. */
    private static final class MutableClock extends Clock {
        private Instant now;

        MutableClock(Instant start) {
            this.now = start;
        }

        void advance(Duration d) {
            now = now.plus(d);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
