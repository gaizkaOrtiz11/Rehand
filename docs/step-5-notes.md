# Step 5 notes: orders

Buy now with the wallet, order tracking (PAID, SHIPPED, DELIVERED, COMPLETED or CANCELLED), and the
scheduled auto-complete of delivered orders.

## Routes

| Method and path | Purpose | Access |
|---|---|---|
| GET `/checkout/{listingId}` | Checkout page: item summary, shipping address form, wallet balance, top-up link when short | logged in, not the owner, listing ACTIVE |
| POST `/checkout/{listingId}` | Place the order and pay; redirects to `/orders/{id}` | same |
| GET `/orders?tab=purchases\|sales&status=&page=` | Purchases or sales, status filter, 10 per page | logged in |
| GET `/orders/{id}` | Order detail: timeline, item, address, tracking code, other party, actions | buyer, seller, admin (others get 404) |
| POST `/orders/{id}/ship` | Seller marks as shipped (tracking code 4 to 60 characters) | seller |
| POST `/orders/{id}/deliver` | Buyer confirms delivery | buyer |
| POST `/orders/{id}/complete` | Buyer clicks "All good": payment released to the seller | buyer |
| POST `/orders/{id}/cancel` | Cancel while PAID, optional reason (max 200) | buyer, seller, admin |

All routes are covered by `anyRequest().authenticated()` in SecurityConfig; nothing there changed.
Who may do what is checked again in `OrderService`.

## Forms added in this step (7)

1. Checkout, POST `/checkout/{listingId}` (name, street, city, postal code, hidden offer id) - plan row 19
2. Mark as shipped, POST `/orders/{id}/ship` (tracking code) - row 20
3. Confirm delivery, POST `/orders/{id}/deliver` - row 21
4. All good, release payment, POST `/orders/{id}/complete` - row 21
5. Cancel order, POST `/orders/{id}/cancel` (reason) - row 22
6. Order status filter, GET `/orders` (tab, status)
7. Buy now on the listing page, GET `/checkout/{id}` (a button in a form, so it works without JS)

## Rules

- Checkout: listing ACTIVE, buyer is not the seller, neither side banned. The listing row is locked
  (`ListingRepository.findByIdForUpdate`, SELECT ... FOR UPDATE), so two buyers who pay at the same moment
  cannot both get it. Order PAID, then `WalletService.pay`, then listing SOLD and an ITEM_SOLD notification
  to the seller, all in one transaction. A low balance rolls everything back; the page is shown again with
  the typed address and the message.
- Price: `OrderService.resolvePrice(listing, offerId)` is the extension point for step 6. It returns the
  listing price and refuses a non-empty offer id for now.
- Every state change loads the order with a row lock (`OrderRepository.findByIdForUpdate`) and calls the
  state method on `Order` (`ship`, `confirmDelivery`, `complete`, `cancel`), which throws
  `BusinessRuleException` on an illegal transition.
- Money (no escrow table): PAYMENT at checkout, SALE_CREDIT at COMPLETED (`releaseToSeller`), REFUND at
  CANCELLED (`refund`). The listing returns to ACTIVE on cancel.
- Notifications (rows only, the bell comes in step 7): ITEM_SOLD to the seller, ORDER_STATUS to the other
  party on every change (both parties when an admin cancels). The cancel reason only lives in that message.
- Auto-complete: `OrderScheduler` calls `OrderService.autoCompleteDelivered()` every
  `app.orders.auto-complete-check-ms` (default 300000), first run after
  `app.orders.auto-complete-initial-delay-ms` (default 60000). Orders DELIVERED more than
  `app.orders.auto-complete-hours` (default 48) ago are completed one by one, each in its own transaction, and
  the count is logged. All three properties have defaults in `@Value`, so no properties file changed.
- Listing deletion: a listing with an open or completed order is SOLD, and `Listing.markRemoved()` already
  refuses SOLD listings, so `ListingService` was not changed. A listing whose only order was cancelled is
  ACTIVE again and can be hidden or (soft) deleted as before.

## Classes

- `domain`: `Order` (entity, state machine; JPQL entity name `PurchaseOrder` because ORDER is a JPQL keyword,
  table `orders`), `ShippingAddress` (embeddable), `Notification` (entity);
  `Listing` gained `canBePurchasedBy(User)`, `markSold()`, `reopen()`.
- `repository`: `OrderRepository` (purchases and sales pages with join fetch, `findDetailById`,
  `findByIdForUpdate`, `findDeliveredBefore`, counts), `NotificationRepository`;
  `ListingRepository.findByIdForUpdate` added.
- `service`: `OrderService`, `NotificationService` (`notify`, `countUnread`), `OrderScheduler`.
- `config`: `SchedulingConfig` (`@EnableScheduling`); `DemoDataLoader` also runs `demo-orders.sql`.
- `dto`: `CheckoutForm`, `ShipForm`, `CancelForm`, `CheckoutView`, `OrderView` (detail page flags and timeline).
- `web`: `OrderController`.
- Templates `orders/checkout.html`, `orders/list.html`, `orders/detail.html`; stylesheet `static/css/orders.css`;
  the Buy now panel in `listings/detail.html`.
- Tests: `OrderTest`, `OrderServiceTest`, `CheckoutFormTest`.

## Demo data

`demo-orders.sql` (ids from 5000) adds one order per status between ausra_k (2) and mikel_b (3), the
matching ledger rows and five notifications. Listings 1015 and 1023 become SOLD (only while their order is
not cancelled). Final balances: ausra 8.00, mikel 67.50. The wallet balance is recomputed from the ledger
for wallets 2 and 3 on every start, which changes nothing once balance and ledger agree.

| Order | Item | Seller to buyer | Status |
|---|---|---|---|
| 5000 | Data structures textbook, 22.00 | mikel to ausra | COMPLETED |
| 5001 | Compact travel camera, 120.00 | mikel to ausra | SHIPPED |
| 5002 | Linen shade table lamp, 18.00 | ausra to mikel | DELIVERED 20 h ago |
| 5003 | Comic book bundle, 12.00 | ausra to mikel | PAID |
| 5004 | Calculus textbooks, 30.00 | ausra to mikel | CANCELLED (listing stays ACTIVE) |

## Manual test script

1. Log in as `mikel@rehand.test` / `Member1234!`. Open Orders: Purchases shows 5002, 5003, 5004.
   Open 5002 (DELIVERED): the note says when the payment is released automatically. Click
   "All good, release payment"; the order becomes COMPLETED.
2. Open `/listings/1010` (ausra's laptop, 520.00). Click Buy now. The wallet box says the balance is short
   and offers "Top up". Top up (wallet page), which brings you back to the checkout.
3. Buy a cheaper item of ausra, for example the dining chair (`/listings/1019`, 25.00). Leave the postal
   code empty and submit: the error shows and the other fields keep their values. Fill it in and pay.
   You land on the order page (PAID). The listing page now shows "This item has been sold".
4. Log out, log in as `ausra@rehand.test`. Orders, tab Sales: the new order is there. Open it, enter
   "ab" as tracking code: error. Enter `LP123456789LT` and mark as shipped.
5. Back as mikel: confirm delivery, then "All good". As ausra, the wallet history shows the SALE_CREDIT.
6. Cancel: as mikel buy another item, then cancel it with a reason. The money comes back (REFUND), the
   listing is for sale again, and ausra has a notification row with the reason.
7. Try `/orders/5001` as mikel (he is the seller, allowed) and as a third account (404). As `admin`, any
   order opens and a PAID order shows "Cancel this order".
8. Auto-complete: set `app.orders.auto-complete-hours=0` and `app.orders.auto-complete-check-ms=10000`,
   confirm a delivery, wait a few seconds: the log prints "Auto-complete: 1 of 1 delivered orders completed".

## Not verified

Maven Central is blocked here, so nothing was built or run with Maven. The main classes and the tests were
compiled with `javac` against hand-written API stubs (signatures only), the domain logic was exercised with a
small main program, and the templates passed the Nu HTML validator after stripping the Thymeleaf attributes
(orders.css passed the Nu CSS check). Hibernate schema validation of the new entities, the JPQL queries,
the row locks on MySQL and the real `WalletService` integration need a first real run.
