# VoltGrid v2 (checkpoint 4: payments, web page, tests, docs)

EV charging reservation app: Java + JDBC + MySQL, terminal menu. Packages: `exception, model, pricing, db, service, util, cli, demo, web`.

## Run (terminal version)
1. Install JDK 11+ and MySQL (running). Put the MySQL Connector/J jar in `lib/`.
2. If your MySQL root has a password, type it in `config.properties`. The database is created automatically.
3. Run `run.bat` (Windows) or `./run.sh`. Answer `y` to load demo data.
4. Log in: `demo@voltgrid.com` / `demo123` (driver) or `admin@voltgrid.com` / `admin123` (admin).

## What is in this snapshot
- 9 tables: users, vehicles, stations, bookings, charging_sessions, wallet_transactions, payments, reviews, activity_log
- Demo data: 13 users, 14 cars, 16 stations, 45 past sessions, 70 wallet rows, 31 reviews, 9 bookings
- Driver menu (13 options) and admin menu (12 options), register/login with hashed passwords
- Stations have several ports; wallet pays for charging in one JDBC transaction; reviews; best-charger recommender
- Lambdas/streams reports, generics, collections (PriorityQueue, Deque, ListIterator...), file handling
  (CSV export/import, StreamTokenizer price file, byte-stream backup, text receipts), threads (charging, producer-consumer)
- Payments (demo gateway, no real money): top-up by UPI or card (UPI format check, card Luhn + expiry + CVV check, card numbers never stored),
  declined payments are recorded, pay-later for UNPAID sessions, promo codes (WELCOME10, FLAT50, GREEN5) and Silver/Gold tier discounts (lambdas),
  admin refunds, payments report and export. Every payment writes a CSV receipt to `receipts/payment_<number>.csv`.
  Demo cards: 4242 4242 4242 4242 works, 4000 0000 0000 0002 is declined; UPI ids starting with `fail` are declined.
- Sample files for the admin import options are in `data/`

## Web version (checkpoint 3)
Run `./run-web.sh` (or `run-web.bat`) and open http://localhost:8080. Page files are in `web/` (plain HTML/CSS/JS, no framework).
Payment endpoints: `/api/wallet`, `/wallet/topup`, `/pay/unpaid`, `/payments`, `/payment/receipt.csv`, `/admin/payments`, `/admin/payments.csv`, `/admin/sessions`, `/admin/refund`; `/charge/start` takes an optional `promo`.
Page test without MySQL: `test/web-mock/` (a mock API + Playwright script; proves the page, not the Java).

## Tests and docs
- `./run-tests.sh` (or `run-tests.bat`): 57 unit checks with no database, then payment tests against MySQL in the separate database `voltgrid_test`.
- `docs/`: `ER_DIAGRAM.md`, `DESIGN.md`, `TESTING.md` (what was run and what was not), `DEMO_SCRIPT.md`, `VIVA_GUIDE.md`, `COMMIT_PLAN.md`.

## Before you submit
- Run `./run-tests.sh` on your machine and keep the real output (the MySQL part was SKIPPED in the build sandbox).
- Run `./run-web.sh` and click through `docs/DEMO_SCRIPT.md` once: the Java web server has not been run against MySQL yet.
