# Demo script (about 8 minutes, terminal)

Setup: MySQL running, connector jar in `lib/`, run `run.bat` (or `./run.sh`). Answer `y` to load demo data.
Accounts: driver `demo@voltgrid.com` / `demo123`, admin `admin@voltgrid.com` / `admin123`. Other demo drivers also use `demo123`: `priya@voltgrid.com` (has an UNPAID session), `neha@voltgrid.com` (has a refunded session).

1. **Login** as the demo driver.
2. **1) Stations**: show sorting and searching. **9** gives details and reviews.
3. **2) Best charger for my car** and **12) Cost estimate**: score breakdown and the cost table.
4. **7) Wallet & payments -> 1) Add money**: amount 300, UPI `ravi@upi`. Balance goes up and a receipt number is printed.
5. **Declined payment**: add money again with UPI `fail@upi`. Then **3) My payments**: a FAILED row is listed.
6. **Card**: number `1234 1234 1234 1234` is refused (Luhn). `4242 4242 4242 4242`, a future expiry and CVV `123` works. Point out that only `Card ****4242` is stored.
7. **CSV receipt**: in **3) My payments** download a receipt, open `receipts/payment_<number>.csv` in Excel (Field, Value rows).
8. **5) Start charging**: promo `WELCOME10`, then **6) Battery / stop charging**. Explain the background thread.
9. **Pay-later**: log out, log in as `priya@voltgrid.com`. The wallet screen says she has an unpaid session. **4) Pay an unpaid session** by UPI.
10. **Admin**: log in as admin. **14) Payments report / export** shows totals by method, failed payments, refunds, discounts. **13) Refund a session**: refund a COMPLETED session, then log in as that driver and see the wallet went up.
11. **13) Java concept demos** (driver menu) if the examiner asks about threads, generics or strings.

If something fails during the demo, the message on screen comes from the Java rule that was broken. Read it out; it shows the validation working.
