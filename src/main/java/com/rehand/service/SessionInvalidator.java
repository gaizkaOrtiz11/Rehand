package com.rehand.service;

import java.util.Objects;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.session.SessionInformation;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.stereotype.Service;

/**
 * Ends the logged-in sessions of one account (security audit #9): after a password change (all other
 * sessions), a ban or an account deletion (all sessions).
 *
 * Sessions are tracked by the SessionRegistry of SecurityConfig ({@code maximumSessions(-1)}: unlimited, only
 * tracked). {@link SessionInformation#expireNow()} marks a session; Spring Security's ConcurrentSessionFilter
 * logs it out on its next request (clearing the remember-me cookie too) and redirects to
 * {@code /login?expired}. Principals are compared by user id, so a changed e-mail or username does not matter.
 */
@Service
public class SessionInvalidator {

    private static final Logger log = LoggerFactory.getLogger(SessionInvalidator.class);

    private final SessionRegistry sessionRegistry;

    public SessionInvalidator(SessionRegistry sessionRegistry) {
        this.sessionRegistry = sessionRegistry;
    }

    /** Expires every session of the user. */
    public int expireAll(Long userId) {
        return expireAllExcept(userId, null);
    }

    /**
     * Expires every session of the user except {@code keepSessionId} (the session that made the change; may be null).
     *
     * @return number of sessions expired
     */
    public int expireAllExcept(Long userId, String keepSessionId) {
        if (userId == null) {
            return 0;
        }
        int expired = 0;
        for (Object principal : sessionRegistry.getAllPrincipals()) {
            if (!(principal instanceof AppUserDetails details) || !userId.equals(details.getId())) {
                continue;
            }
            for (SessionInformation session : sessionRegistry.getAllSessions(principal, false)) {
                if (!Objects.equals(session.getSessionId(), keepSessionId)) {
                    session.expireNow();
                    expired++;
                }
            }
        }
        if (expired > 0) {
            log.info("Expired {} session(s) of user {}.", expired, userId);
        }
        return expired;
    }

    /** A no-op instance for code paths (and unit tests) that run without a session registry. */
    public static SessionInvalidator none() {
        return new SessionInvalidator(null) {
            @Override
            public int expireAllExcept(Long userId, String keepSessionId) {
                return 0;
            }
        };
    }
}
