# Rehand security audit (2026-11-27)

Static review of every controller, service, repository, config file, template and script in `rehand/`,
plus a dependency check of the Spring Boot 3.5.0 parent. No live attack was run.

**Summary:** the application code is in good shape (CSRF on, ownership checks everywhere, row locks on money,
safe uploads, no XSS sinks). The real risks are in **deployment defaults**: a public deploy as configured
today would come up with a known admin password, a forgeable remember-me key and outdated Tomcat.

| # | Severity | Finding | Where |
|---|---|---|---|
| 1 | High | Prod profile seeds admin account with password published in README | `application-prod.properties`, `data.sql`, `README.md` |
| 2 | High | Hard-coded remember-me signing key, never overridden in any profile | `SecurityConfig.java` |
| 3 | High | Outdated Spring Boot 3.5.0 (Tomcat 10.1.41) with known multipart DoS CVEs | `pom.xml` |
| 4 | Medium | MySQL (root/`rehand_root`) and Adminer published on all network interfaces | `docker-compose.yml` |
| 5 | Medium | No brute-force protection on `/login` | `SecurityConfig.java` |
| 6 | Medium | Demo data (orders, wallet balances) loads in prod by default | `application.properties` |
| 7 | Low | No Content-Security-Policy / Referrer-Policy / Permissions-Policy headers | `SecurityConfig.java` |
| 8 | Low | Account enumeration via the register form | `AuthController.java` |
| 9 | Low | Changing password or banning a user does not end existing sessions | `UserService.java` |
| 10 | Info | Default DB password `rehand_dev` in properties and compose (fine locally) | properties, compose |

---

## 1. High: prod seeds a known admin password

`application-prod.properties` sets `spring.sql.init.mode=${SQL_INIT_MODE:always}`, and the base file points
`data-locations` at `data.sql`. So on the first prod start, `data.sql` inserts `admin@rehand.test` (role ADMIN)
and two members with BCrypt hashes whose plain passwords (`Admin1234!`, `Member1234!`) are in `README.md`.
Anyone who reads the repo can log in as admin on the public site.

Fix (pick one):
- In `application-prod.properties`: `spring.sql.init.mode=${SQL_INIT_MODE:never}` and import `schema.sql` by hand
  once; or split users into a `demo-users.sql` that only `DemoDataLoader` runs.
- Or keep categories in `data.sql`, move the three users out, and create the real admin from an env var
  (`ADMIN_EMAIL` / `ADMIN_PASSWORD`) in an `ApplicationRunner` when no admin exists.

## 2. High: remember-me key is hard-coded

`@Value("${app.remember-me-key:rehand-dev-remember-me-key-change-in-production}")` and no profile, env file or
README sets it. Spring's token is `user:expiry:hmac(user:expiry:passwordHash:key)`. With the key public and the
seeded password hashes public in `data.sql`, an attacker can mint a valid "keep me logged in" cookie for the
seeded accounts without logging in, valid for 14 days.

Fix: no default in prod. In `application-prod.properties` add `app.remember-me-key=${REMEMBER_ME_KEY}` (startup fails
if missing) and generate it with `openssl rand -base64 48`. Also set it in `docker-compose.yml` from `.env`.

## 3. High: outdated framework / Tomcat

Spring Boot 3.5.0 ships Tomcat 10.1.41 and Spring Framework 6.2.7. Tomcat < 10.1.42 has
CVE-2025-48988 and CVE-2025-48976 (memory-exhaustion DoS with many multipart parts / large part headers), and
later 10.1.x releases fixed more multipart and HTTP/2 DoS issues (CVE-2025-52520, CVE-2025-53506, CVE-2025-61795).
Rehand accepts multipart uploads (listing photos, avatars), so these apply.

Fix: bump the parent to the latest 3.5.x (`<version>3.5.15</version>` at the time of writing), rebuild, run tests.
Optionally add `org.owasp:dependency-check-maven` or GitHub Dependabot to catch future ones.

## 4. Medium: database and Adminer exposed on the network

`ports: "3307:3306"` and `"8081:8080"` bind to `0.0.0.0`. On the KTU/campus Wi-Fi anyone can connect to MySQL with
`root` / `rehand_root` (default) or browse it through Adminer.

Fix: bind to loopback.
```yaml
ports:
  - "127.0.0.1:${DB_HOST_PORT:-3307}:3306"
...
  - "127.0.0.1:${ADMINER_PORT:-8081}:8080"
```
Don't ship Adminer in any public deployment.

## 5. Medium: unlimited login attempts

Form login has no throttling or lockout, so passwords (minimum 8 chars, one letter + one digit) can be brute-forced
online. Fix: a small `AuthenticationFailureBadCredentialsEvent` listener that counts failures per email + IP in a
`ConcurrentHashMap` (or Caffeine) and rejects for 15 minutes after 5-10 failures; or `limit_req` in Nginx on
`POST /login` for the prod setup. Same idea is cheap to add to `POST /register`.

## 6. Medium: demo data in production

`app.load-demo-data=${APP_LOAD_DEMO_DATA:true}` lives in the base file, so prod also loads 24 demo listings, demo
orders and wallet balances unless the env var is set. Fix: `app.load-demo-data=false` in
`application-prod.properties`.

## 7. Low: missing browser hardening headers

Spring Security already sends `X-Frame-Options: DENY`, `X-Content-Type-Options: nosniff`, cache headers and HSTS
over HTTPS. There's no CSP. The templates have no inline `<script>` and no `style=""` attributes, so a strict policy
fits as is:
```java
.headers(h -> h
    .contentSecurityPolicy(csp -> csp.policyDirectives(
        "default-src 'self'; img-src 'self' blob: data:; object-src 'none'; base-uri 'self'; "
      + "form-action 'self'; frame-ancestors 'none'"))
    .referrerPolicy(r -> r.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN))
    .permissionsPolicyHeader(p -> p.policy("camera=(), microphone=(), geolocation=()")))
```
(`blob:` is needed for the photo preview in `app.js`.)

## 8. Low: account enumeration

`POST /register` says "That email address is already registered". Login is correctly generic. Common trade-off;
acceptable for a course project, worth a sentence in the report.

## 9. Low: sessions survive password change / ban

`changePassword` doesn't end other sessions, and `AppUserDetails.isEnabled()` is only checked at login, so a banned
user keeps an open session. (Remember-me cookies are invalidated by a password change because the hash is in the
signature.) Fix when the admin area lands: register a `SessionRegistry` and expire the user's sessions on ban /
password change.

## 10. Info: default DB credentials

`rehand_dev` / `rehand_root` defaults are fine for local use and prod already requires env vars with no default.
Make sure `.env` stays git-ignored (it is).

---

## Checked and OK

**CSRF / request forgery**
- CSRF protection on (`csrf(Customizer.withDefaults())`); every `method="post"` form uses `th:action`, so all get
  the hidden `_csrf` token. Logout is POST-only.
- No state change on GET. The only `fetch()` is the GET search-suggest call.
- Session cookie `SameSite=Lax` + `Secure` in prod; `HttpOnly` by default.
- No SSRF surface: the server never fetches user-supplied URLs.

**Open redirects**
- `ReturnTo.isSafe` blocks `//host`, `/\host`, whitespace, control chars and braces.
- `GlobalExceptionHandler` only redirects to a Referer on the same host, path-only.

**Authorization (IDOR)**
- Listings: `loadManageable` checks owner/admin on edit, status, delete, photo delete/cover.
- Orders: `view` hides other people's orders (404); ship = seller only, deliver/complete = buyer only,
  cancel = party or admin, and only while PAID.
- Offers: `lockForAnswer` checks party + whose turn; `requireCheckoutOffer` ties the offer to the same listing and
  buyer, accepted, unexpired, unused — you can't reuse someone else's discounted offer.
- Wallet: every query is scoped by the logged-in user id; hidden/removed listings 404 for non-owners.

**Injection**
- All queries are JPQL with bind parameters or Spring Data derived queries; `LIKE` input is escaped; sort is
  whitelisted (`SORT_OPTIONS`). No native SQL with string concatenation.
- Thymeleaf: no `th:utext`, no `[(...)]`, no inline JS. JS uses `textContent` / `createElement` only.

**Business logic / money**
- Prices come from the server (listing or accepted offer), never from the form.
- Wallet rows locked `FOR UPDATE`, listing row locked at checkout: no double-spend or double-sell race.
- Amount bounds enforced in both DTO and service (top-up 5-1000, offers > 0 and < asking price, withdraw ≤ balance).
- Card/IBAN data validated and discarded, never stored.

**Uploads**
- Magic-byte check (JPEG/PNG/WebP only, no SVG), random UUID file names, path-escape check, 5 MB per file,
  served with `nosniff`.

**Passwords / sessions**
- BCrypt, 72-byte limit enforced, current password required to change it, session id rotated after
  registration-login.

**Errors / info leaks**
- Stack traces, messages and binding errors disabled in error pages; custom 403/404/500 templates.
- No API keys, tokens or private keys in the source or git history (only the DB / demo defaults listed above).
- No CDN or third-party scripts.
