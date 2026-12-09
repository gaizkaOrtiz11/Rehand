package com.rehand.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.authentication.event.AuthenticationFailureBadCredentialsEvent;
import org.springframework.security.authentication.event.AuthenticationSuccessEvent;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.WebAuthenticationDetails;
import org.springframework.stereotype.Service;

/**
 * In-memory brake against password guessing and mass registration (security audit #5).
 *
 * <ul>
 *   <li>Login: 5 wrong passwords for one e-mail address, or 20 from one client IP, within 15 minutes lock
 *       further attempts for that e-mail (or from that IP) for 15 minutes. The counters are fed by Spring
 *       Security's authentication events; {@link LoginThrottleFilter} rejects locked attempts before the
 *       password is even checked, and the login page shows {@code /login?locked}.</li>
 *   <li>A successful login clears the e-mail's counter (not the IP's, so one valid account cannot be used
 *       to reset the counter of an IP that is guessing other accounts).</li>
 *   <li>Registration: at most 10 POST /register per IP per hour (sliding window).</li>
 * </ul>
 *
 * The IP is {@code request.getRemoteAddr()}: behind Nginx the prod profile sets
 * {@code server.forward-headers-strategy=framework}, so it is the real client address from X-Forwarded-For
 * as rewritten by the trusted proxy. The maps are bounded ({@value #MAX_KEYS} keys) and purged every
 * 10 minutes. State is per application instance and lost on restart, which is fine for one server.
 */
@Service
public class LoginAttemptService {

    private static final Logger log = LoggerFactory.getLogger(LoginAttemptService.class);

    public static final int MAX_FAILURES_PER_EMAIL = 5;
    public static final int MAX_FAILURES_PER_IP = 20;
    public static final Duration FAILURE_WINDOW = Duration.ofMinutes(15);
    public static final Duration LOCK_DURATION = Duration.ofMinutes(15);
    public static final int MAX_REGISTRATIONS_PER_IP = 10;
    public static final Duration REGISTRATION_WINDOW = Duration.ofHours(1);
    static final int MAX_KEYS = 10_000;
    private static final int MAX_EMAIL_KEY_LENGTH = 255;

    private final Map<String, Window> logins = new ConcurrentHashMap<>();
    private final Map<String, Window> registrations = new ConcurrentHashMap<>();
    private final Clock clock;

    @Autowired
    public LoginAttemptService() {
        this(Clock.systemUTC());
    }

    LoginAttemptService(Clock clock) {
        this.clock = clock;
    }

    // ------------------------------------------------------------------ login

    /** True when a login for this e-mail, or from this IP, must be refused without checking the password. */
    public boolean isBlocked(String email, String ip) {
        Instant now = clock.instant();
        return isLocked(lookup(emailKey(email)), now) || isLocked(lookup(ipKey(ip)), now);
    }

    /** ConcurrentHashMap does not accept null keys: a missing e-mail or IP is simply not tracked. */
    private Window lookup(String key) {
        return key == null ? null : logins.get(key);
    }

    /** Counts a wrong password (or unknown e-mail) for the e-mail and for the IP. */
    public void loginFailed(String email, String ip) {
        Instant now = clock.instant();
        String emailKey = emailKey(email);
        if (emailKey != null && record(logins, emailKey, now, FAILURE_WINDOW, MAX_FAILURES_PER_EMAIL)) {
            log.warn("Login locked for {} minutes after {} failed attempts for one account (last from {}).",
                    LOCK_DURATION.toMinutes(), MAX_FAILURES_PER_EMAIL, ip);
        }
        String ipKey = ipKey(ip);
        if (ipKey != null && record(logins, ipKey, now, FAILURE_WINDOW, MAX_FAILURES_PER_IP)) {
            log.warn("Login locked for {} minutes for client {} after {} failed attempts.",
                    LOCK_DURATION.toMinutes(), ip, MAX_FAILURES_PER_IP);
        }
    }

    /** A successful login forgets the failures of that e-mail address. */
    public void loginSucceeded(String email) {
        String key = emailKey(email);
        if (key != null) {
            logins.remove(key);
        }
    }

    @EventListener
    public void onBadCredentials(AuthenticationFailureBadCredentialsEvent event) {
        Authentication attempt = event.getAuthentication();
        loginFailed(attempt.getName(), remoteAddress(attempt));
    }

    @EventListener
    public void onSuccess(AuthenticationSuccessEvent event) {
        loginSucceeded(event.getAuthentication().getName());
    }

    // ----------------------------------------------------------- registration

    /**
     * Counts one registration attempt from this IP.
     *
     * @return false when the IP already used up its {@value #MAX_REGISTRATIONS_PER_IP} attempts of the last hour
     */
    public boolean tryRegistration(String ip) {
        String key = ipKey(ip);
        if (key == null) {
            return true;
        }
        Instant now = clock.instant();
        Window window = registrations.get(key);
        if (window != null && window.count(now, REGISTRATION_WINDOW) >= MAX_REGISTRATIONS_PER_IP) {
            return false;
        }
        record(registrations, key, now, REGISTRATION_WINDOW, Integer.MAX_VALUE);
        return true;
    }

    // ---------------------------------------------------------------- upkeep

    /** Drops every counter that has neither a running lock nor a failure inside its window. */
    @Scheduled(fixedDelay = 600_000L, initialDelay = 600_000L)
    public void purgeExpired() {
        Instant now = clock.instant();
        logins.entrySet().removeIf(e -> e.getValue().isIdle(now, FAILURE_WINDOW));
        registrations.entrySet().removeIf(e -> e.getValue().isIdle(now, REGISTRATION_WINDOW));
    }

    int trackedKeys() {
        return logins.size() + registrations.size();
    }

    /**
     * Adds one event to the window of {@code key}.
     *
     * @return true when this event started a lock
     */
    private boolean record(Map<String, Window> map, String key, Instant now, Duration window, int limit) {
        if (map.size() >= MAX_KEYS && !map.containsKey(key)) {
            makeRoom(map, now, window);
        }
        Window w = map.computeIfAbsent(key, k -> new Window());
        return w.add(now, window, limit);
    }

    /** Purges idle entries; if the map is still full (a flood of distinct keys), drops unlocked ones. */
    private static void makeRoom(Map<String, Window> map, Instant now, Duration window) {
        map.entrySet().removeIf(e -> e.getValue().isIdle(now, window));
        Iterator<Map.Entry<String, Window>> it = map.entrySet().iterator();
        while (map.size() >= MAX_KEYS && it.hasNext()) {
            if (!it.next().getValue().isLocked(now)) {
                it.remove();
            }
        }
    }

    private static boolean isLocked(Window window, Instant now) {
        return window != null && window.isLocked(now);
    }

    static String emailKey(String email) {
        if (email == null || email.isBlank()) {
            return null;
        }
        String normalized = email.trim().toLowerCase(Locale.ROOT);
        if (normalized.length() > MAX_EMAIL_KEY_LENGTH) {
            normalized = normalized.substring(0, MAX_EMAIL_KEY_LENGTH);
        }
        return "email:" + normalized;
    }

    static String ipKey(String ip) {
        return ip == null || ip.isBlank() ? null : "ip:" + ip.trim();
    }

    private static String remoteAddress(Authentication attempt) {
        return attempt.getDetails() instanceof WebAuthenticationDetails details ? details.getRemoteAddress() : null;
    }

    /** Timestamps of recent events of one key plus the end of its lock. Guarded by its own monitor. */
    private static final class Window {

        private final Deque<Instant> events = new ArrayDeque<>();
        private Instant lockedUntil;

        synchronized boolean add(Instant now, Duration window, int limit) {
            prune(now, window);
            if (lockedUntil != null && now.isBefore(lockedUntil)) {
                return false;
            }
            events.addLast(now);
            if (events.size() >= limit) {
                lockedUntil = now.plus(LOCK_DURATION);
                events.clear();
                return true;
            }
            return false;
        }

        synchronized int count(Instant now, Duration window) {
            prune(now, window);
            return events.size();
        }

        synchronized boolean isLocked(Instant now) {
            return lockedUntil != null && now.isBefore(lockedUntil);
        }

        synchronized boolean isIdle(Instant now, Duration window) {
            prune(now, window);
            return events.isEmpty() && !isLocked(now);
        }

        private void prune(Instant now, Duration window) {
            Instant oldest = now.minus(window);
            while (!events.isEmpty() && !events.peekFirst().isAfter(oldest)) {
                events.removeFirst();
            }
        }
    }
}
