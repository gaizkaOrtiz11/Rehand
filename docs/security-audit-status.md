# Rehand security audit: status of each finding

Findings of the security review of steps 1 to 6 and what was done about each one. The details of every fix,
the residual risks and a manual test script are in `docs/hardening-notes.md`.

Status table for the findings of `docs/security-audit.md` (the original audit of 27 November 2026, kept unchanged).

Status values: **fixed** (the weakness is gone), **mitigated** (reduced, a residual risk is documented),
**accepted** (left as is on purpose, with the reason).

| # | Finding | Severity | Status | What was done |
| --- | --- | --- | --- | --- |
| 1 | Production seeds a known admin password: `data.sql` (run on every start, also in prod) created `admin@rehand.test` / `Admin1234!` and two members with published passwords | High | fixed | The three demo accounts, their wallets and opening top-ups moved to `demo-users.sql`, loaded first by `DemoDataLoader` only when `app.load-demo-data=true` (never in prod). `data.sql` holds only categories. The first prod admin comes from `ADMIN_EMAIL` / `ADMIN_PASSWORD` (`AdminBootstrap`, BCrypt, password rules, never logged). Prod logs a warning if an old database still has a demo account with its published password. |
| 2 | Prod could start with the default remember-me key | High | fixed | (integrator) prod requires `APP_REMEMBER_ME_KEY`, no default. |
| 3 | Outdated Spring Boot with known CVEs | Medium | fixed | (integrator) Spring Boot 3.5.16. |
| 4 | MySQL and Adminer published on all interfaces in Docker Compose | Medium | fixed | (integrator) bound to `127.0.0.1`. |
| 5 | No protection against password guessing on `/login` (and mass sign-ups on `/register`) | Medium | mitigated | `LoginAttemptService` + `LoginThrottleFilter`: 5 failures per e-mail or 20 per client IP within 15 minutes lock that e-mail / IP for 15 minutes (`/login?locked`), checked before the password; success resets the e-mail counter; bounded maps, purged every 10 minutes. `POST /register`: 10 attempts per IP and hour. Residual: in-memory and per instance, shared IPs (campus NAT) share the IP budget. |
| 6 | Prod could load demo data | Medium | fixed | (integrator) `app.load-demo-data=false` in `application-prod.properties`. |
| 7 | Missing security headers (CSP, Referrer-Policy, Permissions-Policy) | Medium | fixed | `SecurityConfig.headers(...)`: `Content-Security-Policy: default-src 'self'; img-src 'self' blob: data:; object-src 'none'; base-uri 'self'; form-action 'self'; frame-ancestors 'none'`, `Referrer-Policy: strict-origin-when-cross-origin`, `Permissions-Policy: camera=(), microphone=(), geolocation=()`. All templates checked: no inline script, no `on*=` handler, no `style` attribute. |
| 8 | Account enumeration: `POST /register` says the e-mail is already registered | Low | accepted | Common trade-off for a sign-up form; login stays generic. The per-IP limit on `/register` (finding 5) slows bulk probing. |
| 9 | Sessions survive a password change or a ban | Medium | fixed | `SessionRegistry` + `HttpSessionEventPublisher`, `maximumSessions(-1)` (tracked, unlimited). `SessionInvalidator` expires the other sessions after a password change and every session after a ban, a role change and an account deletion (`/login?expired`). Principals compare by user id. Sessions created by registration are registered by hand. Remember-me cookies stop working by themselves after a password change (the signature contains the hash) and a ban (account disabled). |
