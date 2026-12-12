package voltgrid.db;

import voltgrid.service.AuthService;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * MEMBER 2 - loads demo data: 13 users (1 admin + 12 drivers), 15 cars, 16 stations,
 * about 45 past charging sessions (one UNPAID, one REFUNDED), wallet history, payments (UPI/card/wallet, 2 failed),
 * reviews, bookings and log lines.
 * The sessions are made by a Random with a FIXED seed, so every computer gets the same data.
 * The wallet ledger is calculated, so each balance is exactly "top-ups minus charges".
 */
public class DemoData {
    // email, name, city, role
    private static final String[][] USERS = {
        {"admin@voltgrid.com", "VoltGrid Admin", "Patiala", "ADMIN"},
        {"demo@voltgrid.com", "Demo Driver", "Patiala", "DRIVER"},
        {"aarav@voltgrid.com", "Aarav Sharma", "Chandigarh", "DRIVER"},
        {"simran@voltgrid.com", "Simran Kaur", "Patiala", "DRIVER"},
        {"harpreet@voltgrid.com", "Harpreet Singh", "Rajpura", "DRIVER"},
        {"priya@voltgrid.com", "Priya Verma", "Mohali", "DRIVER"},
        {"rohan@voltgrid.com", "Rohan Mehta", "Zirakpur", "DRIVER"},
        {"ananya@voltgrid.com", "Ananya Gupta", "Ludhiana", "DRIVER"},
        {"karan@voltgrid.com", "Karan Malhotra", "Ambala", "DRIVER"},
        {"gurleen@voltgrid.com", "Gurleen Kaur", "Patiala", "DRIVER"},
        {"vikram@voltgrid.com", "Vikram Chauhan", "Mohali", "DRIVER"},
        {"neha@voltgrid.com", "Neha Arora", "Chandigarh", "DRIVER"},
        {"manpreet@voltgrid.com", "Manpreet Gill", "Ludhiana", "DRIVER"}
    };

    // owner email, model, plate, battery kWh, max charging kW, current battery %
    private static final Object[][] VEHICLES = {
        {"demo@voltgrid.com", "Tata Nexon EV", "PB11CA1001", 40.5, 50.0, 20.0},
        {"aarav@voltgrid.com", "MG ZS EV", "CH01AB2002", 50.3, 76.0, 35.0},
        {"simran@voltgrid.com", "Tata Tiago EV", "PB65DE3003", 24.0, 25.0, 45.0},
        {"harpreet@voltgrid.com", "Mahindra XUV400", "PB10FG4004", 39.4, 50.0, 60.0},
        {"harpreet@voltgrid.com", "Tata Punch EV", "PB10HH4005", 35.0, 50.0, 15.0},
        {"priya@voltgrid.com", "MG Comet EV", "CH04JK5005", 17.3, 3.3, 70.0},
        {"rohan@voltgrid.com", "BYD Atto 3", "HR26LM6006", 60.5, 80.0, 25.0},
        {"ananya@voltgrid.com", "Hyundai Kona Electric", "DL03CN7007", 39.2, 50.0, 55.0},
        {"karan@voltgrid.com", "Citroen eC3", "PB02PQ8008", 29.2, 30.0, 40.0},
        {"karan@voltgrid.com", "Tata Nexon EV", "PB02RS8009", 40.5, 50.0, 80.0},
        {"gurleen@voltgrid.com", "Tata Punch EV", "PB08TU9010", 35.0, 50.0, 30.0},
        {"vikram@voltgrid.com", "Mahindra XUV400", "HR05VW1011", 39.4, 50.0, 50.0},
        {"neha@voltgrid.com", "MG ZS EV", "CH01XY1012", 50.3, 76.0, 10.0},
        {"manpreet@voltgrid.com", "Tata Tiago EV", "PB11ZA1013", 24.0, 25.0, 85.0}
    };

    // name, city, type, ports, power kW, price per kWh, distance km, available (1/0)
    private static final Object[][] STATIONS = {
        {"City Centre Fast Hub", "Chandigarh", "DC", 1, 50.0, 18.0, 2.5, 1},
        {"Highway Ultra Charge", "Rajpura", "DC", 2, 150.0, 24.0, 12.0, 1},
        {"Mall Parking AC", "Mohali", "AC", 4, 22.0, 12.0, 4.0, 1},
        {"Campus Slow Charge", "Rajpura", "AC", 2, 7.4, 8.0, 1.2, 1},
        {"Railway Station AC", "Patiala", "AC", 2, 11.0, 10.0, 3.2, 1},
        {"Airport Express", "Mohali", "DC", 3, 120.0, 26.0, 18.5, 0},
        {"Sector 17 Plaza DC", "Chandigarh", "DC", 2, 60.0, 20.0, 6.8, 1},
        {"Zirakpur Highway Plaza", "Zirakpur", "DC", 4, 100.0, 22.0, 9.4, 1},
        {"Patiala Bus Stand AC", "Patiala", "AC", 3, 11.0, 9.5, 5.5, 1},
        {"Ludhiana Mall Charge", "Ludhiana", "DC", 3, 60.0, 21.0, 38.0, 1},
        {"Ludhiana Ferozepur Road Hub", "Ludhiana", "DC", 2, 120.0, 25.0, 41.5, 1},
        {"Ambala Cantt Quick Stop", "Ambala", "DC", 2, 50.0, 19.0, 28.0, 1},
        {"Kharar Green Point", "Mohali", "AC", 2, 7.4, 7.5, 14.2, 1},
        {"Sirhind Dhaba Charger", "Sirhind", "DC", 1, 30.0, 16.0, 22.0, 1},
        {"University Gate AC", "Rajpura", "AC", 4, 7.4, 6.5, 0.8, 1},
        {"Sunrise Tech Park", "Mohali", "DC", 2, 90.0, 23.0, 16.5, 1}
    };

    private static final String[] GOOD = {"Fast and easy to use.", "Clean place, chargers worked first time.", "Great price for the speed.", "Helpful staff and good lighting."};
    private static final String[] OK = {"Works fine, a bit of a wait.", "Average. Nothing special.", "Charger is okay but parking is tight."};
    private static final String[] BAD = {"Slow and one port was broken.", "Too expensive for what you get.", "Long queue, would not come again."};

    public static void seed() throws SQLException {
        Random rnd = new Random(2026);
        LocalDateTime now = LocalDateTime.now();

        // ---- 1) users, stations (no foreign keys needed yet)
        try (Connection c = Db.get()) {
            Object[][] userRows = new Object[USERS.length][];
            for (int i = 0; i < USERS.length; i++) {
                String password = USERS[i][3].equals("ADMIN") ? "admin123" : "demo123";
                userRows[i] = new Object[] {USERS[i][1], USERS[i][0], AuthService.hash(password), USERS[i][3], USERS[i][2],
                        0.0, Timestamp.valueOf(now.minusDays(70))};
            }
            Db.batchInsert(c, "INSERT INTO users (name, email, password_hash, role, city, wallet_balance, created_at) VALUES (?,?,?,?,?,?,?)", userRows);
            Db.batchInsert(c, "INSERT INTO stations (name, city, type, ports, power_kw, price_per_kwh, distance_km, available) VALUES (?,?,?,?,?,?,?,?)", STATIONS);
        }

        // ---- 2) read the generated ids back (we never guess 1, 2, 3...)
        Map<String, Integer> userId = new HashMap<>();
        for (voltgrid.model.User u : UserDao.listAll()) userId.put(u.getEmail(), u.getId());
        Map<String, Integer> stationId = new HashMap<>();
        List<voltgrid.model.Station> stations = StationDao.listAll();
        for (voltgrid.model.Station s : stations) stationId.put(s.getName(), s.getId());

        try (Connection c = Db.get()) {
            Object[][] rows = new Object[VEHICLES.length][];
            for (int i = 0; i < VEHICLES.length; i++) {
                Object[] v = VEHICLES[i];
                rows[i] = new Object[] {userId.get((String) v[0]), v[1], v[2], v[3], v[4], v[5]};
            }
            Db.batchInsert(c, "INSERT INTO vehicles (user_id, model, plate, battery_kwh, max_kw, soc) VALUES (?,?,?,?,?,?)", rows);
        }
        Map<String, Integer> vehicleId = new HashMap<>();                 // plate -> id
        for (String email : userId.keySet()) {
            for (voltgrid.model.Vehicle v : VehicleDao.listByUser(userId.get(email))) vehicleId.put(v.getPlate(), v.getId());
        }

        // ---- 3) past charging sessions + wallet ledger + payments (calculated so the money adds up)
        List<Object[]> sessions = new ArrayList<>();      // rows for charging_sessions
        List<Object[]> ledger = new ArrayList<>();        // rows for wallet_transactions
        List<Object[]> payments = new ArrayList<>();      // rows for payments
        Map<String, Double> finalBalance = new HashMap<>();
        Map<String, List<Object[]>> perUser = new HashMap<>();   // email -> its sessions (date, plate, station, start, end, kwh, cost, status)
        List<voltgrid.model.Station> usable = new ArrayList<>();
        for (voltgrid.model.Station s : stations) if (s.isAvailable()) usable.add(s);

        for (Object[] v : VEHICLES) {
            String email = (String) v[0];
            double battery = (Double) v[3];
            int count = email.equals("demo@voltgrid.com") ? 6 : 2 + rnd.nextInt(3);
            for (int i = 0; i < count; i++) {
                voltgrid.model.Station st = usable.get(rnd.nextInt(usable.size()));
                LocalDateTime when = now.minusDays(1 + rnd.nextInt(60)).withHour(6 + rnd.nextInt(16)).withMinute(rnd.nextInt(60)).withSecond(0).withNano(0);
                double start = 10 + rnd.nextInt(40);
                double end = Math.min(100, start + 20 + rnd.nextInt(55));
                String status = rnd.nextInt(10) == 0 ? "STOPPED" : "COMPLETED";
                if (status.equals("STOPPED")) end = start + (end - start) / 2;
                double kwh = Math.round((end - start) / 100.0 * battery * 1000.0) / 1000.0;
                double cost = Math.round(kwh * st.getPricePerKwh() * 100.0) / 100.0;
                perUser.computeIfAbsent(email, k -> new ArrayList<>())
                        .add(new Object[] {when, v[2], st, start, Math.round(end * 10.0) / 10.0, kwh, cost, status});
            }
        }
        int refNo = 0;
        for (String[] u : USERS) {
            String email = u[0];
            List<Object[]> list = perUser.getOrDefault(email, new ArrayList<>());
            list.sort((a1, b1) -> ((LocalDateTime) a1[0]).compareTo((LocalDateTime) b1[0]));    // oldest first
            if (email.equals("priya@voltgrid.com") && !list.isEmpty()) list.get(0)[7] = "UNPAID";      // demo: a session waiting for payment
            if (email.equals("neha@voltgrid.com") && !list.isEmpty()) list.get(0)[7] = "REFUNDED";     // demo: a refunded session
            String upiId = email.substring(0, email.indexOf('@')) + "@oksbi";
            int userNo = userId.get(email);
            double balance = 0;
            if (!u[3].equals("ADMIN")) {
                balance += 1000;
                ledger.add(new Object[] {userNo, "TOPUP", 1000.0, balance, "Top-up by UPI", Timestamp.valueOf(now.minusDays(65))});
                payments.add(new Object[] {userNo, null, "TOPUP", "UPI", upiId, 1000.0, 0.0, null, "VGSEED" + String.format("%04d", ++refNo), "SUCCESS", Timestamp.valueOf(now.minusDays(65))});
            }
            for (Object[] s : list) {
                double cost = (Double) s[6];
                String status = (String) s[7];
                LocalDateTime when = (LocalDateTime) s[0];
                voltgrid.model.Station st = (voltgrid.model.Station) s[2];
                int index = sessions.size();                                         // position of this session in the batch
                sessions.add(new Object[] {userNo, vehicleId.get((String) s[1]), st.getId(), Timestamp.valueOf(when), s[3], s[4], s[5], cost, status});
                if (status.equals("UNPAID")) continue;                                // no money moved
                while (balance < cost) {                                              // top up before the session when money is short
                    double add = new double[] {500, 1000, 1500, 2000}[rnd.nextInt(4)];
                    boolean byCard = rnd.nextBoolean();
                    balance += add;
                    ledger.add(new Object[] {userNo, "TOPUP", add, balance, "Top-up by " + (byCard ? "CARD" : "UPI"), Timestamp.valueOf(when.minusHours(1))});
                    payments.add(new Object[] {userNo, null, "TOPUP", byCard ? "CARD" : "UPI", byCard ? "Card ****" + (1000 + rnd.nextInt(9000)) : upiId, add, 0.0, null,
                            "VGSEED" + String.format("%04d", ++refNo), "SUCCESS", Timestamp.valueOf(when.minusHours(1))});
                }
                balance = Math.round((balance - cost) * 100.0) / 100.0;
                ledger.add(new Object[] {userNo, "CHARGE", -cost, balance, "Charging at " + st.getName(), Timestamp.valueOf(when.plusHours(1))});
                payments.add(new Object[] {userNo, index, "CHARGE", "WALLET", "wallet", cost, 0.0, null, "VGSEED" + String.format("%04d", ++refNo), "SUCCESS", Timestamp.valueOf(when.plusHours(1))});
                if (status.equals("REFUNDED")) {
                    balance = Math.round((balance + cost) * 100.0) / 100.0;
                    ledger.add(new Object[] {userNo, "REFUND", cost, balance, "Refund for session at " + st.getName(), Timestamp.valueOf(when.plusHours(5))});
                    payments.add(new Object[] {userNo, index, "REFUND", "WALLET", "refund to wallet", cost, 0.0, null, "VGSEED" + String.format("%04d", ++refNo), "SUCCESS", Timestamp.valueOf(when.plusHours(5))});
                }
            }
            if (!u[3].equals("ADMIN") && balance < 500) {                            // everybody ends with enough money for the demo
                balance += 1000;
                ledger.add(new Object[] {userNo, "TOPUP", 1000.0, balance, "Top-up by UPI", Timestamp.valueOf(now.minusHours(5))});
                payments.add(new Object[] {userNo, null, "TOPUP", "UPI", upiId, 1000.0, 0.0, null, "VGSEED" + String.format("%04d", ++refNo), "SUCCESS", Timestamp.valueOf(now.minusHours(5))});
            }
            finalBalance.put(email, balance);
        }
        // two declined payments, so the payment history also shows FAILED rows
        payments.add(new Object[] {userId.get("demo@voltgrid.com"), null, "TOPUP", "CARD", "Card ****0002", 2000.0, 0.0, null, "VGSEED" + String.format("%04d", ++refNo), "FAILED", Timestamp.valueOf(now.minusDays(3))});
        payments.add(new Object[] {userId.get("aarav@voltgrid.com"), null, "TOPUP", "UPI", "fail@upi", 500.0, 0.0, null, "VGSEED" + String.format("%04d", ++refNo), "FAILED", Timestamp.valueOf(now.minusDays(1))});

        try (Connection c = Db.get()) {
            Db.batchInsert(c, "INSERT INTO charging_sessions (user_id, vehicle_id, station_id, session_date, start_soc, end_soc,"
                    + " energy_kwh, cost, status) VALUES (?,?,?,?,?,?,?,?,?)", sessions.toArray(new Object[0][]));
            // the new session ids are the LAST rows of the table, in the same order as our list
            List<Integer> ids = new ArrayList<>();
            try (java.sql.Statement st = c.createStatement(); java.sql.ResultSet rs = st.executeQuery("SELECT id FROM charging_sessions ORDER BY id")) {
                while (rs.next()) ids.add(rs.getInt(1));
            }
            List<Integer> mine = ids.subList(ids.size() - sessions.size(), ids.size());
            for (Object[] p : payments) {
                if (p[1] != null) p[1] = mine.get((Integer) p[1]);                    // index -> real session id
            }
            Db.batchInsert(c, "INSERT INTO wallet_transactions (user_id, txn_type, amount, balance_after, note, created_at) VALUES (?,?,?,?,?,?)",
                    ledger.toArray(new Object[0][]));
            Db.batchInsert(c, "INSERT INTO payments (user_id, session_id, kind, method, detail, amount, discount, promo, reference, status, created_at)"
                    + " VALUES (?,?,?,?,?,?,?,?,?,?,?)", payments.toArray(new Object[0][]));
            Object[][] balances = new Object[finalBalance.size()][];
            int n = 0;
            for (Map.Entry<String, Double> e : finalBalance.entrySet()) {
                balances[n++] = new Object[] {e.getValue(), userId.get(e.getKey())};
            }
            Db.batchInsert(c, "UPDATE users SET wallet_balance = ? WHERE id = ?", balances);
        }

        // ---- 4) reviews: a driver reviews (about 70%) the stations where they charged
        List<Object[]> reviews = new ArrayList<>();
        List<String> seen = new ArrayList<>();
        for (Object[] s : sessions) {
            String key = s[0] + "-" + s[2];
            if (seen.contains(key) || rnd.nextInt(10) >= 7) continue;
            seen.add(key);
            int stationIndex = (Integer) s[2] % 5;                               // gives each station a "quality"
            int rating = Math.max(1, Math.min(5, 3 + (stationIndex < 3 ? 1 : 0) + rnd.nextInt(3) - 1));
            String[] pool = rating >= 4 ? GOOD : rating == 3 ? OK : BAD;
            reviews.add(new Object[] {s[0], s[2], rating, pool[rnd.nextInt(pool.length)], s[3]});
        }
        try (Connection c = Db.get()) {
            Db.batchInsert(c, "INSERT INTO reviews (user_id, station_id, rating, comment, created_at) VALUES (?,?,?,?,?)", reviews.toArray(new Object[0][]));
        }

        // ---- 5) bookings (so a new driver can see clashes and a full station)
        LocalDateTime d1 = now.plusDays(1).withMinute(0).withSecond(0).withNano(0);
        LocalDateTime d2 = now.plusDays(2).withMinute(0).withSecond(0).withNano(0);
        Object[][] bookings = {
            booking(userId, stationId, "aarav@voltgrid.com", "City Centre Fast Hub", d1.withHour(10), 60, "ACTIVE"),       // 1-port station
            booking(userId, stationId, "harpreet@voltgrid.com", "Highway Ultra Charge", d1.withHour(15), 60, "ACTIVE"),   // 2-port station
            booking(userId, stationId, "simran@voltgrid.com", "Highway Ultra Charge", d1.withHour(15), 60, "ACTIVE"),     // ... now full at 15:00
            booking(userId, stationId, "priya@voltgrid.com", "Mall Parking AC", d1.withHour(12), 90, "ACTIVE"),
            booking(userId, stationId, "rohan@voltgrid.com", "Sector 17 Plaza DC", d1.withHour(18), 60, "ACTIVE"),
            booking(userId, stationId, "gurleen@voltgrid.com", "Campus Slow Charge", d1.withHour(20), 120, "ACTIVE"),
            booking(userId, stationId, "karan@voltgrid.com", "Zirakpur Highway Plaza", d2.withHour(9), 90, "ACTIVE"),
            booking(userId, stationId, "demo@voltgrid.com", "Mall Parking AC", d2.withHour(11), 60, "ACTIVE"),
            booking(userId, stationId, "vikram@voltgrid.com", "Airport Express", d1.withHour(8), 60, "CANCELLED")
        };
        try (Connection c = Db.get()) {
            Db.batchInsert(c, "INSERT INTO bookings (user_id, station_id, start_time, end_time, status) VALUES (?,?,?,?,?)", bookings);
        }

        // ---- 6) a few log lines
        LogDao.add(userId.get("admin@voltgrid.com"), "SEED", "Demo data loaded: 13 users, 14 cars, 16 stations");
        LogDao.add(userId.get("demo@voltgrid.com"), "LOGIN", "Demo Driver logged in");
        LogDao.add(userId.get("aarav@voltgrid.com"), "BOOKING", "Booked City Centre Fast Hub for tomorrow 10:00");
        LogDao.add(userId.get("vikram@voltgrid.com"), "CANCEL", "Cancelled a booking at Airport Express");
    }

    private static Object[] booking(Map<String, Integer> userId, Map<String, Integer> stationId, String email, String station,
                                    LocalDateTime start, int minutes, String status) {
        return new Object[] {userId.get(email), stationId.get(station), Timestamp.valueOf(start), Timestamp.valueOf(start.plusMinutes(minutes)), status};
    }
}
