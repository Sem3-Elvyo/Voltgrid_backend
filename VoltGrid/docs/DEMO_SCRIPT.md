# Demo script (about 10 minutes)

Setup: MySQL running, connector jar in `lib/`, run `./run-web.sh`, open http://localhost:8080. Answer nothing: the demo data loads by itself when the database is empty.
Accounts: driver `demo@voltgrid.com` / `demo123`, admin `admin@voltgrid.com` / `admin123`. Other demo drivers use `demo123` too: `priya@voltgrid.com` (has an UNPAID session), `neha@voltgrid.com` (has a refunded session).

1. **Login** (click "Use demo driver"). Show the wallet chip at the top.
2. **Stations**: search, sort by price, open "Details & reviews", add a review.
3. **Best station for my car**: Recommend (score breakdown), then Cost estimate (2D table).
4. **Wallet, top-up by UPI**: amount 300, UPI `ravi@upi`. Wallet chip goes up, receipt number appears.
5. **Declined payment**: UPI `fail@upi`. Message from the "bank". Open "My payments": a FAILED row is there.
6. **Card**: bad number `1234 1234 1234 1234` is refused. Then `4242 4242 4242 4242`, any future expiry, CVV `123` works. Point out the stored text is `Card ****4242`.
7. **CSV receipt**: click CSV on a payment, open the file in Excel (Field, Value rows).
8. **Charge**: Charge tab, promo `WELCOME10`, start, watch the live bar, stop. Explain the background thread.
9. **Pay-later**: log in as `priya@voltgrid.com`. Wallet shows "Sessions waiting for payment". Pay now by UPI. Session becomes COMPLETED.
10. **Admin**: log in as admin. Payments tab: totals by method, failed count, export CSV. Sessions tab: refund a COMPLETED session. Log in again as the driver: wallet went up, status REFUNDED.
11. **Terminal version** (optional, 1 minute): `./run.sh`, driver menu option 7 shows the same wallet and payments.

If something fails during the demo: the error message on screen comes from the Java rule that was broken. Read it out; it shows the validation working.
