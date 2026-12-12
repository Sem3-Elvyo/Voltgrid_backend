# VoltGrid design

## Layers
```
terminal menu (cli)  ─┐
                      ├─►  services (rules)  ─►  DAOs (SQL / JDBC)  ─►  MySQL
browser page (web/)  ─┘      PaymentService,        PaymentDao, ...
   │  fetch() + JSON         ChargingSession ...
   └─► WebApp (JDK HttpServer, routes only)
```
The terminal and the browser call the **same service classes**, so a rule (for example "a promo code works once per driver") exists in one place only.

## Packages
| Package | Job |
|---|---|
| `model` | Plain objects: User, Vehicle, Station (AC/DC chargers), SessionRecord, Payment ... |
| `exception` | `VoltGridException` (checked, "user can fix it") and `InsufficientBalanceException` |
| `pricing` | `Tariff` interface, `FlatTariff`, `PeakTariff` (polymorphism), `CostCalculator` |
| `db` | JDBC: `Db` (connection + 9 tables), one DAO per table group, `DemoData` |
| `service` | Business rules: auth, payments, promo/tier discounts, charging thread, reports, recommender |
| `util` | Config, Input, CSV, JSON writer, text helpers, generic helpers |
| `cli`, `demo` | Terminal menus and the concept demos |
| `web` | `WebApp` (HTTP routes) and `JsonView` (objects to JSON) |

## Payments (checkpoint 2 + 3)
1. **Check** the details (`PaymentService.check`): UPI regex, card = 16 digits + Luhn + expiry + CVV. Only `Card ****1234` is kept.
2. **Gateway** (demo bank): card ending `0002` or UPI id starting `fail` is declined. The declined attempt is saved as a `FAILED` row.
3. **One JDBC transaction** (`PaymentDao`): wallet balance + wallet transaction + payment row (+ session status) are committed together, or rolled back together.
4. **Receipt**: `receipts/payment_<number>.csv` as `Field,Value` rows. It is written again on request, so old receipts can be downloaded again.
- **Pay-later**: if the wallet is too low when charging ends, the session is saved `UNPAID`. Paying it later uses `SELECT ... FOR UPDATE` so it cannot be paid twice.
- **Discounts**: each promo code is a lambda (`Discount`); the best of promo and tier wins (no stacking). A promo is one use per driver. Tier comes from lifetime spend (Silver 2000+, Gold 5000+).
- **Refund** (admin only): money goes back to the wallet, the session becomes `REFUNDED`, a `REFUND` payment row is written.

## Web API (all POST, form fields in, JSON out, token in `X-Token`)
Account: `/login /register /logout /me`. Stations: `/stations /station /recommend /estimate`. Bookings: `/book /bookings /cancel`.
Charging: `/charge/start` (optional `promo`) `/charge/status /charge/stop`. Wallet and payments: `/wallet /wallet/topup /pay/unpaid /payments /payment/receipt.csv`.
History: `/history /history.csv /receipt`. Cars: `/vehicle/add /vehicle/remove`. Reviews: `/review`.
Admin: `/admin/reports /admin/payments /admin/payments.csv /admin/sessions /admin/refund /admin/users /admin/bookings /admin/log /admin/station/add|update|delete`.
Errors: 400 rule broken (message shown to the user), 401 not logged in, 403 not admin, 404 unknown address, 500 database or server error.

## Security notes (be honest in the viva)
- Passwords are stored as SHA-256 hashes. A real product would add a salt and use bcrypt/argon2.
- All SQL uses `PreparedStatement` (no SQL injection). The page escapes every value it prints (no script injection).
- CSV cells that start with `= + - @` get a leading `'` (spreadsheet formula injection).
- Login tokens are kept in memory on the server and in `sessionStorage` in the browser. There is no HTTPS: fine for a classroom, not for production.
- The payment gateway is a simulation. No real money moves and no real bank is called.
