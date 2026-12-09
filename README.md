# Rehand

Rehand is a second-hand marketplace in the style of Vinted and Wallapop, built as the course project for
**Interactive Web Technologies** at KTU. Members list items with photos, haggle through offers, chat with
sellers, pay with a simulated wallet and review each other after the sale. An admin moderates reports,
users and categories.

Stack: Java 21, Spring Boot 3.5, Thymeleaf (server-rendered HTML5), Spring Security, Spring Data JPA,
MySQL 8 (MariaDB works too), plain hand-written CSS3 and a few lines of JavaScript. Everything is served by
the application itself: there are no CDN links, external fonts or external scripts.

**Build status:** steps 1 to 6 are in place: the skeleton and database, accounts (registration, login, profile),
the catalog (browse, search, listing pages, publishing with photos, seller pages), the wallet (balance, simulated
top-up and withdrawal, filtered transaction history), orders (buy now with the wallet, purchases and sales,
ship, confirm delivery, release the payment, cancel with a refund, automatic completion 48 hours after delivery)
and offers (offer below the asking price, accept, decline, counter, withdraw, a negotiation page per offer chain,
checkout at the agreed price, automatic expiry). Chat, reviews and the admin area arrive in the following steps.
The 24 demo listings, five demo orders (`demo-orders.sql`, ids from 5000) and five demo offers
(`demo-offers.sql`, ids from 7000) are loaded at startup (set `APP_LOAD_DEMO_DATA=false` to start without them).
Security hardening (see `docs/hardening-notes.md`): no seeded accounts in production, login and sign-up brakes,
CSP and other security headers, sessions ended on password change, ban and role change, and "Delete account".

- Step 7a, chat: "Message seller" on a listing, inbox under Messages with an unread count, threads that refresh
  every 8 seconds, two demo conversations (`demo-chat.sql`, ids from 8000). Script: `docs/step-7a-notes.md`.
- Step 7b, community: notifications page with an unread badge, favorites, following sellers and saved searches
  with alerts for new matching listings (`demo-community.sql`, ids from 9000). Script: `docs/step-7b-notes.md`.
- Step 8, reviews, reports and admin: star reviews after a completed order (average on the seller page), "Report"
  on listings and members, and the admin area at `/admin` (statistics, report queue, users, listings, category tree)
  with demo reviews and reports (`demo-moderation.sql`, ids from 9500). Script: `docs/step-8-notes.md`.

Quick test of steps 4 and 5: log in as `mikel@rehand.test`, open Orders (purchases 5002 to 5004), open order 5002
and click "All good, release payment"; then buy the dining chair (`/listings/1019`), log in as `ausra@rehand.test`,
mark the sale as shipped under Orders, Sales, and follow the money under Wallet. The full scripts are in
`docs/step-4-notes.md` and `docs/step-5-notes.md`.

Quick test of step 6: log in as `ausra@rehand.test` and open Offers: mikel_b offered €30.00 for the puffer jacket
(Received) and countered €170.00 on the city bike (Sent). Then log in as `mikel@rehand.test`, offer €18.00 on
the daypack (`/listings/1004`), counter and accept as ausra and check out at the agreed price as mikel. The full
script is in `docs/step-6-notes.md`.

## Requirements

| Install path | You need |
| --- | --- |
| A. Local MySQL and Maven wrapper | JDK 21 and MySQL 8 (or XAMPP, whose MariaDB works) |
| B. Docker Compose | Docker Desktop (or Docker Engine with the compose plugin) |

Maven itself is not needed: the project contains the Maven wrapper (`mvnw`, `mvnw.cmd`). The first run
downloads Maven and the dependencies, so it needs an internet connection once.

## Install path A: local MySQL or XAMPP, then `./mvnw spring-boot:run`

1. Start MySQL (or start MySQL in the XAMPP control panel). It should listen on port 3306.
2. Create the database and a user. In the `mysql` client (or phpMyAdmin, tab SQL):

   ```sql
   CREATE DATABASE rehand CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
   CREATE USER 'rehand'@'localhost' IDENTIFIED BY 'rehand_dev';
   GRANT ALL PRIVILEGES ON rehand.* TO 'rehand'@'localhost';
   FLUSH PRIVILEGES;
   ```

   The defaults in `application.properties` match these values. To use other credentials, set the
   environment variables `DB_USERNAME` and `DB_PASSWORD` (or edit `src/main/resources/application.properties`).
3. Run the application from the project folder:

   ```
   ./mvnw spring-boot:run          # Linux and macOS
   mvnw.cmd spring-boot:run        # Windows
   ```

4. Open <http://localhost:8080>.

On every start the application runs `schema.sql` and `data.sql` itself. Both scripts are idempotent
(`CREATE TABLE IF NOT EXISTS`, `INSERT IGNORE`), so you do not have to import anything by hand.

## Install path B: Docker Compose

```
docker compose up --build
```

Then open <http://localhost:8080>. Compose starts a `mysql:8` container (data in the `db-data` volume), waits
until it is healthy, builds the application image from the `Dockerfile` and starts it with the `docker` profile.
Uploaded images live in the `uploads` volume. The database is also published on host port 3307 if you want to
look at it with a client. `docker compose down` stops everything, `docker compose down -v` also deletes the
database and the uploads.

### Browsing and editing the database

Compose also starts **Adminer**, a small web database client, at <http://localhost:8081>.
Log in with System `MySQL`, Server `db`, Username `rehand`, Password `rehand_dev`, Database `rehand`.
Click a table (for example `users`) to see its rows, edit a row, or run SQL from "SQL command".

From a terminal instead: `docker compose exec db mysql -u rehand -prehand_dev rehand`.
Any desktop client (MySQL Workbench, DBeaver, HeidiSQL) can connect to `localhost:3307` with the same user.

Seed and demo rows are inserted with `INSERT IGNORE`, so edits you make survive restarts.
Only `docker compose down -v` resets the database.

MySQL (3307) and Adminer (8081) are published on `127.0.0.1` only, so other devices on the same network
(for example campus Wi-Fi) cannot reach them. Never include Adminer in a public deployment.

## Demo accounts

| Role | Email | Username | Password |
| --- | --- | --- | --- |
| Admin | `admin@rehand.test` | `admin` | `Admin1234!` |
| Member | `ausra@rehand.test` | `ausra_k` | `Member1234!` |
| Member | `mikel@rehand.test` | `mikel_b` | `Member1234!` |

These accounts come from `demo-users.sql`, which is part of the demo data: it is loaded with the demo listings,
orders and offers (default and `docker` profiles, `APP_LOAD_DEMO_DATA=true`) and never in the `prod` profile, so a
production database contains no account with a published password. `data.sql` only creates the categories.
The two members start with wallet balances of 150.00 and 75.50 euros; after the demo orders are loaded they
have 8.00 (ausra_k) and 67.50 (mikel_b).

Without demo data, the first administrator is created from the environment: set `ADMIN_EMAIL` and
`ADMIN_PASSWORD` (8 to 72 characters with at least one letter and one digit) and start the application.
It creates the admin only while no active admin exists and never logs the password; remove `ADMIN_PASSWORD`
afterwards. A database created by an older version (when `data.sql` still held these accounts) keeps them: in
production the application logs a warning for every demo account that still has its published password.

## Running the SQL scripts by hand

Both files are plain MySQL 8 scripts in `src/main/resources/`. They are idempotent, so running them again is
harmless, but `schema.sql` must come before `data.sql` the first time.

```
mysql -u rehand -p rehand < src/main/resources/schema.sql
mysql -u rehand -p rehand < src/main/resources/data.sql
mysql -u rehand -p rehand < src/main/resources/demo-users.sql   # optional: the demo accounts
```

In phpMyAdmin: select the `rehand` database, open the Import tab and upload `schema.sql`, then `data.sql`.
To start again from an empty database: `DROP DATABASE rehand;`, create it again as shown above and restart the app.

## Configuration

Settings live in `src/main/resources/application.properties`; the `docker` and `prod` profiles read everything
from environment variables.

| Variable | Default (default profile) | Meaning |
| --- | --- | --- |
| `DB_URL` | `jdbc:mysql://localhost:3306/rehand?...` | JDBC URL |
| `DB_USERNAME` | `rehand` | Database user |
| `DB_PASSWORD` | `rehand_dev` | Database password |
| `UPLOAD_DIR` | `./uploads` | Folder for uploaded photos (served at `/uploads/**`) |
| `SERVER_PORT` | `8080` | HTTP port |
| `APP_REMEMBER_ME_KEY` | development key (prod: required) | Secret that signs "keep me logged in" cookies |
| `APP_LOAD_DEMO_DATA` | `true` (prod: always off) | Load the demo accounts, listings, orders and offers |
| `ADMIN_EMAIL` | empty | E-mail of the first administrator, created at start-up when no active admin exists |
| `ADMIN_PASSWORD` | empty | Its password (8 to 72 characters, a letter and a digit); remove it after the first start |

For production use `--spring.profiles.active=prod`; it has no defaults for the three database variables
or `APP_REMEMBER_ME_KEY`, so the application refuses to start without them, and it never loads demo data. Put Nginx in front for HTTPS and let it serve `/uploads/**`
straight from disk.

## Project structure

```
rehand/
  pom.xml                        Maven build (Spring Boot 3.5, Java 21)
  mvnw, mvnw.cmd, .mvn/          Maven wrapper
  Dockerfile, docker-compose.yml Install path B
  src/main/java/com/rehand/
    RehandApplication.java
    config/                      SecurityConfig, WebMvcConfig (serves /uploads), AppProperties
    domain/                      JPA entities (from step 2 on) and the 11 enums
    repository/                  Spring Data JPA interfaces
    service/                     Business rules and transactions
    web/                         Controllers
    dto/                         Form objects with Bean Validation
    exception/                   BusinessRuleException, NotFoundException, GlobalExceptionHandler
  src/main/resources/
    application.properties       Default settings (plus application-docker and application-prod)
    schema.sql, data.sql         The 16 tables and the category tree
    demo-*.sql                   Demo accounts (demo-users.sql runs first), listings, orders, offers
    messages.properties          Display labels for enum values
    static/css/app.css           The whole design system (plain CSS3)
    static/js/app.js             Progressive enhancement only
    static/img/                  Logo mark, placeholder photo, hero artwork (SVG)
    templates/                   Thymeleaf pages
      fragments/layout.html      head, header, flash, footer
      fragments/forms.html       Reusable form fields with validation errors
      fragments/listing-card.html
      error/                     404, 403, 500 pages
  src/test/java/                 Plain JUnit test for the SQL schema
```

## Conventions for pages

* Every page is a complete HTML5 document that pulls in `head`, `header`, `flash` and `footer` from
  `fragments/layout.html` (usage is documented at the top of that file).
* Every user action is a real `<form>`. POST forms use `th:action` so Spring Security adds the CSRF token.
  JavaScript is only an enhancement; pages work without it.
* The stylesheet uses design tokens (CSS custom properties) at the top of `app.css`: one accent colour, a
  neutral scale, one spacing scale, and three corner radii (controls, cards, pills).
* Validate the rendered pages with the W3C checker: open a page in the browser, copy the page source and paste it
  into <https://validator.w3.org/#validate_by_input>. The W3C checker cannot reach `localhost`. For the
  stylesheet use <https://jigsaw.w3.org/css-validator/> and upload `static/css/app.css`.

## Tests

```
./mvnw test
```

`SchemaScriptTest` is a plain JUnit test (no database needed): it checks that `schema.sql` creates all
16 tables and that its CHECK constraints list every enum constant. The domain classes (for example `OfferTest`,
`OrderTest`) and the services (`OfferServiceTest`, `OrderServiceTest` and others) are tested with JUnit 5 and
Mockito, without a Spring context or a database.

## Notes for entity authors

The database is the source of truth and Hibernate only validates it (`ddl-auto=validate`).

* Enum columns are `VARCHAR` with a CHECK constraint. Map them with `@Enumerated(EnumType.STRING)` and
  `@JdbcTypeCode(SqlTypes.VARCHAR)`.
* `listing_photos.position` and `reviews.rating` are `TINYINT`: map with `@JdbcTypeCode(SqlTypes.TINYINT)`.
* The `condition` field of `Listing` is stored in column `item_condition` (CONDITION is reserved in MySQL).
* MySQL does not allow a CHECK on a column that has an `ON DELETE CASCADE` or `SET NULL` foreign key, so
  `follows` and `reports` use plain RESTRICT keys. Delete a user's follows before deleting the user.
