# Step 7a notes: buyer-seller chat

Members write to the seller of an item from the listing page, both sides continue in one thread per listing
and buyer, the header shows the number of unread messages, and an open thread picks up new messages every
8 seconds without a reload. Administrators can read any conversation (for reports) but not write in it.

## Routes

| Method and path | Purpose | Access |
|---|---|---|
| GET `/messages?show=all\|unread\|buying\|selling&page=` | Inbox, latest activity first, 15 per page | logged in |
| GET `/messages/{id}` | Thread: item card, bubbles with date dividers, reply form. Marks the other member's messages read | buyer, seller; admin read-only; others 404 |
| POST `/messages/{id}` | Reply (field `body`), then redirect to `/messages/{id}#composer` | buyer or seller, not banned |
| POST `/listings/{id}/messages` | First (or next) message from the listing page; creates the conversation if missing | logged in, not the owner; new conversations only while ACTIVE or RESERVED |
| GET `/orders/{id}/messages` | Redirects to the conversation of the order's listing and buyer, or shows a first-message page | buyer or seller of the order |
| POST `/orders/{id}/messages` | First message from an order page (either side may start) | buyer or seller of the order |
| GET `/api/messages/{id}/since?after={lastId}` | JSON `[{id, mine, body, sentAt}]` for the polling script; marks the fetched messages read | same as the thread page |

Everything is covered by `anyRequest().authenticated()`; SecurityConfig did not change. The API is a GET that
only reads and marks read, so it needs no CSRF token. The plan's row 26 named `POST /conversations/{id}/messages`;
the thread lives at `/messages/{id}` so that the header link, the inbox and the thread share one path.

## Forms added in this step (4 `<form>` elements)

1. Inbox filter, GET `/messages` (radio pills All, Unread, Buying, Selling; submits on change, Apply button without JS)
2. Reply in a thread, POST `/messages/{id}` (textarea `body`, required, maxlength 1000) - plan row 26
3. Message seller on the listing page, POST `/listings/{id}/messages` (inside a `<details>` "Message seller";
   once a conversation exists the page shows a "Continue conversation" link instead)
4. First message from an order, POST `/orders/{id}/messages` (`messages/new.html`)
Not a form: the order page got a "Message <counterpart>" link (GET) that leads to form 4 or to the thread.

## Rules

- One conversation per listing and buyer (`uk_conversations_listing_buyer`). Starting one locks the listing row
  first (`ListingRepository.findByIdForUpdate`, the same lock order as offers and orders), so a double submit
  cannot insert it twice.
- Body: trimmed, CR/LF normalised, at most one empty line in a row, 1 to 1000 characters (`Message.cleanBody`;
  the column is VARCHAR(2000)). Plain text only: rendered with `th:text` and `white-space: pre-line`, inserted
  by the script with `textContent`.
- Banned senders cannot send; a conversation with a banned member, or about a REMOVED listing, is closed
  (the thread shows why instead of the reply form).
- Opening a thread marks the other member's messages read (`read_at`) and closes that member's unread
  NEW_MESSAGE notifications for the conversation. A new message creates a NEW_MESSAGE notification
  (link `/messages/{id}`) only when the recipient has no unread one for that conversation yet: a burst of
  messages gives one notification.
- `ChatService.countUnreadMessages(userId)` is one COUNT query (messages not read, sent by the other member, in
  conversations where the user is buyer or seller). The header uses it through `navCounts.unreadMessages`.
- Admin view: bubbles show the sender name, seller on the right, buyer on the left; nothing is marked read.

## Classes

- `domain/Conversation`, `domain/Message` (maps `conversations` and `messages` exactly; `read_at` NULL = unread)
- `repository/ConversationRepository`, `repository/MessageRepository` (inbox = latest message per conversation,
  unread counts, thread, polling, bulk mark-read; two small queries on `Notification` for the anti-spam rule)
- `service/ChatService`
- `dto/MessageForm`, `InboxFilter`, `ConversationRow`, `ConversationView`, `ChatEntry`, `ChatStart`,
  `ChatMessageJson`, `ChatTime`
- `web/ChatController`, `web/ChatApiController`
- `templates/messages/inbox.html`, `thread.html`, `new.html`, `static/css/messages.css`, `static/js/messages.js`
- Shared edits: `listings/detail.html` (Message seller / Continue conversation, calls
  `@chatService.conversationIdFor` from the template), `orders/detail.html` (Message link),
  `DemoDataLoader` (runs `demo-chat.sql` last), README (one bullet).
- Tests: `domain/MessageTest`, `dto/ChatHelpersTest`, `service/ChatServiceTest`.

## Demo data (`demo-chat.sql`, ids 8000 to 8099)

- Conversation 8000: mikel_b asks ausra_k about the puffer jacket (listing 1000), messages 8000 to 8004; the
  last one is unread for ausra, with the matching unread notification 8000.
- Conversation 8001: ausra_k asks mikel_b about the city bike (listing 1006), messages 8005 to 8008, all read.

## Manual test script

1. Log in as `ausra@rehand.test`. The header shows Messages 1. Open Messages: two rows, the jacket row is
   bold with a badge "1" and "Selling to mikel_b"; the bike row says "Buying from mikel_b".
2. Filter Unread: only the jacket. Filter Buying: only the bike. Filter Selling: only the jacket.
3. Open the jacket conversation: item card with price and status, a "New messages" divider before mikel's
   last message, own bubbles on the right with "Seen". Back in the header the Messages count is gone, and the
   notification for it is read.
4. Reply with two lines of text and `<b>bold</b>`: the page reloads at the reply form, the text keeps its
   line break and the tags show as typed. Submit an empty reply (remove `required` in the dev tools): the
   flash says "Write a message first."
5. In a second browser log in as `mikel@rehand.test` and open the same conversation. Write a message: within
   8 seconds it appears in ausra's tab without a reload (switch to another tab and back: polling pauses while
   hidden and catches up on return). Send three messages quickly: ausra gets only one new notification.
6. As mikel open `/listings/1004` (ausra's daypack): "Message seller" opens a small form; send a question and
   the new thread opens. Back on the listing the button now reads "Continue conversation". On mikel's own
   listing (`/listings/1006`) there is no chat button.
7. As mikel open Orders, purchase 5002 (ausra's table lamp), and click "Message ausra_k": a first-message page (no conversation
   yet), send it, and the thread opens. Log in as ausra: the same order page links straight to that thread.
8. Register a fourth member and open `/messages/8001` and `/api/messages/8001/since?after=0`: both answer 404.
9. Log in as `admin@rehand.test` and open `/messages/8000`: blue admin note, sender names on the bubbles, no
   reply form; ausra's unread count does not change.
10. Disable JavaScript: every page above still works (filter Apply button, reply form, details element).
