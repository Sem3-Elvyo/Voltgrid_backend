# VoltGrid v2 (terminal version: payments, tests, docs)

EV charging reservation app: Java + JDBC + MySQL, terminal menu. Packages: `exception, model, pricing, db, service, util, cli, demo`.

## Run (terminal version)
1. Install JDK 11+ and MySQL (running). The MySQL Connector/J jar (mysql-connector-j-26.10.0.jar) is already in `lib/`.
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

## Tests and docs
- `run-tests.bat` / `./run-tests.sh`: 51 unit checks with no database, then payment tests against MySQL in the separate database `voltgrid_test`.
- `docs/`: `ER_DIAGRAM.md`, `DESIGN.md`, `TESTING.md` (what was run and what was not), `DEMO_SCRIPT.md`, `VIVA_GUIDE.md`, `COMMIT_PLAN.md`.

## Before you submit
- Run the tests on your machine and keep the real output (the MySQL part was SKIPPED in the build sandbox).
- Run `run.bat` and go through `docs/DEMO_SCRIPT.md` once.
