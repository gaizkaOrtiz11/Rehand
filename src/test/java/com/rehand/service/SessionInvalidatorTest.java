package com.rehand.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.session.SessionInformation;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.session.SessionRegistryImpl;
import org.springframework.test.util.ReflectionTestUtils;

import com.rehand.domain.Role;
import com.rehand.domain.User;

/** SessionInvalidator against Spring Security's real in-memory SessionRegistryImpl. */
class SessionInvalidatorTest {

    private SessionRegistry registry;
    private SessionInvalidator invalidator;

    @BeforeEach
    void setUp() {
        registry = new SessionRegistryImpl();
        invalidator = new SessionInvalidator(registry);
    }

    private static AppUserDetails principal(long id, String email) {
        User u = new User();
        ReflectionTestUtils.setField(u, "id", id);
        u.setEmail(email);
        u.setUsername("user" + id);
        u.setPasswordHash("$2b$10$hash");
        u.setRole(Role.MEMBER);
        return new AppUserDetails(u);
    }

    private boolean expired(String sessionId) {
        SessionInformation info = registry.getSessionInformation(sessionId);
        return info != null && info.isExpired();
    }

    @Test
    void expiresEverySessionOfTheUserExceptTheKeptOne() {
        registry.registerNewSession("phone", principal(3, "mikel@rehand.test"));
        registry.registerNewSession("laptop", principal(3, "mikel@rehand.test"));
        registry.registerNewSession("other", principal(2, "ausra@rehand.test"));

        int count = invalidator.expireAllExcept(3L, "laptop");

        assertThat(count).isEqualTo(1);
        assertThat(expired("phone")).isTrue();
        assertThat(expired("laptop")).isFalse();
        assertThat(expired("other")).isFalse();
    }

    @Test
    void findsSessionsByUserIdEvenAfterAnEmailChange() {
        registry.registerNewSession("old", principal(3, "mikel@rehand.test"));
        registry.registerNewSession("new", principal(3, "mikel.b@rehand.test"));

        assertThat(invalidator.expireAll(3L)).isEqualTo(2);
        assertThat(expired("old")).isTrue();
        assertThat(expired("new")).isTrue();
    }

    @Test
    void principalsWithTheSameIdAreEqual() {
        assertThat(principal(3, "a@rehand.test")).isEqualTo(principal(3, "b@rehand.test"));
        assertThat(principal(3, "a@rehand.test").hashCode()).isEqualTo(principal(3, "b@rehand.test").hashCode());
        assertThat(principal(3, "a@rehand.test")).isNotEqualTo(principal(4, "a@rehand.test"));
    }

    @Test
    void theNoOpInstanceDoesNothing() {
        assertThat(SessionInvalidator.none().expireAll(3L)).isZero();
    }
}
