# ER diagram (9 tables)

Paste the block below into any Mermaid viewer (GitHub shows it directly) or draw it by hand for the viva.

```mermaid
erDiagram
    users ||--o{ vehicles : owns
    users ||--o{ bookings : makes
    users ||--o{ charging_sessions : charges
    users ||--o{ wallet_transactions : has
    users ||--o{ payments : pays
    users ||--o{ reviews : writes
    users |o--o{ activity_log : "causes (user may be NULL)"
    stations ||--o{ bookings : "is booked"
    stations |o--o{ charging_sessions : "hosts (NULL if station deleted)"
    stations ||--o{ reviews : receives
    vehicles |o--o{ charging_sessions : "used in (NULL if car removed)"
    charging_sessions |o--o{ payments : "settled by (NULL for top-ups)"

    users { int id PK  string email UK  char password_hash  string role  decimal wallet_balance }
    vehicles { int id PK  int user_id FK  string plate UK  decimal battery_kwh  decimal soc }
    stations { int id PK  string name UK  string type  int ports  decimal price_per_kwh  bool available }
    bookings { int id PK  int user_id FK  int station_id FK  datetime start_time  datetime end_time  string status }
    charging_sessions { int id PK  int user_id FK  int vehicle_id FK  int station_id FK  decimal energy_kwh  decimal cost  string status }
    wallet_transactions { int id PK  int user_id FK  string txn_type  decimal amount  decimal balance_after }
    payments { int id PK  int user_id FK  int session_id FK  string kind  string method  string detail  decimal amount  decimal discount  string promo  string reference UK  string status }
    reviews { int id PK  int user_id FK  int station_id FK  int rating  string comment }
    activity_log { int id PK  int user_id FK  string action  string details }
```

## Things to point out
- **ON DELETE CASCADE**: deleting a user removes their cars, bookings, wallet rows, payments and reviews.
- **ON DELETE SET NULL** on `charging_sessions.station_id / vehicle_id`: history survives when a station or car is deleted. `payments.session_id` is also nullable (a top-up has no session).
- **UNIQUE**: `users.email`, `vehicles.plate`, `stations.name`, `payments.reference` (the receipt number), and `(user_id, station_id)` in `reviews` (one review per driver per station).
- **CHECK**: review rating between 1 and 5.
- **payments.detail** holds only `Card ****4242`, a UPI id, or `wallet`. Card numbers and CVV are never stored.
- Statuses: sessions `COMPLETED / STOPPED / UNPAID / REFUNDED`; payments `SUCCESS / FAILED`; payment kinds `TOPUP / CHARGE / REFUND`.
