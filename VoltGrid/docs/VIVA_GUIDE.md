# Viva guide (4 members)

Everyone should be able to run the demo and explain the layers in `DESIGN.md`. Then each member owns the topics below. Answers are short on purpose: say them in your own words and open the file named.

## Member 1: model, exceptions, pricing (OOP)
- **Inheritance / abstraction:** `Charger` with `AcCharger` and `DcCharger` (`model/`). **Interface + polymorphism:** `Tariff` implemented by `FlatTariff` and `PeakTariff`; `CostCalculator.planFor(n)` returns either one and the caller does not care which.
- **Encapsulation:** private final fields and getters in `Payment`, `User`, `Station`. `Payment` has no setters: a saved payment cannot be edited.
- **Enum:** `Role { DRIVER, ADMIN }`.
- **Exceptions:** `VoltGridException` is *checked* (the user can fix it: wrong card, low balance). `IllegalStateException` is *unchecked* (a programming or state error, e.g. two charging sessions at once). `InsufficientBalanceException` extends ours and carries needed and available amounts.
- *Q: Why does PeakTariff multiply by 1.25 between 18:00 and 22:00?* It models peak pricing; off-peak 22:00 to 06:00 is x0.80.

## Member 2: JDBC, SQL, transactions, payments data layer
- **JDBC steps:** driver, URL `jdbc:mysql://host:port/db`, `DriverManager.getConnection`, `PreparedStatement`, `ResultSet`, close with try-with-resources (`db/Db.java`).
- **Why PreparedStatement:** stops SQL injection and handles quotes.
- **Transactions:** `PaymentDao.topUp / settleUnpaid / refund`: `setAutoCommit(false)`, several updates, `commit()`, `rollback()` in the catch. Example to say aloud: "wallet minus cost, wallet transaction row, payment row and session status change all happen together or not at all."
- **`SELECT ... FOR UPDATE`** locks the session row so two clicks cannot pay it twice.
- **Keys:** primary keys, foreign keys, `ON DELETE CASCADE` vs `SET NULL`, `UNIQUE`, `CHECK` (see `ER_DIAGRAM.md`).
- **Why declined payments are saved:** an honest payment history and the admin "failed payments" count.
- **Passwords:** SHA-256 hash in `AuthService.hash`; admit that real systems add a salt.

## Member 3: files, threads, config
- **File handling:** character streams (`FileReader`, `BufferedWriter`) for CSV and receipts, byte streams (`FileInputStream`, `FileOutputStream`) for backup copy and for the web server sending files; `StreamTokenizer` for the price file. `FileService.writePaymentReceiptCsv` writes the `Field,Value` receipt.
- **CSV safety:** `CsvUtil.text` adds `'` before `= + - @` so Excel does not run a formula.
- **Threads:** charging runs in its own daemon thread (`ChargingSession`), so the menu or web page stays usable. Shared state is `synchronized`; `stopAndWait()` waits (`join`) until the session is saved. `ThreadDemo` shows producer-consumer with `wait()` / `notifyAll()`.
- **Config:** `Config` reads `config.properties`; a `-Dkey=value` option wins. The tests use that to pick the `voltgrid_test` database.
- *Q: What happens if the wallet is empty when charging ends?* The session is saved as UNPAID (never lost) and can be paid later.

## Member 4: collections, generics, lambdas/streams, strings, web
- **Collections:** `StationCatalog` (List, sorting with Comparators, filtering), `PriorityQueue`, `Deque`, `ListIterator` in `demo/QueueDemo`.
- **Generics:** `Pair<A,B>`, `Lists.maxOf` (bounded type `T extends Comparable<T>`), `Lists.pageOf`.
- **Lambdas and functional interfaces:** `Discount` has one method; each promo code in `PromoService` is a lambda such as `amount -> Math.min(100, amount * 0.10)`. The best discount is picked with a stream `max(Comparator...)`.
- **Streams:** `Reports` groups with `Collectors.groupingBy` and `summingDouble` (money by payment method, revenue by station).
- **Strings:** regular expression for UPI ids, Luhn algorithm loop for card numbers, `StringBuilder` in `Json` (`demo/StringLab` shows immutability and the string pool).
- **Web:** JDK `HttpServer` (no framework). `WebApp.route` has one `case` per URL; each case checks the login token, calls a service, returns JSON. 401 = not logged in, 403 = not admin.

## Questions anyone may get
- *Where is the card number stored?* Nowhere. Only `Card ****4242` is saved; number and CVV exist in memory during the call (`PayInfo`).
- *Is this a real payment system?* No. The "bank" is a rule in `PaymentService.gateway`: card ending `0002` or UPI starting `fail` is declined.
- *Why the same services for terminal and web?* One copy of each rule means no mismatch between the two front ends.
- *What did you test and how?* See `TESTING.md`. Be exact about which tests ran against real MySQL.
- *What would you improve?* Salted password hashing, HTTPS, token expiry, a real gateway such as Razorpay/Stripe, pagination in the database instead of in memory.
