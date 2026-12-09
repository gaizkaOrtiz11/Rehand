-- =====================================================================
-- Rehand demo reviews and reports, step 8 (idempotent: INSERT IGNORE, fixed ids 9500 to 9599)
-- =====================================================================
-- Reviews need COMPLETED orders. demo-orders.sql has one (5000, mikel_b sold a textbook to ausra_k),
-- so this script adds two more small completed sales between the demo members, one in each direction
-- and for the same amount, so both wallet balances end where demo-orders.sql left them
-- (ausra 8.00, mikel 67.50). Their times are taken from order 5000 (they happen in the 36 hours before
-- it), so the ledger reads in order however long ago the demo data was first loaded.
-- Runs after demo-orders.sql (see config/DemoDataLoader.java) or by hand:
--     mysql -u rehand -p rehand < src/main/resources/demo-moderation.sql
--
--   listing 9500  Fantasy trilogy, hardcover        mikel  SOLD     (order 9500, buyer ausra, 15.00, COMPLETED)
--   listing 9501  Ceramic table lamp, sage green    ausra  SOLD     (order 9501, buyer mikel, 15.00, COMPLETED)
--   listing 9502  Designer sneakers wholesale lot   mikel  REMOVED  (taken down after report 9502)
--
--   review 9500  order 5000  ausra -> mikel  5      review 9501  order 5000  mikel -> ausra  5
--   review 9502  order 9500  ausra -> mikel  4      review 9503  order 9501  mikel -> ausra  5
--   Still open on purpose: mikel can review order 9500 and ausra can review order 9501.
--   Averages: mikel_b 4.5 from 2 reviews, ausra_k 5.0 from 2 reviews.
--
--   report 9500  OPEN          ausra about listing 1011 (mikel's student laptop), OTHER
--   report 9501  OPEN          mikel about member ausra_k, SPAM
--   report 9502  ACTION_TAKEN  ausra about listing 9502, PROHIBITED_ITEM, handled by admin
--
-- Do not put a semicolon inside a text value: the script runner splits statements at semicolons.
-- =====================================================================

-- ---------------------------------------------------------------------
-- Listings (times relative to order 5000)
-- ---------------------------------------------------------------------
INSERT IGNORE INTO listings
    (id, seller_id, category_id, title, description, price, item_condition, brand, size, color, city, status, view_count, created_at)
SELECT 9500, 3, 41, 'Fantasy trilogy, hardcover',
       'Three hardcover fantasy novels from the same series. Read once, dust jackets included.',
       15.00, 'VERY_GOOD', NULL, NULL, NULL, 'Vilnius', 'SOLD', 14, DATE_SUB(o.created_at, INTERVAL 5 DAY)
FROM orders o WHERE o.id = 5000;

INSERT IGNORE INTO listings
    (id, seller_id, category_id, title, description, price, item_condition, brand, size, color, city, status, view_count, created_at)
SELECT 9501, 2, 33, 'Ceramic table lamp, sage green',
       'Small ceramic lamp with a linen shade. Works with an E27 bulb. No chips or cracks.',
       15.00, 'GOOD', NULL, NULL, 'Green', 'Kaunas', 'SOLD', 19, DATE_SUB(o.created_at, INTERVAL 6 DAY)
FROM orders o WHERE o.id = 5000;

-- The reported listing does not depend on any order, so it is inserted even without demo-orders.sql.
INSERT IGNORE INTO listings
    (id, seller_id, category_id, title, description, price, item_condition, brand, size, color, city, status, view_count, created_at) VALUES
    (9502, 3, 13, 'Designer sneakers wholesale lot, 20 pairs',
       'Twenty pairs of designer sneakers at a fraction of the shop price. Message me for bulk deals.',
       9.00, 'NEW_WITH_TAGS', NULL, NULL, NULL, 'Vilnius', 'REMOVED', 7, DATE_SUB(NOW(), INTERVAL 4 DAY));

INSERT IGNORE INTO listing_photos (id, listing_id, file_path, position) VALUES
    (9500, 9500, 'demo/books-2.svg', 0),
    (9501, 9501, 'demo/lamp-2.svg', 0),
    (9502, 9502, 'demo/sneakers-2.svg', 0);

-- ---------------------------------------------------------------------
-- Two completed orders, 36 to 6 hours before order 5000
-- ---------------------------------------------------------------------
INSERT IGNORE INTO orders
    (id, listing_id, buyer_id, offer_id, price, ship_name, ship_street, ship_city, ship_postal_code,
     tracking_code, status, created_at, shipped_at, delivered_at, completed_at, cancelled_at)
SELECT 9500, 9500, 2, NULL, 15.00, 'Aušra Kazlauskienė', 'Laisvės al. 53-12', 'Kaunas', 'LT-44309',
       'LP004301177LT', 'COMPLETED', DATE_SUB(o.created_at, INTERVAL 36 HOUR), DATE_SUB(o.created_at, INTERVAL 34 HOUR),
       DATE_SUB(o.created_at, INTERVAL 22 HOUR), DATE_SUB(o.created_at, INTERVAL 21 HOUR), NULL
FROM orders o WHERE o.id = 5000;

INSERT IGNORE INTO orders
    (id, listing_id, buyer_id, offer_id, price, ship_name, ship_street, ship_city, ship_postal_code,
     tracking_code, status, created_at, shipped_at, delivered_at, completed_at, cancelled_at)
SELECT 9501, 9501, 3, NULL, 15.00, 'Mikel Bengoetxea', 'Gedimino pr. 9-4', 'Vilnius', 'LT-01103',
       'OMNIVA-CC93011845', 'COMPLETED', DATE_SUB(o.created_at, INTERVAL 33 HOUR), DATE_SUB(o.created_at, INTERVAL 30 HOUR),
       DATE_SUB(o.created_at, INTERVAL 10 HOUR), DATE_SUB(o.created_at, INTERVAL 8 HOUR), NULL
FROM orders o WHERE o.id = 5000;

-- Ledger, oldest first: ausra pays 15.00 (150.00 -> 135.00), mikel pays 15.00 (75.50 -> 60.50),
-- mikel is credited for 9500 (60.50 -> 75.50), ausra is credited for 9501 (135.00 -> 150.00).
-- Net zero for both wallets, so the balances recomputed by demo-orders.sql stay the same.
INSERT IGNORE INTO wallet_transactions (id, wallet_id, order_id, type, amount, balance_after, created_at)
SELECT 9500, 2, 9500, 'PAYMENT', 15.00, 135.00, DATE_SUB(o.created_at, INTERVAL 36 HOUR) FROM orders o WHERE o.id = 5000;
INSERT IGNORE INTO wallet_transactions (id, wallet_id, order_id, type, amount, balance_after, created_at)
SELECT 9501, 3, 9501, 'PAYMENT', 15.00, 60.50, DATE_SUB(o.created_at, INTERVAL 33 HOUR) FROM orders o WHERE o.id = 5000;
INSERT IGNORE INTO wallet_transactions (id, wallet_id, order_id, type, amount, balance_after, created_at)
SELECT 9502, 3, 9500, 'SALE_CREDIT', 15.00, 75.50, DATE_SUB(o.created_at, INTERVAL 21 HOUR) FROM orders o WHERE o.id = 5000;
INSERT IGNORE INTO wallet_transactions (id, wallet_id, order_id, type, amount, balance_after, created_at)
SELECT 9503, 2, 9501, 'SALE_CREDIT', 15.00, 150.00, DATE_SUB(o.created_at, INTERVAL 8 HOUR) FROM orders o WHERE o.id = 5000;

-- ---------------------------------------------------------------------
-- Reviews (only on COMPLETED orders, a few hours after completion)
-- ---------------------------------------------------------------------
INSERT IGNORE INTO reviews (id, order_id, reviewer_id, reviewee_id, rating, comment, created_at)
SELECT 9500, o.id, 2, 3, 5, 'Textbook arrived in perfect condition and very well packed. Thank you!',
       DATE_ADD(o.completed_at, INTERVAL 2 HOUR)
FROM orders o WHERE o.id = 5000 AND o.status = 'COMPLETED';

INSERT IGNORE INTO reviews (id, order_id, reviewer_id, reviewee_id, rating, comment, created_at)
SELECT 9501, o.id, 3, 2, 5, 'Paid straight away and confirmed the delivery quickly. Easy deal.',
       DATE_ADD(o.completed_at, INTERVAL 5 HOUR)
FROM orders o WHERE o.id = 5000 AND o.status = 'COMPLETED';

INSERT IGNORE INTO reviews (id, order_id, reviewer_id, reviewee_id, rating, comment, created_at)
SELECT 9502, o.id, 2, 3, 4, 'Books exactly as described. Shipping took a couple of days longer than promised.',
       DATE_ADD(o.completed_at, INTERVAL 1 HOUR)
FROM orders o WHERE o.id = 9500 AND o.status = 'COMPLETED';

INSERT IGNORE INTO reviews (id, order_id, reviewer_id, reviewee_id, rating, comment, created_at)
SELECT 9503, o.id, 3, 2, 5, 'Lovely lamp, same as in the photos, and a kind note in the parcel.',
       DATE_ADD(o.completed_at, INTERVAL 3 HOUR)
FROM orders o WHERE o.id = 9501 AND o.status = 'COMPLETED';

-- ---------------------------------------------------------------------
-- Reports: two open, one resolved (the removed sneakers lot)
-- ---------------------------------------------------------------------
INSERT IGNORE INTO reports
    (id, reporter_id, listing_id, reported_user_id, reason, details, status, handled_by, created_at, resolved_at) VALUES
    (9500, 2, 1011, NULL, 'OTHER',
        'The photos look like pictures from the manufacturer website, not the real laptop.',
        'OPEN', NULL, DATE_SUB(NOW(), INTERVAL 26 HOUR), NULL),
    (9501, 3, NULL, 2, 'SPAM',
        'Sent me the same message about her other listings three times in one day.',
        'OPEN', NULL, DATE_SUB(NOW(), INTERVAL 5 HOUR), NULL),
    (9502, 2, 9502, NULL, 'PROHIBITED_ITEM',
        'Twenty pairs of designer sneakers for 9 euros each look like counterfeits.',
        'ACTION_TAKEN', 1, DATE_SUB(NOW(), INTERVAL 3 DAY), DATE_SUB(NOW(), INTERVAL 2 DAY));

-- ---------------------------------------------------------------------
-- Notifications that the reviews and the removal would have sent
-- ---------------------------------------------------------------------
INSERT IGNORE INTO notifications (id, user_id, type, message, link_url, is_read, created_at)
SELECT 9500, 3, 'NEW_REVIEW', 'ausra_k rated you 5 stars for "Data structures and algorithms textbook".',
       '/users/3/reviews', TRUE, DATE_ADD(o.completed_at, INTERVAL 2 HOUR)
FROM orders o WHERE o.id = 5000;
INSERT IGNORE INTO notifications (id, user_id, type, message, link_url, is_read, created_at)
SELECT 9501, 2, 'NEW_REVIEW', 'mikel_b rated you 5 stars for "Data structures and algorithms textbook".',
       '/users/2/reviews', TRUE, DATE_ADD(o.completed_at, INTERVAL 5 HOUR)
FROM orders o WHERE o.id = 5000;
INSERT IGNORE INTO notifications (id, user_id, type, message, link_url, is_read, created_at) VALUES
    (9502, 3, 'LISTING_REMOVED',
        'An administrator removed your listing "Designer sneakers wholesale lot, 20 pairs" because it breaks the marketplace rules.',
        '/my/listings', FALSE, DATE_SUB(NOW(), INTERVAL 2 DAY));
