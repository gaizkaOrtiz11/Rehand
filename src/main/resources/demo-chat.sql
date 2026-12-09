-- =====================================================================
-- Rehand demo conversations (idempotent: INSERT IGNORE with fixed ids from 8000 to 8099)
-- =====================================================================
-- Two conversations between the demo members ausra_k (user 2) and mikel_b (user 3). Runs after
-- demo-users.sql, demo-listings.sql and demo-offers.sql (see config/DemoDataLoader.java) or by hand:
--     mysql -u rehand -p rehand < src/main/resources/demo-chat.sql
--
--   conversation  listing                          seller  buyer  messages
--   8000          1000 Quilted puffer jacket       ausra   mikel  8000-8004, the last one unread for ausra
--   8001          1006 City bike                   mikel   ausra  8005-8008, all read
--
-- Notification 8000 is the matching unread NEW_MESSAGE notification for ausra (one per conversation).
-- Times are relative to the first run (NOW() when the row is inserted) and never change afterwards.
-- The puffer jacket is listed three hours before the first run, so its messages are newer than that.
-- Do not put a semicolon inside a text value: the script runner splits statements at semicolons.
-- =====================================================================

INSERT IGNORE INTO conversations (id, listing_id, buyer_id, created_at) VALUES
    (8000, 1000, 3, DATE_SUB(NOW(), INTERVAL 170 MINUTE)),
    (8001, 1006, 2, DATE_SUB(NOW(), INTERVAL 75 HOUR));

INSERT IGNORE INTO messages (id, conversation_id, sender_id, body, sent_at, read_at) VALUES
    (8000, 8000, 3, 'Hi! Is the puffer jacket still available? Does it run true to size?',
        DATE_SUB(NOW(), INTERVAL 170 MINUTE), DATE_SUB(NOW(), INTERVAL 160 MINUTE)),
    (8001, 8000, 2, 'Hi Mikel, yes it is. It fits like a regular M. I am 178 cm and it was comfortable with a hoodie underneath.',
        DATE_SUB(NOW(), INTERVAL 158 MINUTE), DATE_SUB(NOW(), INTERVAL 140 MINUTE)),
    (8002, 8000, 3, 'Great. Any marks or wear on the cuffs or the collar?',
        DATE_SUB(NOW(), INTERVAL 138 MINUTE), DATE_SUB(NOW(), INTERVAL 120 MINUTE)),
    (8003, 8000, 2, 'None, both are clean.\nI can add a close-up photo of the cuffs tonight if that helps.',
        DATE_SUB(NOW(), INTERVAL 118 MINUTE), DATE_SUB(NOW(), INTERVAL 60 MINUTE)),
    (8004, 8000, 3, 'That would help, thanks. I also sent you an offer of 30 euros, let me know what you think.',
        DATE_SUB(NOW(), INTERVAL 25 MINUTE), NULL),
    (8005, 8001, 2, 'Hello! Does the lock come with both keys? And is the rack strong enough for a basket?',
        DATE_SUB(NOW(), INTERVAL 75 HOUR), DATE_SUB(NOW(), INTERVAL 74 HOUR)),
    (8006, 8001, 3, 'Hi Ausra. Yes, two keys. The rack takes up to 25 kg, I used it with a shopping basket every week.',
        DATE_SUB(NOW(), INTERVAL 73 HOUR), DATE_SUB(NOW(), INTERVAL 72 HOUR)),
    (8007, 8001, 2, 'Perfect. Could I try it in Vilnius on Saturday before deciding?',
        DATE_SUB(NOW(), INTERVAL 50 HOUR), DATE_SUB(NOW(), INTERVAL 49 HOUR)),
    (8008, 8001, 3, 'Sure, Saturday afternoon works for me.\nWrite here when you are close to the old town and I will bring it.',
        DATE_SUB(NOW(), INTERVAL 48 HOUR), DATE_SUB(NOW(), INTERVAL 30 HOUR));

INSERT IGNORE INTO notifications (id, user_id, type, message, link_url, is_read, created_at) VALUES
    (8000, 2, 'NEW_MESSAGE', 'mikel_b sent you a message about "Quilted puffer jacket, forest green": That would help, thanks. I also sent you an offer of 30 euros...',
        '/messages/8000', FALSE, DATE_SUB(NOW(), INTERVAL 25 MINUTE));
