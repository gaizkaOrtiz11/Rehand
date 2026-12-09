package com.rehand.security;

import java.io.IOException;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Sits in front of Spring Security's UsernamePasswordAuthenticationFilter (see SecurityConfig) and answers a
 * POST /login for a locked e-mail address or client IP with a redirect to {@code /login?locked}, without
 * checking the password. Deliberately not a Spring bean: a {@code @Component} filter would also be registered
 * in the servlet container and run outside the security chain.
 */
public class LoginThrottleFilter extends OncePerRequestFilter {

    static final String LOCKED_URL = "/login?locked";

    private final LoginAttemptService loginAttemptService;

    public LoginThrottleFilter(LoginAttemptService loginAttemptService) {
        this.loginAttemptService = loginAttemptService;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !("POST".equals(request.getMethod()) && "/login".equals(request.getServletPath()));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (loginAttemptService.isBlocked(request.getParameter("email"), request.getRemoteAddr())) {
            response.sendRedirect(request.getContextPath() + LOCKED_URL);
            return;
        }
        chain.doFilter(request, response);
    }
}
