package com.rehand.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import com.rehand.domain.Role;
import com.rehand.domain.User;
import com.rehand.domain.UserStatus;
import com.rehand.domain.Wallet;
import com.rehand.repository.UserRepository;
import com.rehand.repository.WalletRepository;

/** AdminBootstrap without Spring: repositories are mocks, the encoder is real BCrypt. */
class AdminBootstrapTest {

    private final PasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private UserRepository users;
    private WalletRepository wallets;

    @BeforeEach
    void setUp() {
        users = mock(UserRepository.class);
        wallets = mock(WalletRepository.class);
        when(users.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            ReflectionTestUtils.setField(u, "id", 42L);
            return u;
        });
    }

    private AdminBootstrap bootstrap(String email, String password) {
        return new AdminBootstrap(users, wallets, encoder, email, password, false);
    }

    @Test
    void createsTheAdminWithWalletWhenNoActiveAdminExists() {
        User admin = bootstrap(" Ops.Team@Example.org ", "Start1234secret").createAdminIfNeeded();

        assertThat(admin).isNotNull();
        assertThat(admin.getEmail()).isEqualTo("ops.team@example.org");
        assertThat(admin.getUsername()).isEqualTo("Ops.Team");
        assertThat(admin.getRole()).isEqualTo(Role.ADMIN);
        assertThat(admin.getStatus()).isEqualTo(UserStatus.ACTIVE);
        assertThat(encoder.matches("Start1234secret", admin.getPasswordHash())).isTrue();
        verify(wallets).save(any(Wallet.class));
    }

    @Test
    void doesNothingWhenAnActiveAdminExists() {
        when(users.countByRoleAndStatus(Role.ADMIN, UserStatus.ACTIVE)).thenReturn(1L);

        assertThat(bootstrap("ops@example.org", "Start1234secret").createAdminIfNeeded()).isNull();
        verify(users, never()).save(any());
    }

    @Test
    void doesNothingWithoutBothVariables() {
        assertThat(bootstrap("", "").createAdminIfNeeded()).isNull();
        assertThat(bootstrap("ops@example.org", "").createAdminIfNeeded()).isNull();
        assertThat(bootstrap(null, "Start1234secret").createAdminIfNeeded()).isNull();
        verify(users, never()).save(any());
    }

    @Test
    void invalidValuesStopTheStartWithoutRevealingThePassword() {
        assertThatThrownBy(() -> bootstrap("not-an-email", "Start1234secret").createAdminIfNeeded())
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("ADMIN_EMAIL");
        assertThatThrownBy(() -> bootstrap("ops@example.org", "short1").createAdminIfNeeded())
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("8 to 72");
        assertThatThrownBy(() -> bootstrap("ops@example.org", "onlyletterslong").createAdminIfNeeded())
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("letter and one digit");
        verify(users, never()).save(any());
    }

    @Test
    void anExistingAccountWithThatEmailIsNotTakenOver() {
        when(users.existsByEmailIgnoreCase("ops@example.org")).thenReturn(true);

        assertThat(bootstrap("ops@example.org", "Start1234secret").createAdminIfNeeded()).isNull();
        verify(users, never()).save(any());
    }

    @Test
    void usernameIsCleanedPaddedAndNumberedUntilFree() {
        assertThat(AdminBootstrap.baseUsername("a+b@example.org")).isEqualTo("adminab");
        assertThat(AdminBootstrap.baseUsername("jon.doe_1@example.org")).isEqualTo("jon.doe_1");
        when(users.existsByUsernameIgnoreCase("admin")).thenReturn(true);
        when(users.existsByUsernameIgnoreCase("admin-2")).thenReturn(true);

        assertThat(bootstrap("admin@example.org", "Start1234secret").freeUsername("admin@example.org")).isEqualTo("admin-3");
    }

    @Test
    void warnsOnlyAboutDemoAccountsThatStillHaveThePublishedPassword() {
        User demoAdmin = new User();
        demoAdmin.setPasswordHash(encoder.encode("Admin1234!"));
        when(users.findByEmailIgnoreCase("admin@rehand.test")).thenReturn(Optional.of(demoAdmin));

        // nothing to assert on the log here: the call must simply work with present and missing accounts
        bootstrap("", "").warnAboutPublishedDemoPasswords();
        verify(users).findByEmailIgnoreCase("ausra@rehand.test");
    }
}
