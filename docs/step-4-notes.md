# Step 4 notes: wallet

Balance, simulated top-up and withdrawal, and the transaction ledger. The order agent (step 5) calls
`WalletService.pay`, `releaseToSeller` and `refund` from inside its own transactions.

## Routes

| Method and route | Access | What it does | Form |
| --- | --- | --- | --- |
| GET `/wallet` | member | Balance, money in and out this month (with totals per type), filtered history, 12 rows per page | 1 History filter (GET: `type`, `from`, `to`) |
| GET `/wallet/top-up` | member | Top-up page. Optional `?amount=` (prefill, rounded up to cents, kept within 5 to 1000) and `?returnTo=` | |
| POST `/wallet/top-up` | member | Amount (chips 10/25/50/100 or a typed amount, 5.00 to 1000.00) and simulated card. Redirects to `returnTo` when it is a safe local path, otherwise `/wallet` | 2 Top up |
| GET `/wallet/withdraw` | member | Withdraw page | |
| POST `/wallet/withdraw` | member | Amount (1.00 up to the balance), account holder, IBAN. Redirects to `/wallet` | 3 Withdraw |

Three new forms (two POST with CSRF via `th:action`, one GET). The header now also links to `/wallet` and
`/orders` for logged-in members (the orders page comes from step 5). The profile wallet card links to the wallet
page and to the top-up page.

## Rules

* Money flow without an escrow table: `pay` debits the buyer (PAYMENT), the money then lives on `orders.price`;
  `releaseToSeller` credits the seller (SALE_CREDIT) at COMPLETED; `refund` credits the buyer (REFUND) at CANCELLED.
  Top-ups (TOP_UP) and withdrawals (WITHDRAWAL) have no order.
* Every change writes one `wallet_transactions` row with the amount (always positive) and the balance after it.
  `Wallet.debit` and `Wallet.credit` change the balance and return the row, so the two cannot drift apart.
* Each `WalletService` method locks one wallet with `SELECT ... FOR UPDATE` (`findByUserIdForUpdate`) and joins
  the caller's transaction (propagation REQUIRED). Locking only one wallet per call rules out deadlocks.
* A debit larger than the balance throws `BusinessRuleException("Your wallet balance is too low.")`, which rolls back
  the whole order transaction. The database also has `CHECK balance >= 0`.
* A user without a wallet row (should not happen) gets one with 0.00 the first time money moves.
* Card and bank details are simulated: validated, then discarded. They are never stored or logged, the forms'
  `toString()` hides them, and after a validation error the card number and security code are not sent back to the page.
* Card number: 13 to 19 digits, spaces allowed, Luhn check. Expiry: MM/YY, not before the current month and at most
  20 years ahead. Security code: 3 or 4 digits. IBAN: country code, 2 check digits, up to 30 letters or digits
  (spaces allowed), mod-97 checksum. Country-specific IBAN lengths are not checked.
* `returnTo` is accepted only when it starts with one `/` (not `//`) and has no backslash, whitespace, control
  characters or braces (`ReturnTo`). Anything else is dropped and the user lands on `/wallet`.
* A typed top-up amount wins over the selected chip, so the page works without JavaScript. With JavaScript
  (`static/js/wallet.js`) typing selects "Other" and picking a chip clears the typed amount.

## Classes

| Package | Class | Role |
| --- | --- | --- |
| domain | `Wallet` (extended), `WalletTransaction` | `hasFunds`, `debit`, `credit`; ledger entity with `getOrderId()` |
| repository | `WalletRepository` (extended), `WalletTransactionRepository` | Locking finder; history via `JpaSpecificationExecutor`, monthly totals per type |
| service | `WalletService` | `pay`, `releaseToSeller`, `refund`, `topUp`, `withdraw`, `balanceOf`, `history`, `monthSummary` |
| dto | `TopUpForm`, `WithdrawForm`, `WalletHistoryFilter`, `WalletSummary` | Forms, filter, summary |
| dto | `PaymentChecks`, `CardNumber`, `CardExpiry`, `Iban` (+ validators), `ReturnTo` | Luhn, expiry, IBAN, safe redirect |
| web | `WalletController` | The five routes, PRG with `flashSuccess`, readable messages for non-numeric amounts |

Templates: `wallet/index.html`, `wallet/top-up.html`, `wallet/withdraw.html`. Assets: `static/css/wallet.css`,
`static/js/wallet.js`. Pagination reuses `listings/fragments :: pagination`. Type labels come from
`transactionType.*` in `messages.properties`.

## Contract for step 5 (orders)

`WalletService.pay(User buyer, Order order)`, `releaseToSeller(Order order)` and `refund(Order order)` read only
`order.getPrice()`, `order.getBuyer()`, `order.getSeller()` and `order.getId()`. Call them inside the
`@Transactional` order method, after the order row is saved (the ledger row references it). For a short balance the
checkout page can link to `/wallet/top-up?amount={shortfall}&returnTo=/path/of/checkout`.

## Manual test

1. Log in as `mikel@rehand.test` / `Member1234!` (75.50). The header shows Orders, Wallet, Profile.
2. `/wallet`: balance 75.50, empty history with a "Top up" button.
3. Top up: choose 25, card `4242 4242 4242 4242`, a future expiry such as `12/29`, CVC `123`. You return to
   `/wallet` with a green message; balance 100.50 and a Top-up row (+€25.00, balance after €100.50).
4. Errors: card `4242 4242 4242 4241` (Luhn), expiry `01/20` (past), CVC `12a`, amount 4.99 and 1000.01: messages
   under the fields; the card number and CVC fields are empty again. Type `abc` in the amount field with browser
   validation turned off: "Enter an amount in euros".
5. Return target: open `/wallet/top-up?amount=12.30&returnTo=/profile`: the "Other amount" shows 12.30; after paying
   you land on `/profile`. With `returnTo=//example.com` you land on `/wallet`.
6. Withdraw: amount above the balance (error with the maximum), IBAN `LT13 1000 0111 0100 1000` (checksum error), then
   `LT12 1000 0111 0100 1000` and 10.00: message "account ending in 1000", a Withdrawal row in the history.
7. Filter the history by type and dates (reversed dates are swapped), use Reset, and page through when there are
   more than 12 rows (pagination keeps the filter).
8. `/profile`: the wallet card links to the wallet page (History) and the top-up page.
9. In MySQL: `SELECT * FROM wallet_transactions ORDER BY id DESC;` shows the rows; `wallets.balance` matches the last
   `balance_after`.

## Tests (no database, no Spring context)

`WalletTest` (hasFunds, debit, credit, limits), `WalletServiceTest` (pay, release, refund, top-up, withdraw: type,
amount, balance after, order link, insufficient funds, lazy wallet; history sort; month summary),
`PaymentChecksTest` (Luhn, expiry, IBAN), `ReturnToTest`, `WalletFormsValidationTest` (Bean Validation of both forms,
prefill), `WalletHistoryFilterTest`, `WalletControllerHelpersTest`.

## Not verified

Maven Central was blocked, so nothing was built or run with Maven. The main classes were type-checked with `javac`
against hand-written API stubs and a stub `Order` (the real one comes from step 5), and the pure logic was exercised
with a plain Java harness. The JUnit tests were reviewed by eye only. Templates were checked with the Nu HTML
validator after inlining the layout fragments and stripping Thymeleaf attributes (no errors), and `wallet.css`
passed the validator's CSS check. Hibernate schema validation, the locking query and the Thymeleaf expressions
need the first real run.
