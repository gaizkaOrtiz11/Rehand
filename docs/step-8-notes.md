# Step 8 notes: reviews, reports and the admin panel

Buyer and seller rate each other after a COMPLETED order, members report listings and members, and an
administrator works through the report queue, manages users, listings and the category tree, and reads the
statistics. Plan rows: Leave review, Resolve report, Remove listing, Ban user, Manage users, Manage
categories, View statistics. "Remove listing" and "Ban user" extend "Resolve report": they are two of the
four outcomes on the report page, and they also exist on their own in the users and listings tables.

## Routes

| Method and path | Purpose | Access |
|---|---|---|
| POST `/orders/{id}/review` | Leave a review (rating 1 to 5, comment up to 500) | the buyer or the seller of a COMPLETED order, once each |
| GET `/users/{id}/reviews?page=` | Reviews a member received, newest first, 10 per page | logged in (see "Open points") |
| POST `/reports` | Report a listing (`listingId`) or a member (`userId`) with a reason and details | logged in |
| GET `/reports/mine?page=` | The reports you sent and their status | logged in |
| GET `/admin?period=7d\|30d\|365d\|all` | Dashboard: counters, orders per status (bar chart), completed volume, latest activity | ADMIN |
| GET `/admin/reports?status=OPEN\|DISMISSED\|ACTION_TAKEN\|all&page=` | Report queue (default OPEN, oldest first) | ADMIN |
| GET `/admin/reports/{id}` | Report with the target summary and the four outcomes | ADMIN |
| POST `/admin/reports/{id}/dismiss` | DISMISSED, nothing else changes | ADMIN |
| POST `/admin/reports/{id}/resolve` | ACTION_TAKEN (handled outside the app, for example a warning) | ADMIN |
| POST `/admin/reports/{id}/remove-listing` | ACTION_TAKEN + listing REMOVED + seller notified | ADMIN |
| POST `/admin/reports/{id}/ban` | ACTION_TAKEN + the member behind the target BANNED | ADMIN |
| GET `/admin/users?q=&status=&role=&page=` | Search by email or username, filter by status and role, 20 per page | ADMIN |
| POST `/admin/users/{id}/ban`, `/unban`, `/role` (role=ADMIN\|MEMBER) | Ban, unban, make admin, make member | ADMIN, never on yourself |
| GET `/admin/listings?q=&status=&page=` | Search by title or seller, filter by status | ADMIN |
| POST `/admin/listings/{id}/remove`, `/restore` | Remove (seller notified), restore a removed listing | ADMIN |
| GET `/admin/categories` | Tree table and the "new category" form | ADMIN |
| POST `/admin/categories` | Create | ADMIN |
| GET, POST `/admin/categories/{id}` | Edit page, save | ADMIN |
| POST `/admin/categories/{id}/delete` | Delete (only without listings and subcategories) | ADMIN |

`/admin/**` is limited to ROLE_ADMIN in SecurityConfig (unchanged). Every admin service method checks the role
again (`AdminService.requireAdmin`, AccessDeniedException gives a 403). All POSTs redirect (PRG) with a flash
message; the user and listing tables send a hidden `back` field so the redirect keeps search, filters and page
(only local `/admin...` paths are accepted, checked with `ReturnTo`). Destructive buttons carry `data-confirm`.

## Forms added in this step (21 `<form>` elements)

Member pages (shared files, small edits):

1. Leave a review, POST `/orders/{id}/review`, `orders/detail.html` (5 rating radios, comment) - plan row 27
2. Report this listing, POST `/reports`, `listings/detail.html`, inside a `<details>` (reason select, details) - row 29
3. Report this member, POST `/reports`, `users/seller.html`, inside a `<details>` - row 29

Admin pages (row 31 and 32):

4. Statistics period, GET `/admin` (select, submits on change, Apply button without JavaScript)
5. Report status filter, GET `/admin/reports`
6. to 9. Report outcomes: Dismiss, Resolve, Resolve and remove listing, Resolve and ban member
10. User search and filters, GET `/admin/users` (q, status, role)
11. to 14. Per user row: Ban, Unban, Make admin, Make member (only the ones that apply are shown)
15. Listing search and filter, GET `/admin/listings`
16. and 17. Per listing row: Remove, Restore
18. New category, POST `/admin/categories` (name, slug, parent, sort order)
19. Edit category, POST `/admin/categories/{id}`
20. and 21. Delete category (tree row and edit page)

## Rules

- Review: only when the order is COMPLETED (`Order.canBeReviewedBy`), only by its buyer or seller; the reviewee
  is always the other party (derived in `Review`, never taken from the form). One review per order and author:
  checked first, and the unique key `(order_id, reviewer_id)` decides a double click (`saveAndFlush`, then a
  friendly message). Rating 1 to 5 (Bean Validation and the entity), comment trimmed, up to 500 characters
  (the column allows 1000). The reviewee gets NEW_REVIEW with a link to their reviews page. Reviews cannot be
  edited or deleted.
- Order page: for the two parties of a COMPLETED order a "Reviews" panel shows the form, or
  "You reviewed: ★★★★☆" with the comment, and the review the other party left (or "has not reviewed you yet").
- Seller page: average with one decimal (`RatingSummary`, HALF_UP) and count in the header, the three latest
  reviews and a link to all of them. Banned members have no public page, so their reviews page is a 404 too.
- Report: any logged-in member, about a listing or a member, never their own listing or themselves, not a
  REMOVED listing or a banned member. Reason from `ReportReason`, details up to 500 characters. One OPEN report
  per reporter and target. A forged reason value gets "Choose a reason from the list."
- Handling: only OPEN reports, the report row is locked (`findByIdForUpdate`), so two admins cannot handle the
  same report. Remove listing goes through `ListingService.delete` (status REMOVED, open offers declined,
  sold and reserved listings refused) and sends LISTING_REMOVED to the seller. Ban targets the reported member
  or the seller of the reported listing and goes through `UserService.ban` (the hardening agent's session
  expiry runs there), then `ListingService.hideAllActiveOf` hides their ACTIVE listings and declines open
  offers on them (plan: "cannot log in, active listings hidden"). Removing or banning also resolves the other
  OPEN reports about the same target. Administrators cannot be banned (make them a member first).
- Users: no action on your own row. Unban does not unhide listings (the member does that, a hidden listing
  might have been hidden on purpose). A banned member cannot be made admin.
- Listings: Remove for ACTIVE and HIDDEN; Restore puts a REMOVED listing back to ACTIVE, refused while the
  seller is banned.
- Categories: name 1 to 80, slug optional (made from the name: accents dropped, `&` becomes "and", lower case,
  hyphens; `-2`, `-3` added when taken), pattern `^[a-z0-9]+(-[a-z0-9]+)*$`, unique; parent optional; sort
  order 0 to 9999. At most three levels (the parent select only offers levels 1 and 2, the service checks it
  and the height of a moved subtree). A category cannot move inside itself. A category that holds listings
  cannot get subcategories (listings live in leaf categories). Delete only without subcategories and without
  listings in any status, otherwise a clear error.
- Dashboard: members (and banned), active listings, open reports, orders placed in the period, completed
  volume (sum of `price` of orders COMPLETED in the period) and its average, orders per status as a pure
  HTML and CSS bar chart (width classes `bar--w0` to `bar--w100`, because CSP forbids style attributes),
  the five newest orders and members and the oldest open reports.

## Classes

- Domain: `Review` (TINYINT rating, rules in the constructor, `stars()`), `Report` (factories `aboutListing`,
  `aboutUser`, `dismiss`, `resolve`, `getTargetUser`).
- Repositories: `ReviewRepository`, `ReportRepository` (fetch joins, row lock), and read-only admin query
  interfaces `AdminUserRepository`, `AdminListingRepository`, `AdminOrderRepository` (separate Spring Data
  interfaces on the same entities, so the existing repositories stay untouched).
- Services: `ReviewService`, `ReportService`, `AdminService`. Added to shared services: `UserService.ban`,
  `unban`, `changeRole`; `ListingService.restore`, `hideAllActiveOf`. `CategoryService` is unchanged (category
  CRUD lives in `AdminService`, which needs the listing counts).
- Web: `ReviewController`, `ReportController`, `web/admin/AdminController` (dashboard, users, listings),
  `AdminReportController`, `AdminCategoryController`, `AdminModelAdvice` (open report count for the admin tabs),
  `AdminSupport`.
- DTOs: `ReviewForm`, `ReportForm`, `CategoryForm`, `ReviewPanel`, `RatingSummary`, `StatusBar`,
  `AdminCategoryRow`, `DashboardView`.
- Templates: `reviews/list.html`, `reports/mine.html`, `admin/dashboard.html`, `admin/reports.html`,
  `admin/report.html`, `admin/users.html`, `admin/listings.html`, `admin/categories.html`,
  `admin/category-edit.html`, `admin/fragments.html`; stylesheet `static/css/admin.css`.
- Shared edits: `orders/detail.html` (Reviews panel), `users/seller.html` (rating, latest reviews, report form),
  `listings/detail.html` (report form), `OrderController` / `SellerController` / `ListingController` (model
  attributes), `DemoDataLoader` (one script), README (one bullet).
- Tests: `ReviewTest`, `ReportTest`, `ModerationViewsTest`, `ReviewServiceTest`, `ReportServiceTest`,
  `AdminServiceTest`, `AdminSupportTest` (JUnit 5 and Mockito, no Spring context).

## Demo data (`demo-moderation.sql`, ids 9500 to 9599)

demo-orders.sql has a single COMPLETED order (5000), so the script adds two small completed sales (9500:
mikel sells a fantasy trilogy to ausra, 9501: ausra sells a lamp to mikel, 15.00 each) with their ledger rows.
They net to zero for both wallets, so the balances stay 8.00 and 67.50, and their times are taken from order
5000 (the 36 hours before it), so the ledger reads in order. Reviews: 5000 both ways (5 and 5), 9500 by ausra
(4), 9501 by mikel (5); mikel can still review 9500 and ausra 9501. Averages: mikel_b 4.5, ausra_k 5.0.
Reports: 9500 OPEN (ausra about mikel's laptop 1011), 9501 OPEN (mikel about ausra), 9502 ACTION_TAKEN
(the removed sneakers lot 9502, handled by admin). Notifications 9500 to 9502 match.

## Manual test script

1. Log in as `ausra@rehand.test` and open order 9501 (Orders, Sales: she sold the lamp to mikel_b).
   The Reviews panel shows the form and "mikel_b reviewed you: 5 stars". Submit without a rating: the browser
   asks for one (without JavaScript the server answers "Choose a rating from 1 to 5 stars."). Choose 4 stars and
   a comment: "You reviewed: ★★★★☆". Submit the same form again from the back button: "You have already
   reviewed this order."
2. Open `/users/3` (mikel_b): 4.5 from 2 reviews, three latest reviews, "Report this member". Open
   `/users/2/reviews` as anyone logged in: ausra_k's reviews, now 3 of them.
3. As ausra open `/listings/1003` (mikel's sneakers), "Report this listing", reason Spam, send: success flash.
   Send again: "You already reported this listing." Open "Your reports" (`/reports/mine`). On your own listing
   no report form is shown.
4. Log in as `admin@rehand.test`, click Admin. Check the counters and the bar chart; switch the period.
5. Reports tab (badge 3): open the report about listing 1003, "Resolve and remove listing", confirm. The
   listing is REMOVED, mikel has a LISTING_REMOVED notification. Open report 9501 and Dismiss it.
6. Users tab: search "mikel", Ban, confirm: flash says how many listings were hidden; mikel cannot log in.
   Unban. "Make admin" on ausra, then "Make member". Your own row shows "This is you".
7. Listings tab: filter Removed, Restore listing 1003. Filter Sold: no buttons ("Locked by an order or offer").
8. Categories tab: create "Winter coats" under "Clothing and shoes" with an empty slug: the address becomes
   `/categories/winter-coats`. Try a child under "Shoes" (it has listings): refused. Try a child under a
   third-level category: it is not offered. Edit "Winter coats", rename it, then Delete it. "Shoes" has no
   Delete button and its edit page explains why.
9. As a member open `/admin`: 403 page.

## Open points

- `GET /users/{id}/reviews` is not in SecurityConfig's public GET list, so guests are sent to the login page
  from the seller page's review link. Adding `"/users/{id:\\d+}/reviews"` to the permitAll GET matchers makes it
  public (SecurityConfig is owned by the hardening step, so it was not changed here).
- A role change takes effect at the member's next login unless the session expiry in `UserService.changeRole`
  (hardening step) logs them out.
- Not run against MySQL here (no Maven, no database in the build sandbox): the JPQL of the new repositories and
  `demo-moderation.sql` need one start with `docker compose up --build`.
