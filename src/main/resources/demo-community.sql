-- =====================================================================
-- Rehand demo community data, step 7b (idempotent: INSERT IGNORE, fixed ids 9000 to 9099)
-- =====================================================================
-- Favorites, follows, saved searches and a few notifications between the demo members
-- ausra_k (user 2) and mikel_b (user 3). Runs after demo-listings.sql, demo-orders.sql and
-- demo-offers.sql (see config/DemoDataLoader.java) or by hand:
--     mysql -u rehand -p rehand < src/main/resources/demo-community.sql
--
--   favorites       mikel saved three of ausra's listings: 1000 puffer jacket, 1017 camera,
--                   1015 table lamp (SOLD by demo order 5002, so it shows the Sold badge)
--   follows         ausra follows mikel (favorites and follows have no id column)
--   saved searches  9000 mikel "Headphones under 60 euros" (Audio and headphones, max 60.00, alerts on)
--                   9001 ausra "Lamps and decor" (keyword lamp, Decor and lighting, max 50.00, alerts on)
--   notifications   9000 ausra SELLER_POSTED  1020 oak chairs       unread
--                   9001 ausra SEARCH_MATCH   1016 floor lamp       read
--                   9002 mikel SEARCH_MATCH   1009 studio headphones unread
--                   9003 ausra SELLER_POSTED  1008 headphones       read
-- Times are relative to the first run and never change afterwards.
-- Do not put a semicolon inside a text value: the script runner splits statements at semicolons.
-- =====================================================================

INSERT IGNORE INTO favorites (user_id, listing_id, created_at) VALUES
    (3, 1000, DATE_SUB(NOW(), INTERVAL 5 DAY)),
    (3, 1017, DATE_SUB(NOW(), INTERVAL 3 DAY)),
    (3, 1015, DATE_SUB(NOW(), INTERVAL 2 DAY));

INSERT IGNORE INTO follows (follower_id, followed_id, created_at) VALUES
    (2, 3, DATE_SUB(NOW(), INTERVAL 12 DAY));

INSERT IGNORE INTO saved_searches (id, user_id, name, keyword, category_id, min_price, max_price, item_condition, city, notify, created_at) VALUES
    (9000, 3, 'Headphones under 60 euros', NULL, 23, NULL, 60.00, NULL, NULL, TRUE, DATE_SUB(NOW(), INTERVAL 9 DAY)),
    (9001, 2, 'Lamps and decor', 'lamp', 33, NULL, 50.00, NULL, NULL, TRUE, DATE_SUB(NOW(), INTERVAL 11 DAY));

INSERT IGNORE INTO notifications (id, user_id, type, message, link_url, is_read, created_at) VALUES
    (9000, 2, 'SELLER_POSTED', 'mikel_b listed "Set of two oak chairs" for €60.00.', '/listings/1020', FALSE, DATE_SUB(NOW(), INTERVAL 2 HOUR)),
    (9001, 2, 'SEARCH_MATCH', 'New match for "Lamps and decor": "Floor lamp with warm light" for €35.00.', '/listings/1016', TRUE, DATE_SUB(NOW(), INTERVAL 4 DAY)),
    (9002, 3, 'SEARCH_MATCH', 'New match for "Headphones under 60 euros": "Studio headphones with case" for €48.00.', '/listings/1009', FALSE, DATE_SUB(NOW(), INTERVAL 5 HOUR)),
    (9003, 2, 'SELLER_POSTED', 'mikel_b listed "Over-ear wireless headphones" for €62.00.', '/listings/1008', TRUE, DATE_SUB(NOW(), INTERVAL 10 DAY));
