package com.rehand.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.session.SessionRegistryImpl;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.security.web.header.writers.StaticHeadersWriter;
import org.springframework.security.web.session.HttpSessionEventPublisher;

import com.rehand.security.LoginAttemptService;
import com.rehand.security.LoginThrottleFilter;
import com.rehand.service.AppUserDetailsService;

/**
 * Web security: form login on /login (the login name is the e-mail address), remember-me,
 * logout via POST /logout, CSRF enabled (Thymeleaf adds the hidden token to every
 * {@code th:action} POST form), login brake (LoginThrottleFilter), tracked sessions (SessionRegistry) and the
 * security headers CSP, Referrer-Policy and Permissions-Policy. See docs/hardening-notes.md.
 *
 * Settings:
 * <ul>
 *   <li>{@code app.remember-me-key}: secret used to sign remember-me cookies. The default is only
 *       for development; the prod profile requires APP_REMEMBER_ME_KEY and has no default.</li>
 *   <li>{@code app.remember-me-days}: how long "keep me logged in" lasts (default 14).</li>
 * </ul>
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /**
     * Content-Security-Policy (security audit #7). Templates contain no inline script, no on*= handler and no
     * style attribute; scripts and styles come from /js and /css. blob: in img-src is for the photo previews
     * of app.js (URL.createObjectURL), data: for small inline images.
     */
    static final String CONTENT_SECURITY_POLICY = "default-src 'self'; img-src 'self' blob: data:; object-src 'none'; "
            + "base-uri 'self'; form-action 'self'; frame-ancestors 'none'";

    static final String PERMISSIONS_POLICY = "camera=(), microphone=(), geolocation=()";

    /**
     * Banned accounts get their own message on the login page, and so does the login brake
     * (5 failures per e-mail or 20 per IP lock for 15 minutes); every other failure is "wrong email or password".
     * The failure event has already been counted when this handler runs, so the attempt that triggers the lock
     * already shows the lock message.
     */
    @Bean
    public AuthenticationFailureHandler loginFailureHandler(LoginAttemptService loginAttemptService) {
        return (request, response, exception) -> {
            boolean banned = exception instanceof DisabledException || exception instanceof LockedException;
            String target = banned ? "/login?banned"
                    : loginAttemptService.isBlocked(request.getParameter("email"), request.getRemoteAddr())
                            ? "/login?locked" : "/login?error";
            response.sendRedirect(request.getContextPath() + target);
        };
    }

    /**
     * Knows every logged-in session per user (security audit #9), so SessionInvalidator can end them after a
     * password change, a ban, a role change or an account deletion. It learns about ended sessions through
     * {@link #httpSessionEventPublisher()}.
     */
    @Bean
    public SessionRegistry sessionRegistry() {
        return new SessionRegistryImpl();
    }

    /** Publishes servlet session events (created, destroyed, id changed) to the SessionRegistry. */
    @Bean
    public HttpSessionEventPublisher httpSessionEventPublisher() {
        return new HttpSessionEventPublisher();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                   AppUserDetailsService userDetailsService,
                                                   AuthenticationFailureHandler loginFailureHandler,
                                                   LoginAttemptService loginAttemptService,
                                                   SessionRegistry sessionRegistry,
                                                   @Value("${app.remember-me-key:rehand-dev-remember-me-key-change-in-production}") String rememberMeKey,
                                                   @Value("${app.remember-me-days:14}") int rememberMeDays) throws Exception {
        http
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.GET,
                        "/",
                        "/listings",
                        "/listings/{id:\\d+}",
                        "/categories/**",
                        "/users/{id:\\d+}",
                        "/users/{id:\\d+}/reviews",
                        "/api/search/**").permitAll()
                .requestMatchers("/login", "/register", "/error").permitAll()
                .requestMatchers("/css/**", "/js/**", "/img/**", "/uploads/**", "/favicon.ico").permitAll()
                .requestMatchers("/admin/**").hasRole("ADMIN")
                .anyRequest().authenticated())
            .formLogin(form -> form
                .loginPage("/login")
                .usernameParameter("email")
                .passwordParameter("password")
                .defaultSuccessUrl("/")
                .failureHandler(loginFailureHandler)
                .permitAll())
            .rememberMe(remember -> remember
                .key(rememberMeKey)
                .rememberMeParameter("remember-me")
                .tokenValiditySeconds(rememberMeDays * 24 * 60 * 60)
                .userDetailsService(userDetailsService))
            .logout(logout -> logout
                .logoutUrl("/logout")
                .logoutSuccessUrl("/?logout")
                .invalidateHttpSession(true)
                .deleteCookies("JSESSIONID")
                .permitAll())
            // Locked logins are refused before the password is checked (security audit #5).
            .addFilterBefore(new LoginThrottleFilter(loginAttemptService), UsernamePasswordAuthenticationFilter.class)
            // Unlimited sessions per user, but tracked, so they can be expired (audit #9). An expired session is
            // logged out on its next request and sent to the login page with a message.
            .sessionManagement(session -> session
                .maximumSessions(-1)
                .sessionRegistry(sessionRegistry)
                .expiredUrl("/login?expired"))
            // Security headers (audit #7). Spring Security already sends X-Content-Type-Options, X-Frame-Options
            // DENY, Cache-Control for pages and (over HTTPS) Strict-Transport-Security.
            .headers(headers -> headers
                .contentSecurityPolicy(csp -> csp.policyDirectives(CONTENT_SECURITY_POLICY))
                .referrerPolicy(referrer -> referrer
                    .policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN))
                .addHeaderWriter(new StaticHeadersWriter("Permissions-Policy", PERMISSIONS_POLICY)))
            .csrf(Customizer.withDefaults());
        return http.build();
    }
}
