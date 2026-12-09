# Step 2: accounts and layout

Registration, login, remember-me and the member's own profile. Pages use the layout and form fragments from
step 1 and the extra stylesheet `static/css/account.css` (plain CSS3, tokens from `app.css`).

## Routes

| Method and route | Access | What it does | Form |
| --- | --- | --- | --- |
| GET `/login` | public (logged-in users go to `/`) | Login page. Messages for `?error`, `?banned`, `?registered`, `?logout` | |
| POST `/login` | public, handled by Spring Security | Fields `email`, `password`, `remember-me` | 1 Log in |
| POST `/logout` | logged in | In the header on every page (step 1) | (header) |
| GET `/register` | public | Registration page | |
| POST `/register` | public | Validates, creates the account and an empty wallet, signs the user in, redirects to `/profile` | 2 Register |
| GET `/profile` | member | Own profile: avatar, city, member since, email, bio, wallet balance, quick links | |
| GET `/profile/edit` | member | Edit page | |
| POST `/profile/edit` | member | Username, city, bio (redirects to `/profile`) | 3 Edit details |
| POST `/profile/avatar` | member | Multipart image upload, old file deleted | 4 Upload photo |
| POST `/profile/avatar/remove` | member | Removes the photo (initials circle is shown again) | 5 Remove photo |
| GET `/profile/password` | member | Change password page | |
| POST `/profile/password` | member | Current, new and repeated password | 6 Change password |

Six forms are new in this step (register, login, edit details, upload photo, remove photo, change password).
The header adds the search and logout forms on every page.

## Classes

| Package | Class | Role |
| --- | --- | --- |
| domain | `User`, `Wallet` | Entities for `users` and `wallets` |
| repository | `UserRepository`, `WalletRepository` | Spring Data JPA |
| service | `UserService` | Registration, profile, avatar and password rules (transactions) |
| service | `AppUserDetails`, `AppUserDetailsService` | Spring Security principal and loader, login by e-mail |
| dto | `RegisterForm`, `ProfileForm`, `PasswordForm` | Form objects with Bean Validation |
| dto | `FieldsMatch`, `FieldsMatchValidator`, `FormText` | Cross-field "passwords match" check and input trimming |
| web | `AuthController`, `ProfileController` | Login page, registration (with automatic login), profile pages |
| config | `SecurityConfig` | Login failure handler (banned message), remember-me, as before CSRF and logout |

Templates: `register.html`, `login.html`, `profile/view.html`, `profile/edit.html`, `profile/password.html`,
`profile/fields.html` (field and avatar fragments). Assets: `static/css/account.css`, `static/js/account.js`
(Show/Hide password, live password rules, bio counter; the pages work without it).

## Rules

* E-mail is stored lower-case and is unique ignoring case; usernames are unique ignoring case.
* Username: 3 to 40 characters from letters, digits, dot, underscore, hyphen.
* Password: 8 to 72 characters with at least one letter and one digit (BCrypt, at most 72 bytes).
* Bio up to 500 characters, city up to 80.
* Registration creates the wallet with balance 0.00 in the same transaction.
* Banned accounts cannot log in (`?banned` message) and remember-me cookies of banned accounts are refused.
* Remember-me lasts 14 days. Settings (optional, defaults exist): `app.remember-me-key` (set a long random value
  in production) and `app.remember-me-days`.
* After a password change the remember-me cookies of other devices stop working (the cookie signature contains the hash).

## Manual test

1. `./mvnw spring-boot:run`, open <http://localhost:8080/register>.
2. Submit the empty form: native browser hints appear. Turn off HTML validation in dev tools or send a bad value
   (for example a username that exists, `ausra_k`) to see the server-side messages under the fields.
3. Register a new member. You land on `/profile`, signed in, with a green welcome message and a wallet of 0.00.
4. Log out (header), then log in at `/login` with the new e-mail in upper case: it still works. Try a wrong password
   (error message). Tick "Keep me logged in", close the browser, reopen: you are still signed in.
5. Demo accounts from the README work: `ausra@rehand.test` / `Member1234!` shows a wallet of 150.00.
6. `/profile/edit`: change the username to one used by another member (error), then to a free one (success).
   Upload a JPEG, PNG or WebP (shows as avatar); upload a `.txt` file renamed to `.png` (rejected); remove the photo.
7. `/profile/password`: wrong current password (error), too weak new password (error), mismatch (error), then a valid
   change. Log in again with the new password.
8. Ban test: in MySQL run `UPDATE users SET status = 'BANNED' WHERE username = 'mikel_b';` and try to log in as
   `mikel@rehand.test`: the login page shows the suspended message. Reset with `status = 'ACTIVE'`.
9. Open `/profile` while logged out: you are redirected to `/login`.

## Tests (no database, no Spring context)

`./mvnw test` runs `UserServiceTest` (registration, duplicates, wallet, hashing, profile, avatar, password),
`AppUserDetailsTest` (principal, authorities, banned flags, loader) and `AccountFormsValidationTest` (Bean Validation
of the three forms).
