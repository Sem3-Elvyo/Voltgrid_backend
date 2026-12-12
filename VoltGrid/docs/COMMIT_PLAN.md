# Suggested commit plan (so each member has visible commits)

Order matters because later code uses earlier code. Each member commits their own files; use their own name and email.

1. **Member 1** `model/`, `exception/`, `pricing/`: "Add model classes, exceptions and tariffs"
2. **Member 2** `db/Db.java`, `UserDao`, `VehicleDao`, `StationDao`: "Add JDBC connection and the core tables"
3. **Member 2** `service/AuthService`, `VehicleService`, `StationService`, `BookingService`: "Add login, cars, stations, bookings"
4. **Member 4** `util/` (Input, TextUtil, Lists, Pair), `service/StationCatalog`, `Recommender`, `Scorer`: "Add collections, search and recommender"
5. **Member 3** `util/Config`, `CsvUtil`, `service/FileService`: "Add file handling: CSV, receipts, backup"
6. **Member 3** `service/ChargingSession`, `demo/ThreadDemo`: "Add charging threads"
7. **Member 2** `db/SessionDao`, `WalletDao`, `ReviewDao`, `LogDao`, `ReviewService`: "Add sessions, wallet, reviews, log"
8. **Member 2** `db/PaymentDao`, `service/PaymentService`, `PayInfo`; **Member 4** `PromoService`, `Discount`: "Add payments, promo codes, refunds"
9. **Member 4** `service/Reports`, `cli/`, `db/DemoData`: "Add reports, menus and demo data"
10. **Member 4** `web/WebApp`, `JsonView`, `util/Json`, folder `web/`: "Add web server and browser page"
11. **Member 3** `test/`, `run-tests.sh`: "Add automated tests"
12. **Everyone** `docs/`, `README.md`: "Add documentation"

Never commit `receipts/`, `exports/`, `backups/`, `out*/` or `config.properties` with a real password (the `.gitignore` covers the folders).
