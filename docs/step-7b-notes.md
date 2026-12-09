# Step 7b notes: notifications, favorites, follows and saved searches

Members read their notifications (with an unread badge in the header), save listings as favorites, follow
sellers and save a search with its filters. When a listing is published, the seller's followers get a
"new listing" notification and owners of matching saved searches (alerts on) get a "saved search match".

## Routes

| Method and path | Purpose | Access |
|---|---|---|
| GET `/notifications?filter=all\|unread&page=` | Own notifications, newest first, 20 per page, unread ones highlighted | logged in |
| POST `/notifications/{id}/read` | Mark one as read, then open its link (or back to the list when it has none) | owner only (others get 404) |
| POST `/notifications/read-all` | Mark every unread notification as read (one UPDATE) | logged in |
| POST `/listings/{id}/favorite` | Toggle a favorite; `from=favorites` returns to the favorites page | logged in, not the seller, listing not hidden or deleted (removing is always allowed) |
| POST `/listings/{id}/favorite` with header `X-Requested-With: fetch` | Same toggle for `community.js`, answers JSON `{favorited, count, label}` | same |
| GET `/favorites?page=` | Saved listings as the card grid, 12 per page; sold ones keep a Sold badge, hidden and deleted ones are left out | logged in |
| POST `/users/{id}/follow` | Toggle follow; `from=following` returns to the following page | logged in, not yourself, not a banned member (unfollowing is always allowed) |
| GET `/following?page=` | Sellers you follow with their available item count, 20 per page | logged in |
| POST `/saved-searches` | Save the current browse filters (same parameter names as GET `/listings`) with a name and the alert switch | logged in, name 1 to 60 characters, at least one filter, at most 20 per member |
| GET `/saved-searches` | List with Run, alerts on/off and Delete | logged in |
| POST `/saved-searches/{id}/notify` | Switch alerts on or off (`notify=true\|false`) | owner only |
| POST `/saved-searches/{id}/delete` | Delete | owner only |

All routes are covered by `anyRequest().authenticated()` in SecurityConfig; nothing there changed. The plan's
favorite route `/favorites/{listingId}` became `/listings/{id}/favorite` and "mark read" became two routes.

## Forms added in this step (10 kinds of `<form>`)

1. Favorite toggle, `listings/detail.html` (plan row 15, fetch upgrade in `community.js`)
2. Remove from favorites, one per card on `favorites/list.html` (row 15)
3. Follow / Unfollow, `users/seller.html` (row 28)
4. Unfollow, one per row on `favorites/following.html` (row 28)
5. Save this search, `listings/search.html`: name, "tell me about new matches" checkbox, current filters as hidden fields (row 9)
6. Alerts on/off, one per row on `saved-searches/list.html`
7. Delete saved search, one per row, with a confirm step (row 10)
8. Open notification (marks it read), one per unread row on `notifications/list.html` (row 30)
9. Mark all as read (row 30)
10. Unread / All filter, GET form with auto-submit radios and an Apply button

## Rules

- Favorites: primary key (user, listing), so one per member and listing. Not on your own listing. Saving needs a
  listing in ACTIVE, RESERVED or SOLD.
- Follows: primary key (follower, followed) plus the database CHECK against self-follow; the entity constructor and
  the service refuse it too. Banned members cannot be followed.
- Saved searches map the browse filters to the `saved_searches` columns: `q` to keyword (cut to 120), the category
  slug to `category_id`, min and max price (negative values dropped, a reversed range swapped), the condition when
  exactly one is ticked, and city. Size, color, brand, several conditions and "include reserved and sold" have no
  column; the flash message after saving names what was not kept. Run rebuilds the URL with
  `ListingSearchCriteria.queryString`, the same code the browse page uses.
- Matching (`SavedSearch.matches`): ACTIVE listing, every keyword term (max three) in title, description or brand,
  the category or one of its sub-categories, price in range (inclusive), the condition, and the city contains the
  text (case-insensitive), the same rules as the browse search. Price and condition are filtered in SQL, the rest in
  memory. The seller's own searches and banned members are skipped.
- Alerts: `ListingService.create` calls `ListingAlerts.listingPublished` after saving (one setter-injected hook,
  so the existing unit tests that build ListingService by hand still work). Followers get SELLER_POSTED; then owners
  of matching searches get SEARCH_MATCH, at most one per member, and nobody gets both for the same listing.
  The notifications are written in the publishing transaction.
- Notification links are only followed when they are a path on this site (`NotificationRow.safeLink`), so a
  stored link can never redirect to another host.
- Header badges: `NavCountsAdvice` adds `navCounts` (unread notifications from `NotificationService.countUnread`,
  unread messages from `ChatService.countUnreadMessages`) for logged-in members, null for guests. Two COUNT queries;
  skipped for `/api/**` and fetch() requests. `.nav-count` is styled in app.css.

## Classes and files

- Domain: `Favorite`, `Follow` (composite keys as nested `Key` classes, `Persistable` so save() inserts directly),
  `SavedSearch` (with `matches` and `hasFilters`).
- Repositories: `FavoriteRepository`, `FollowRepository`, `SavedSearchRepository`, `NotificationQueryRepository`
  (read side and bulk "mark all read", kept apart from the shared `NotificationRepository`).
- Services: `FavoriteService`, `FollowService`, `SavedSearchService`, `NotificationQueryService`, `ListingAlerts`.
- Web: `NotificationController`, `FavoriteController`, `FollowController`, `SavedSearchController`, `NavCountsAdvice`.
- DTOs: `NavCounts`, `FavoriteState`, `FollowState`, `FollowedSeller`, `NotificationRow`, `SavedSearchRow`.
- Templates: `notifications/list.html`, `favorites/list.html`, `favorites/following.html`, `favorites/fragments.html`
  (tabs Favorites / Following / Saved searches), `saved-searches/list.html`.
- Static: `css/community.css`, `js/community.js`. Demo data: `demo-community.sql` (ids 9000 to 9099).
- Shared files changed with small edits: `listings/detail.html` (favorite form, count, script tag), `users/seller.html`
  (followers count, Follow form), `listings/search.html` (Save this search form), `ListingController` and
  `SellerController` (model attributes `favorite` and `follow`), `ListingService` (alert hook), `DemoDataLoader`,
  `app.css` (`.nav-count`), README (one bullet).
- Tests: `SavedSearchTest`, `FollowTest`, `NotificationRowTest`, `FavoriteServiceTest`, `FollowServiceTest`,
  `SavedSearchServiceTest`, `NotificationQueryServiceTest`, `NavCountsAdviceTest`.

## Demo data (`demo-community.sql`)

- mikel_b saved three of ausra_k's listings: 1000 puffer jacket, 1017 camera, 1015 table lamp (sold, shows the badge).
- ausra_k follows mikel_b.
- Saved searches: 9000 mikel "Headphones under 60 euros", 9001 ausra "Lamps and decor" (alerts on).
- Notifications 9000 to 9003: two SELLER_POSTED and two SEARCH_MATCH, read and unread.

## Manual test script

1. Log in as `ausra@rehand.test`. The header shows a badge next to Notifications. Open it: unread rows are tinted;
   "mikel_b listed Set of two oak chairs" is unread. Switch the filter to Unread, then back to All.
2. Click the unread row: it opens `/listings/1020` and the badge goes down by one. Back on Notifications,
   use "Mark all as read": the badge disappears.
3. Open `/users/3` (mikel_b): 1 follower and an Unfollow button. Unfollow, follow again; the count changes.
   Open `/following` from the seller page link on your own page, or directly: mikel_b is listed.
4. Log in as `mikel@rehand.test` in another browser and publish a listing in Home and garden, Decor and lighting,
   with "lamp" in the title and a price under 50. Back as ausra: one new SELLER_POSTED notification (not a second
   SEARCH_MATCH, because she follows mikel). Unfollow mikel and publish another lamp as mikel: now ausra gets
   "New match for Lamps and decor".
5. As mikel, open `/favorites`: three cards, the lamp with a Sold badge. Remove one. Open `/listings/1004` and press
   Save: with JavaScript the button turns to Saved and the count updates without a reload; with JavaScript off the
   page reloads with "Saved to your favorites". On one of your own listings there is no Save button.
6. As mikel, browse `/listings?q=bike&maxPrice=200`, save the search as "Cheap bikes" with alerts on. Open
   `/saved-searches`: Run opens the same results, "Turn alerts off" switches the label, Delete asks first.
   Try saving with an empty name (browser refuses) or without any filter (form is not shown).

## Verified here and not verified

- Compiled with `javac -Xlint:all` against hand-written API stubs (Maven Central is blocked): all new and changed
  main and test classes compile without warnings in project code. The unit tests could not be run.
- Templates validated with the Nu HTML checker after expanding fragments and stripping th:/sec: attributes:
  no errors on the new pages and the three changed pages. community.css and app.css pass the CSS checker.
- Not verified: Hibernate schema validation of the three new entities, the JPQL queries, the fetch() toggle in a
  browser and the demo SQL against MySQL (no database here).
