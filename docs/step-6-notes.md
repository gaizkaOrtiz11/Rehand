# Step 6 notes: offers and counter-offers

Buyers offer below the asking price, the other side accepts, declines or counters, an accepted offer reserves
the item for 24 hours and unlocks checkout at the agreed price, and a scheduled job expires stale offers.

## Routes

| Method and path | Purpose | Access |
|---|---|---|
| POST `/listings/{id}/offers` | Make an offer (amount); redirects to the negotiation page | logged in, not the owner, listing ACTIVE |
| GET `/offers?tab=received\|sent&status=open\|accepted\|closed\|all&page=` | Negotiations on your items or the ones you started, 12 per page | logged in |
| GET `/offers/{id}` | Negotiation page: whole chain as a timeline, actions for the current user | buyer, seller, admin (others get 404) |
| POST `/offers/{id}/accept` | Accept the latest offer | the party who must answer |
| POST `/offers/{id}/reject` | Decline it | the party who must answer |
| POST `/offers/{id}/counter` | Counter with another amount (creates a new offer) | the party who must answer |
| POST `/offers/{id}/withdraw` | Take back your own unanswered offer | the party who made it |
| GET `/checkout/{listingId}?offer={offerId}` | Checkout at the agreed price (existing route, new parameter) | the buyer of the accepted offer |

All routes are covered by `anyRequest().authenticated()` in SecurityConfig; nothing there changed.
Who may do what is checked again in `OfferService`. The plan listed one route `/offers/{id}/respond`;
accept, decline and counter got one route each instead, so every button is its own small form.

## Forms added in this step (12 `<form>` elements)

Listing page (`listings/detail.html`), shown depending on the viewer and the state:

1. Make an offer, POST `/listings/{id}/offers` (amount, min 0.01, max asking price minus 0.01, step 0.01) - plan row 16
2. Accept the seller's counter, POST `/offers/{id}/accept` - row 17
3. Decline the seller's counter, POST `/offers/{id}/reject` - row 17
4. Counter again, POST `/offers/{id}/counter` (amount) - row 17
5. Withdraw your offer, POST `/offers/{id}/withdraw` - row 18
6. Check out at the agreed price, GET `/checkout/{id}` (hidden `offer`)

Negotiation page (`offers/detail.html`): 7 Accept, 8 Decline, 9 Counter (amount), 10 Withdraw,
11 Check out at the agreed price. Offers list (`offers/list.html`): 12 status filter, GET `/offers`
(tab, status radio pills, submits on change, Apply button without JavaScript).

The checkout form (row 19) now carries the accepted offer id in its hidden `offerId` field.

## Rules

- Make offer: listing ACTIVE, not your own, buyer and seller not banned, amount above 0, below the asking
  price, at most two decimals. At most one open negotiation per buyer and listing; "open" means a PENDING
  offer that has not expired, or an ACCEPTED offer that has not expired and was not checked out yet.
  The listing row is locked, so a double submit cannot create two offers. The offer can be answered for
  48 hours; the seller gets OFFER_RECEIVED.
- Respond: only the party who must answer (`Offer.responder()`: the seller for a buyer offer, the buyer for a
  seller counter), only while PENDING and not expired. Decline closes the negotiation (OFFER_ANSWERED to the
  maker). Counter: amount above 0, below the asking price, different from the current amount; the old offer
  becomes COUNTERED and a new PENDING offer from the other party points at it (`parent_offer_id`), with
  48 hours to answer (OFFER_RECEIVED to the other party). Counters can go back and forth any number of times.
- Accept: locks the listing row, then the offer row. The listing must be ACTIVE and becomes RESERVED, the
  offer gets `expires_at = now + 24 h` (the checkout deadline), every other PENDING offer on the listing is
  declined (locked first) and those buyers are told. The other party gets OFFER_ANSWERED.
- Withdraw: only the party who made the offer, only while PENDING.
- Checkout with an offer: `OfferService.requireCheckoutOffer` checks that the offer exists, belongs to this
  buyer and listing, is ACCEPTED, not expired and not used for an order (`orders.offer_id` is UNIQUE; checked
  with `OrderRepository.existsByOfferId`). The price is the offer amount. `Listing.canBePurchasedBy(buyer,
  holdsReservation)` allows a RESERVED listing only when the service passes true, which it does only for that
  validated offer. Buy now on a RESERVED listing is refused for everyone.
- Sale: when any order makes the listing SOLD, every PENDING offer on it is declined and those buyers are told.
  A cancelled order puts the listing back on sale (step 5); the spent accepted offer stays ACCEPTED and cannot
  be used again because it already has an order. The buyer may make a new offer.
- Hide or delete a listing: open offers are declined. A RESERVED listing can be neither hidden nor deleted
  (already enforced by `Listing.hide()` and `Listing.markRemoved()`). Both actions now lock the listing row first.
- Locks: listing row before offer row everywhere (make, accept, counter, scheduler, checkout), so two
  transactions never wait for each other in opposite order (counter inserts an offer, and that foreign key
  check needs the listing row, so it locks the listing first too). Reject and withdraw lock only the offer
  row and re-check the status under the lock.
- Scheduler: `OfferService.scheduledExpiry()` runs every `app.offers.expiry-check-ms` (default 300000), the
  first time after `app.offers.expiry-initial-delay-ms` (default 90000); both have defaults in `@Value`
  placeholders, so no properties file changed. Each offer is handled in its own transaction: PENDING past its
  deadline becomes EXPIRED (buyer told); ACCEPTED past its deadline without an order becomes EXPIRED and the
  listing goes from RESERVED back to ACTIVE (buyer and seller told). The log prints
  "Offer expiry: N pending and M accepted offers expired (K candidates)". Pages show an offer past its deadline
  as Expired even before the job has run, and no action is offered on it.
- Notification types used: OFFER_RECEIVED (new offer, counter) and OFFER_ANSWERED (accepted, declined,
  withdrawn, closed because of a sale or another acceptance, expired). The bell arrives in step 7.

## Classes

- `domain`: `Offer` (entity, state machine `accept`, `reject`, `counter`, `withdraw`, `expire`, `isExpired`,
  `responder`); `Listing` gained `canBePurchasedBy(User, boolean)`, `reserve()`, `releaseReservation()`.
- `repository`: `OfferRepository` (locking finder, list pages of the latest offer of each chain, chain loading,
  expiry candidates); `OrderRepository` gained `existsByOfferId`, `findUsedOfferIds`, `findIdByOfferId`.
- `service`: `OfferService` (rules, scheduler, read models); `OrderService` uses it for the offer price and to
  decline open offers on a sale; `ListingService` uses it on hide and delete.
- `dto`: `OfferForm`, `OfferFilter`, `OfferPanel` (listing page), `OfferRow` (list), `NegotiationView`
  (negotiation page), `TimeLeft`; `CheckoutView` gained the offer id, asking price and saving.
- `web`: `OfferController`; `ListingController` adds `offerPanel` to the listing page; `OrderController`
  accepts `?offer=` on the checkout page.
- Templates `offers/list.html`, `offers/detail.html`; offer panel in `listings/detail.html`; agreed price in
  `orders/checkout.html`; "Offers" link in the header (`fragments/layout.html`).
- CSS: `static/css/offers.css` (offer pages); the listing-page panel is in `catalog.css` and the agreed-price
  lines in `orders.css`, because those pages load those files. The offer status badge colours already existed
  in `app.css` (`badge--pending`, `badge--accepted`, `badge--countered`, `badge--rejected`, `badge--expired`,
  `badge--withdrawn`).
- Tests: `OfferTest`, `OfferServiceTest`; `OrderServiceTest` (offer price: valid, expired, wrong buyer, already
  ordered, pending, reserved listing without the offer, other offers declined on a sale); `ListingServiceTest`
  (offers declined on hide and delete).

## Demo data

`demo-offers.sql` (ids from 7000, run after `demo-orders.sql`) and five OFFER_* notifications.

| Offer | Item (asking) | Buyer | Made by | Amount | Status |
|---|---|---|---|---|---|
| 7000 | Quilted puffer jacket, ausra (38.00) | mikel | buyer | 30.00 | PENDING, ausra must answer |
| 7001 | City bike, mikel (185.00) | ausra | buyer | 150.00 | COUNTERED |
| 7002 | City bike, counter of 7001 | ausra | seller | 170.00 | PENDING, ausra must answer |
| 7003 | 13 inch laptop, ausra (520.00) | mikel | buyer | 400.00 | REJECTED |
| 7004 | Over-ear headphones, mikel (62.00) | ausra | buyer | 45.00 | EXPIRED |

There is no ACCEPTED demo offer: it would need a RESERVED listing and would expire a day later. The two
PENDING offers get `expires_at = first start + 40 h`; after that the scheduler expires them (with
`docker compose down -v` the demo starts fresh).

## Manual test script

1. Log in as `ausra@rehand.test` / `Member1234!`. The header has a new "Offers" link. Received shows offer
   7000 (mikel_b, €30.00, "Your turn"); Sent shows the bike negotiation (mikel_b countered €170.00).
   Try the filter pills Open, Accepted, Closed, All.
2. Open `/listings/1000` as ausra: a "1 open offer" link leads to the Received tab.
3. Log out, log in as `mikel@rehand.test`. Open the daypack (`/listings/1004`, 24.00). Next to Buy now there
   is "Make an offer". Enter 24 and send: refused (must be below the asking price). Enter 18.00: you land on the
   negotiation page, "Waiting for ausra_k to answer". Back on the listing page a card shows your pending offer
   with Withdraw. Try another offer from the same page: the form is gone; posting again is refused.
4. Log in as ausra, Offers, Received, open the daypack negotiation. Enter 18.00 in "Counter": refused (same
   amount). Counter with 21.00. The timeline now shows both entries; the first one is Countered.
5. Log in as mikel. The listing page shows "The seller countered" with Accept, Decline and Counter. Click
   Accept (or accept on the negotiation page). The listing is now RESERVED and the card says
   "Check out at €21.00" with the deadline.
6. Click "Check out at €21.00": the checkout shows the asking price crossed out and the agreed price, the total
   and Pay button say €21.00. Pay. The order shows €21.00, the listing is SOLD, and the negotiation page links
   to the order. Opening `/checkout/1004?offer=<id>` again is refused (already used).
7. Other buyer: as ausra make an offer on mikel's floor lamp (`/listings/1016`), as mikel accept it. Log in as
   `admin`: `/offers/<id>` opens read only; any third member gets a 404. Buy now on the reserved lamp is refused.
8. Expiry: start with `app.offers.expiry-check-ms=10000` and `app.offers.expiry-initial-delay-ms=5000`, then in
   Adminer run `UPDATE offers SET expires_at = NOW() - INTERVAL 1 MINUTE WHERE id = <accepted id>`. Within ten
   seconds the log prints "Offer expiry: 0 pending and 1 accepted offers expired", the offer is Expired and
   the listing is for sale again. The same works for a PENDING offer (for example 7000).
9. Hide a listing with a pending offer (as ausra, `/listings/1000`, "Hide listing"): offer 7000 becomes
   Declined and mikel has a notification row explaining why.

## Verification and what is not verified

Maven Central is blocked here, so nothing was built or run with Maven, Spring or a database. Main and test
classes were compiled with `javac` against hand-written API stubs (signatures only). The domain logic and the
service flows (make, second offer refused, counter, accept with reserve and closing of the other offer,
negotiation chain, checkout view and order at the agreed price, reuse refused, scheduler expiry of pending and
accepted offers with reopening, withdraw) were exercised with a small main program that uses hand-written fakes
for the repositories. The templates passed the Nu HTML validator after expanding the fragments and stripping the
Thymeleaf attributes, and `offers.css`, `catalog.css` and `orders.css` passed the Nu CSS check.
Not verified: Hibernate schema validation of `Offer`, the JPQL queries (`not exists` subqueries, the
`PurchaseOrder` subquery in `findExpiredIds`), the row locks on MySQL, the JUnit and Mockito tests themselves
(they compile but were not run), the demo SQL on a real MySQL, and Thymeleaf rendering with real data.
