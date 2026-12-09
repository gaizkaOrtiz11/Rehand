# Security hardening and "Delete account"

Fixes for findings 1, 5, 7 and 9 of `docs/security-audit.md` (status per finding in `docs/security-audit-status.md`) (2, 3, 4 and 6 were done by the integrator) and
the missing plan form "Delete account".

## Routes and forms

| Route | Method | What | Form |
| --- | --- | --- | --- |
| `/profile` | GET | Profile page, now with the "Delete account" danger zone (`profile/delete.html`, fragment `dangerZone`) | - |
| `/profile/delete` | POST | Delete or anonymise the account: password + "I understand" checkbox | **new form (+1)** |
| `/login?locked` | GET | Message: too many failed attempts, paused for 15 minutes | - |
| `/login?expired` | GET | Message: logged out after a password change or a moderator action | - |
| `/register` | POST | Now refuses more than 10 attempts per IP and hour (global form error) | existing |
| `/profile/password` | POST | Now logs out every other session of the account | existing |

One new HTML form (plan form 6, "Delete account").

## Classes

| Class | Role |
| --- | --- |
| `config/AdminBootstrap` | ApplicationRunner (order 100, after `DemoDataLoader` at order 0): creates the first admin from `ADMIN_EMAIL` / `ADMIN_PASSWORD` when no ACTIVE admin exists; warns in prod about demo accounts with published passwords |
| `security/LoginAttemptService` | Sliding-window counters per e-mail and per IP, fed by `AuthenticationFailureBadCredentialsEvent` / `AuthenticationSuccessEvent`; registration limit |
| `security/LoginThrottleFilter` | Before `UsernamePasswordAuthenticationFilter`: a locked POST /login goes to `/login?locked` without a password check. Not a bean on purpose (it would also run outside the security chain) |
| `service/SessionInvalidator` | Expires the sessions of a user id in the `SessionRegistry` |
| `service/AccountDeletionService` | Rules and outcome of "Delete account" |
| `service/AccountDeletionQueries` | Its database work (JPQL + native SQL on tables of other steps), mockable |
| `config/SecurityConfig` | Headers, session registry, throttle filter, failure handler with the lock message |

Small edits: `UserService` (5-argument constructor with `SessionInvalidator`, the old 4-argument one still works
for tests; `changePassword(..., keepSessionId)`; session expiry in `ban` and `changeRole`), `AppUserDetails`
(equals/hashCode by user id), `ProfileController` (delete route, current session kept on password change),
`AuthController` (registration limit, the auto-login session is registered in the `SessionRegistry`),
`UserRepository.countByRoleAndStatus`, `DemoDataLoader` (runs `demo-users.sql` first, `@Order(0)`).

## Decisions

### 1. No accounts in production

* `data.sql` contains only the category tree. `demo-users.sql` holds users 1 to 3, wallets 1 to 3 and ledger rows
  1 and 2 with the same ids as before, so `demo-listings.sql`, `demo-orders.sql` (which re-dates ledger rows 1
  and 2 and recomputes wallets 2 and 3) and `demo-offers.sql` work unchanged. Everything is `INSERT IGNORE`:
  on an existing database, where users 1 to 3 already exist, nothing changes.
* Fresh database with demo data: schema.sql and data.sql run during start-up, then `DemoDataLoader` inserts the
  demo users before the other demo scripts. They now arrive a moment after the web server starts listening
  (ApplicationRunners run after start-up); harmless on a development machine.
* `AdminBootstrap` validates like registration (e-mail format, 8 to 72 characters, letter and digit, 72 bytes),
  derives the username from the e-mail's local part (`admin-2`, `admin-3` if taken), stores a BCrypt hash and an
  empty wallet. Invalid values stop the start with a message that never contains the password. It never promotes
  an existing account. `ADMIN_EMAIL` / `ADMIN_PASSWORD` are mapped in `application.properties`, so they work in
  every profile.

### 5. Login brake

* Keys: lowercased, trimmed e-mail and `request.getRemoteAddr()`. Behind Nginx the prod profile sets
  `server.forward-headers-strategy=framework`, so this is the client address from `X-Forwarded-For`
  (Nginx must set it: `proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for`).
* 5 failures per e-mail or 20 per IP inside 15 minutes start a 15-minute lock. Locked attempts are refused before
  the password is checked and are not counted again. The attempt that triggers the lock already shows the lock
  message (the failure handler checks after the event was counted).
* A success clears the e-mail counter only: an attacker with one valid account cannot reset an IP's counter.
* The message does not say whether the account or the network is locked, and unknown e-mails are counted like
  known ones, so the lock reveals nothing about which accounts exist.
* Memory is bounded: at most 10,000 keys per map (idle ones purged first, then unlocked ones), and a scheduled
  purge every 10 minutes.
* Residual risks (accepted for a single-server course project): counters live in memory per instance and reset on
  restart; many students behind one campus NAT share the 20-per-IP budget; a targeted attacker can lock a known
  e-mail for 15 minutes at a time (no permanent lockout, so no permanent denial of service).

### 7. Security headers

* CSP: `default-src 'self'; img-src 'self' blob: data:; object-src 'none'; base-uri 'self'; form-action 'self';
  frame-ancestors 'none'`. Checked before enabling it: no template has an inline `<script>`, an `on*=` handler,
  a `<style>` element or a `style` attribute, and no JavaScript sets inline styles or uses `eval`. The photo preview
  of `app.js` uses `URL.createObjectURL`, which is why `img-src` allows `blob:`; the search suggestions use
  `fetch` to the same origin (`connect-src` falls back to `'self'`). The static SVGs have no inline styles.
* Referrer-Policy `strict-origin-when-cross-origin`; Permissions-Policy via `StaticHeadersWriter` (works on every
  Spring Security 6 version, unlike the newer `permissionsPolicyHeader` DSL). Spring Security's defaults stay:
  `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, no-cache for pages, HSTS over HTTPS.
* Rule for every later page: JavaScript in `static/js/*.js`, styles in CSS files.

### 9. Sessions

* `SessionRegistryImpl` + `HttpSessionEventPublisher` beans and `sessionManagement().maximumSessions(-1)
  .sessionRegistry(...).expiredUrl("/login?expired")`: unlimited sessions, all tracked. An expired session is
  logged out by `ConcurrentSessionFilter` on its next request (remember-me cookie cleared too).
* `AppUserDetails.equals/hashCode` use the user id, so all sessions of one account are found even after an e-mail
  change.
* Password change keeps the current session and ends the others; ban, role change (the role is copied into the
  session at login) and account deletion end all of them.
* Sessions opened by the automatic login after registration are registered by hand in `AuthController`.
  To verify on a real run: that sessions created by a remember-me login are registered too (Spring Security passes
  the session strategy to the remember-me filter in recent versions). If not, a banned member who came back through
  a remember-me cookie keeps that one session until it times out; the cookie itself is refused after the ban.

### Delete account

* Rules, in this order: checkbox ticked, password correct, not the last active admin; then (with the member's
  listings locked) no order in PAID, SHIPPED or DELIVERED as buyer or seller, no ACCEPTED offer that can still be
  checked out, and (with the wallet row locked, lock order listing, offer, wallet) a zero balance ("withdraw
  first"). PENDING offers do not block: they are withdrawn when the member made them and declined when the other
  side did, and the other member gets a notification.
* `users.status` only allows ACTIVE and BANNED and the schema stays unchanged; BANNED would be wrong (it tells
  moderators and members something false). So:
  * **Deleted** when no order (any status), review, chat message or report involves the member or their listings:
    follows are deleted first (RESTRICT keys), then the user row; the database cascades to wallet, ledger, listings,
    photos, offers, conversations, favorites, saved searches and notifications. Photo and avatar files are removed
    after the commit (demo photos are skipped).
  * **Anonymised** otherwise, so other members' orders, reviews and chats stay whole: e-mail
    `deleted-<id>@rehand.invalid`, username `deleted-user-<id>` (a random tail if somebody registered that exact
    name), no city, bio or avatar, role MEMBER, status ACTIVE, a BCrypt hash of 32 random bytes (nobody can log in).
    Listings that are not SOLD become REMOVED; follows, favorites, saved searches and the member's notifications are
    deleted. The empty wallet and its ledger stay as the financial record. Messages the member sent stay in the
    other members' chats, shown under the anonymous name.
* Afterwards every session of the account is expired, this browser is logged out (session invalidated,
  remember-me cookie cleared) and redirected to `/` with a flash message.

## Configuration (prod)

| Variable | Meaning |
| --- | --- |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD` | First administrator; only used while there is no active admin. Remove the password afterwards. |
| `APP_REMEMBER_ME_KEY` | Required (integrator). |

## Manual test script

1. Fresh database, prod-like: `APP_LOAD_DEMO_DATA=false ADMIN_EMAIL=ops@example.org ADMIN_PASSWORD=Start1234secret`.
   Log line "Created the administrator account ops@example.org"; `SELECT id, email, role FROM users` shows only it;
   `admin@rehand.test` cannot log in. Restart: nothing is created again.
2. Default profile: the three demo accounts exist as before (ids 1 to 3), balances 8.00 and 67.50.
3. Log in as `mikel@rehand.test` with a wrong password 5 times: the fifth answer is the "paused for 15 minutes"
   message; the right password is now refused with the same message; `ausra@rehand.test` still logs in.
4. Register 11 times from the same browser within an hour (fill the form with errors): the 11th answer says
   "Too many sign-ups from your network".
5. Browser DevTools, Network tab, any page: response headers contain `Content-Security-Policy`,
   `Referrer-Policy` and `Permissions-Policy`; the Console shows no CSP violation on home, listing, publish
   (choose photos: the previews appear), wallet, offers and orders pages.
6. Log in as ausra in two browsers. Change the password in browser A: A stays logged in, the next click in B
   lands on `/login?expired`.
7. As admin, ban mikel while mikel is logged in elsewhere: mikel's next click lands on the login page.
8. As mikel (demo data): Profile, Delete account. Without the checkbox the browser asks for it; with a wrong
   password: "The password is not correct". With the right one: refused because of the open orders 5002 and 5003.
9. Register a new member, top up 10.00, try to delete: "Withdraw it first". Withdraw, delete: redirected to the
   home page, "Your account and everything in it have been deleted"; the e-mail can be registered again.
10. A member with a completed order deleting the account: the order page of the other party now shows
    `deleted-user-<id>`; the member's active listings are gone from search.
