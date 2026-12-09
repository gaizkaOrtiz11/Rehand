# Step 3 notes: catalog and search

## Routes

| Method and path | Purpose | Access |
|---|---|---|
| GET `/listings` | Search with filters, sort, pagination (12 per page) | public |
| GET `/listings/{id}` | Listing detail, gallery, seller card, related items | public (hidden items: owner or admin only) |
| GET, POST `/listings/new` | Create a listing (multipart, 1 to 8 photos) | logged in |
| GET, POST `/listings/{id}/edit` | Edit a listing, add photos | owner or admin |
| POST `/listings/{id}/status` | Hide or unhide (ACTIVE and HIDDEN only) | owner or admin |
| POST `/listings/{id}/delete` | Soft delete (status REMOVED) | owner or admin |
| POST `/listings/{id}/photos/{photoId}/cover` | Make a photo the cover | owner or admin |
| POST `/listings/{id}/photos/{photoId}/delete` | Remove a photo (at least one must remain) | owner or admin |
| GET `/categories`, `/categories/{slug}` | Redirect to `/listings` and `/listings?category={slug}` | public |
| GET `/users/{id}` | Public seller page | public |
| GET `/my/listings` | Own listings with status tabs | logged in |
| GET `/api/search/suggest?q=` | JSON suggestions, `[{id, title}]`, at most 6 | public |

Security rules for these paths live in SecurityConfig, which this step did not edit.

## Search parameters

`q`, `category` (slug), `minPrice`, `maxPrice`, `condition` (repeatable), `city`, `size` (item size, not page size), `color`, `brand`, `includeUnavailable` (also show reserved and sold), `sort`, `page` (1-based).

- Free text is split into at most 3 terms. Each term must match the title, description or brand.
- Reversed price bounds are swapped.
- An unknown category slug returns 404.
- Selecting a parent category includes all of its children.

## Data and behaviour

- Listing statuses: ACTIVE, RESERVED, SOLD, HIDDEN, REMOVED. Search shows ACTIVE by default.
- RESERVED, SOLD and REMOVED listings cannot be edited or deleted by the owner.
- The view counter is an atomic UPDATE and does not count the owner.
- Photos are stored under the upload directory and served from `/uploads/`. Demo photos use the path form `demo/x.svg` and are served from `/img/demo/`.
- Category must be a leaf category when a listing is published.
- The city field is prefilled from the logged in user.

## Demo data

`src/main/resources/demo-listings.sql` has 24 listings (ids 1000 to 1023, sellers 2 and 3) and 37 photos. It uses `INSERT IGNORE`, so it can run repeatedly. It expects the seed users and categories from `data.sql`.

Load it by starting with `app.load-demo-data=true` (or env `APP_LOAD_DEMO_DATA=true`). `DemoDataLoader` then runs the script at startup. Alternative: `spring.sql.init.data-locations=classpath:data.sql,classpath:demo-listings.sql`.

Text values in the script must not contain semicolons, because the loader splits statements on them.

## Not verified

Maven was blocked, so nothing was compiled or run by Maven. Main code was type-checked against API stubs, the tests were reviewed by eye, and the templates were checked with the W3C HTML validator after stripping Thymeleaf attributes. The JPQL search query and the schema validation need a first real run.
