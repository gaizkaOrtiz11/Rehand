package com.rehand.config;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.rehand.domain.Role;
import com.rehand.domain.User;
import com.rehand.domain.UserStatus;
import com.rehand.domain.Wallet;
import com.rehand.dto.RegisterForm;
import com.rehand.repository.UserRepository;
import com.rehand.repository.WalletRepository;

/**
 * Creates the first administrator from the environment, so a production database never needs an account
 * with a published password (data.sql holds only categories, the demo accounts are in demo-users.sql).
 *
 * <ul>
 *   <li>{@code app.admin.email} ({@code ADMIN_EMAIL}) and {@code app.admin.password} ({@code ADMIN_PASSWORD}):
 *       when both are set and no ACTIVE admin exists, an ADMIN account is created with that e-mail, a username
 *       taken from the e-mail's local part, the BCrypt hash of the password and an empty wallet. The password
 *       follows the registration rules (8 to 72 characters, at least one letter and one digit, at most 72 bytes).
 *       Invalid values stop the start-up with a clear message, so a typo is never silently ignored.</li>
 *   <li>Without demo data ({@code app.load-demo-data=false}, the prod profile) it also warns when one of the old
 *       demo accounts from an earlier data.sql still has its published password.</li>
 * </ul>
 * Runs after {@link DemoDataLoader} (order 0), so with demo data the demo admin already exists and nothing is created.
 * The password is never logged.
 */
@Component
@Order(100)
public class AdminBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

    /** The accounts that older versions of data.sql created everywhere, with the passwords printed in README.md. */
    static final Map<String, String> PUBLISHED_DEMO_PASSWORDS = Map.of(
            "admin@rehand.test", "Admin1234!",
            "ausra@rehand.test", "Member1234!",
            "mikel@rehand.test", "Member1234!");

    private static final int MIN_PASSWORD = 8;
    private static final int MAX_PASSWORD = 72;
    private static final int MIN_USERNAME = 3;
    private static final int MAX_USERNAME = 40;

    private final UserRepository userRepository;
    private final WalletRepository walletRepository;
    private final PasswordEncoder passwordEncoder;
    private final String adminEmail;
    private final String adminPassword;
    private final boolean demoData;

    public AdminBootstrap(UserRepository userRepository,
                          WalletRepository walletRepository,
                          PasswordEncoder passwordEncoder,
                          @Value("${app.admin.email:}") String adminEmail,
                          @Value("${app.admin.password:}") String adminPassword,
                          @Value("${app.load-demo-data:false}") boolean demoData) {
        this.userRepository = userRepository;
        this.walletRepository = walletRepository;
        this.passwordEncoder = passwordEncoder;
        this.adminEmail = adminEmail == null ? "" : adminEmail.trim();
        this.adminPassword = adminPassword == null ? "" : adminPassword;
        this.demoData = demoData;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        createAdminIfNeeded();
        if (!demoData) {
            warnAboutPublishedDemoPasswords();
        }
    }

    /**
     * @return the created admin, or null when nothing was created
     * @throws IllegalStateException when the variables are set but invalid
     */
    User createAdminIfNeeded() {
        if (userRepository.countByRoleAndStatus(Role.ADMIN, UserStatus.ACTIVE) > 0) {
            return null;
        }
        if (adminEmail.isEmpty() && adminPassword.isEmpty()) {
            log.warn("There is no active administrator. Set ADMIN_EMAIL and ADMIN_PASSWORD and restart to create one.");
            return null;
        }
        if (adminEmail.isEmpty() || adminPassword.isEmpty()) {
            log.warn("There is no active administrator, but only one of ADMIN_EMAIL and ADMIN_PASSWORD is set. "
                    + "Set both and restart to create one.");
            return null;
        }

        String email = adminEmail.toLowerCase(Locale.ROOT);
        String problem = validate(email, adminPassword);
        if (problem != null) {
            throw new IllegalStateException("Cannot create the administrator from ADMIN_EMAIL and ADMIN_PASSWORD: " + problem);
        }
        if (userRepository.existsByEmailIgnoreCase(email)) {
            log.warn("There is no active administrator, but {} already belongs to an account (banned or member). "
                    + "Nothing was created: promote it by hand or choose another ADMIN_EMAIL.", email);
            return null;
        }

        User admin = new User();
        admin.setEmail(email);
        admin.setUsername(freeUsername(email));
        admin.setPasswordHash(passwordEncoder.encode(adminPassword));
        admin.setRole(Role.ADMIN);
        admin.setStatus(UserStatus.ACTIVE);
        admin = userRepository.save(admin);
        walletRepository.save(new Wallet(admin, BigDecimal.ZERO.setScale(2)));
        log.info("Created the administrator account {} (username {}) from ADMIN_EMAIL. "
                + "You can remove ADMIN_PASSWORD from the environment now.", email, admin.getUsername());
        return admin;
    }

    /** Null when the values are acceptable, otherwise the reason (never containing the password). */
    static String validate(String email, String password) {
        if (email.length() > 255 || !email.matches(RegisterForm.EMAIL_PATTERN)) {
            return "ADMIN_EMAIL is not a valid e-mail address.";
        }
        if (password.length() < MIN_PASSWORD || password.length() > MAX_PASSWORD) {
            return "ADMIN_PASSWORD must have 8 to 72 characters.";
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD) {
            return "ADMIN_PASSWORD must be at most 72 bytes long.";
        }
        if (!password.matches(RegisterForm.PASSWORD_PATTERN)) {
            return "ADMIN_PASSWORD needs at least one letter and one digit.";
        }
        return null;
    }

    /** The e-mail's local part reduced to the username alphabet, padded or numbered until it is free. */
    String freeUsername(String email) {
        String base = baseUsername(email);
        String candidate = base;
        for (int n = 2; userRepository.existsByUsernameIgnoreCase(candidate); n++) {
            String suffix = "-" + n;
            candidate = base.substring(0, Math.min(base.length(), MAX_USERNAME - suffix.length())) + suffix;
        }
        return candidate;
    }

    static String baseUsername(String email) {
        String local = email.substring(0, Math.max(0, email.indexOf('@')));
        String cleaned = local.replaceAll("[^A-Za-z0-9._-]", "");
        if (cleaned.length() < MIN_USERNAME) {
            cleaned = "admin" + cleaned;
        }
        return cleaned.length() > MAX_USERNAME ? cleaned.substring(0, MAX_USERNAME) : cleaned;
    }

    /** A database seeded by an older data.sql still contains the demo accounts: say so loudly in production. */
    void warnAboutPublishedDemoPasswords() {
        PUBLISHED_DEMO_PASSWORDS.forEach((email, published) -> userRepository.findByEmailIgnoreCase(email)
                .filter(user -> passwordEncoder.matches(published, user.getPasswordHash()))
                .ifPresent(user -> log.warn("SECURITY: the demo account {} (id {}) still has the password published "
                        + "in README.md. Delete it or change its password.", email, user.getId())));
    }
}
