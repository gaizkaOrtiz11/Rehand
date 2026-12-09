package com.rehand.service;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import com.rehand.domain.Role;
import com.rehand.domain.User;
import com.rehand.domain.UserStatus;
import com.rehand.exception.BusinessRuleException;
import com.rehand.repository.UserRepository;
import com.rehand.repository.WalletRepository;

/** Security audit #9: password change, ban and role change end the account's live sessions. */
class UserServiceSessionTest {

    private final PasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private UserRepository users;
    private SessionInvalidator sessions;
    private UserService service;
    private User user;

    @BeforeEach
    void setUp() {
        users = mock(UserRepository.class);
        sessions = mock(SessionInvalidator.class);
        service = new UserService(users, mock(WalletRepository.class), encoder, mock(FileStorageService.class), sessions);
        user = new User();
        ReflectionTestUtils.setField(user, "id", 3L);
        user.setUsername("mikel_b");
        user.setPasswordHash(encoder.encode("Member1234!"));
        user.setRole(Role.MEMBER);
        user.setStatus(UserStatus.ACTIVE);
        when(users.findById(3L)).thenReturn(Optional.of(user));
    }

    @Test
    void passwordChangeExpiresTheOtherSessionsOnly() {
        service.changePassword(3L, "Member1234!", "NewPass5678", "current-session");

        verify(sessions).expireAllExcept(3L, "current-session");
    }

    @Test
    void aRefusedPasswordChangeKeepsTheSessions() {
        assertThatThrownBy(() -> service.changePassword(3L, "wrong-pass1", "NewPass5678", "current-session"))
                .isInstanceOf(BusinessRuleException.class);

        verify(sessions, never()).expireAllExcept(3L, "current-session");
    }

    @Test
    void banExpiresEverySession() {
        service.ban(3L);

        verify(sessions).expireAll(3L);
    }

    @Test
    void roleChangeExpiresEverySession() {
        service.changeRole(3L, Role.ADMIN);

        verify(sessions).expireAll(3L);
    }
}
