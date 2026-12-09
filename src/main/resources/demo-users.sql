-- =====================================================================
-- Rehand demo accounts (idempotent: INSERT IGNORE with fixed ids 1 to 3)
-- =====================================================================
-- Loaded by config/DemoDataLoader.java BEFORE demo-listings.sql, and only when
-- app.load-demo-data=true (default and docker profiles). The prod profile never
-- loads it, so a production database has no account with a published password.
-- Run it by hand after schema.sql and data.sql:
--     mysql -u rehand -p rehand < src/main/resources/demo-users.sql
--
-- Demo accounts (plain passwords are listed in README.md only):
--   1  admin@rehand.test   admin     role ADMIN
--   2  ausra@rehand.test   ausra_k   role MEMBER
--   3  mikel@rehand.test   mikel_b   role MEMBER
--
-- Older databases got these rows from data.sql: INSERT IGNORE leaves them (and
-- any password changed since) untouched. demo-orders.sql re-dates the two
-- opening top-ups (ledger rows 1 and 2) and recomputes the balances of wallets 2 and 3.
-- Do not put a semicolon inside a text value: the script runner splits statements at semicolons.
-- =====================================================================

-- ---------------------------------------------------------------------
-- Users: one admin, two demo members (BCrypt cost 10)
-- ---------------------------------------------------------------------
INSERT IGNORE INTO users (id, email, username, password_hash, city, bio, role, status) VALUES
    (1, 'admin@rehand.test', 'admin',
        '$2b$10$7EyLv01dWTwZeaMMDfpVhuuq9oOMiUfacE0VuseKigd8PEssW/CNi',
        'Kaunas', 'Rehand administrator.', 'ADMIN', 'ACTIVE'),
    (2, 'ausra@rehand.test', 'ausra_k',
        '$2b$10$IJiwSgAD/4XtgNLNxeb.M.SPdya8B3sjcwR5QoQ5ILQIpMUfM7j16',
        'Kaunas', 'Selling things I no longer use. Quick replies.', 'MEMBER', 'ACTIVE'),
    (3, 'mikel@rehand.test', 'mikel_b',
        '$2b$10$IJiwSgAD/4XtgNLNxeb.M.SPdya8B3sjcwR5QoQ5ILQIpMUfM7j16',
        'Vilnius', 'Student, mostly books and bike parts.', 'MEMBER', 'ACTIVE');

-- ---------------------------------------------------------------------
-- Wallets: one per user (wallet id equals user id)
-- ---------------------------------------------------------------------
INSERT IGNORE INTO wallets (id, user_id, balance) VALUES
    (1, 1, 0.00),
    (2, 2, 150.00),
    (3, 3, 75.50);

-- Opening top-ups so every non-zero balance has a ledger entry
INSERT IGNORE INTO wallet_transactions (id, wallet_id, order_id, type, amount, balance_after) VALUES
    (1, 2, NULL, 'TOP_UP', 150.00, 150.00),
    (2, 3, NULL, 'TOP_UP',  75.50,  75.50);
