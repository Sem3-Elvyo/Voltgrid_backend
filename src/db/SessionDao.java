package voltgrid.db;

import voltgrid.exception.InsufficientBalanceException;
import voltgrid.model.SessionRecord;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** MEMBER 2 - SQL for charging_sessions. The big one is saveAndPay: a 5-step JDBC TRANSACTION. */
public class SessionDao {

    private static final String SELECT_JOINED =
            "SELECT s.*, u.name AS user_name, v.model AS vehicle_model, st.name AS station_name"
            + " FROM charging_sessions s"
            + " JOIN users u ON u.id = s.user_id"
            + " LEFT JOIN vehicles v ON v.id = s.vehicle_id"
            + " LEFT JOIN stations st ON st.id = s.station_id";            // LEFT JOIN: keep rows whose station was deleted

    private static SessionRecord read(ResultSet rs) throws SQLException {
        String station = rs.getString("station_name");
        if (rs.wasNull()) station = "(deleted station)";                    // wasNull(): was the last value SQL NULL?
        int stationId = rs.getInt("station_id");                            // NULL becomes 0
        String vehicle = rs.getString("vehicle_model");
        if (rs.wasNull()) vehicle = "(deleted vehicle)";
        return new SessionRecord(rs.getInt("id"), rs.getInt("user_id"), rs.getString("user_name"), vehicle, stationId, station,
                rs.getTimestamp("session_date").toLocalDateTime(), rs.getDouble("start_soc"), rs.getDouble("end_soc"),
                rs.getDouble("energy_kwh"), rs.getDouble("cost"), rs.getString("status"));
    }

    /**
     * Called when a charging session ends. ONE TRANSACTION with 4 steps:
     *   1) save the session   2) take the money from the wallet (only if enough)
     *   3) write the wallet transaction   4) write the payment row   5) save the new battery level of the car.
     * If anything goes wrong, rollback() undoes everything, so we never charge money without a saved session.
     * Returns the id of the new session.
     */
    public static int saveAndPay(int userId, int vehicleId, int stationId, String stationName, LocalDateTime date,
                                 double startSoc, double endSoc, double energyKwh, double cost, double discount, String promo, String status)
            throws SQLException, InsufficientBalanceException {
        try (Connection c = Db.get()) {
            c.setAutoCommit(false);
            try {
                int sessionId = insertSession(c, userId, vehicleId, stationId, date, startSoc, endSoc, energyKwh, cost, status);

                // the "AND wallet_balance >= ?" makes the database itself refuse to go below zero
                try (PreparedStatement ps = c.prepareStatement(
                        "UPDATE users SET wallet_balance = wallet_balance - ? WHERE id = ? AND wallet_balance >= ?")) {
                    ps.setDouble(1, cost);
                    ps.setInt(2, userId);
                    ps.setDouble(3, cost);
                    if (ps.executeUpdate() == 0) {                          // 0 rows changed = not enough money
                        throw new InsufficientBalanceException(cost, WalletDao.balanceIn(c, userId));
                    }
                }
                double after = WalletDao.balanceIn(c, userId);
                WalletDao.addTxn(c, userId, "CHARGE", -cost, after, "Charging at " + stationName);
                PaymentDao.insert(c, userId, sessionId, "CHARGE", "WALLET", "wallet", cost, discount, promo, PaymentDao.newReference(), "SUCCESS");

                try (PreparedStatement ps = c.prepareStatement("UPDATE vehicles SET soc = ? WHERE id = ?")) {
                    ps.setDouble(1, endSoc);
                    ps.setInt(2, vehicleId);
                    ps.executeUpdate();
                }
                c.commit();
                return sessionId;
            } catch (SQLException | InsufficientBalanceException e) {
                c.rollback();
                throw e;
            }
        }
    }

    /** Fallback when the wallet cannot pay: the session is still saved (status UNPAID) so no charging is lost. */
    public static int saveUnpaid(int userId, int vehicleId, int stationId, LocalDateTime date,
                                 double startSoc, double endSoc, double energyKwh, double cost) throws SQLException {
        try (Connection c = Db.get()) {
            int id = insertSession(c, userId, vehicleId, stationId, date, startSoc, endSoc, energyKwh, cost, "UNPAID");
            try (PreparedStatement ps = c.prepareStatement("UPDATE vehicles SET soc = ? WHERE id = ?")) {
                ps.setDouble(1, endSoc);
                ps.setInt(2, vehicleId);
                ps.executeUpdate();
            }
            return id;
        }
    }

    private static int insertSession(Connection c, int userId, int vehicleId, int stationId, LocalDateTime date,
                                     double startSoc, double endSoc, double energyKwh, double cost, String status) throws SQLException {
        String sql = "INSERT INTO charging_sessions (user_id, vehicle_id, station_id, session_date, start_soc, end_soc,"
                + " energy_kwh, cost, status) VALUES (?,?,?,?,?,?,?,?,?)";
        try (PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, userId);
            ps.setInt(2, vehicleId);
            ps.setInt(3, stationId);
            ps.setTimestamp(4, Timestamp.valueOf(date));
            ps.setDouble(5, startSoc);
            ps.setDouble(6, endSoc);
            ps.setDouble(7, energyKwh);
            ps.setDouble(8, cost);
            ps.setString(9, status);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return keys.getInt(1);
            }
        }
    }

    /** One driver's history, oldest first (a JOIN of four tables). */
    public static List<SessionRecord> historyOf(int userId) throws SQLException {
        return query(SELECT_JOINED + " WHERE s.user_id = ? ORDER BY s.session_date, s.id", userId);
    }

    /** Every driver's sessions (used by the admin reports). */
    public static List<SessionRecord> listAll() throws SQLException {
        return query(SELECT_JOINED + " ORDER BY s.session_date, s.id", -1);
    }

    public static SessionRecord getById(int id) throws SQLException {
        List<SessionRecord> list = query(SELECT_JOINED + " WHERE s.id = ?", id);
        return list.isEmpty() ? null : list.get(0);
    }

    private static List<SessionRecord> query(String sql, int param) throws SQLException {
        List<SessionRecord> list = new ArrayList<>();
        try (Connection c = Db.get(); PreparedStatement ps = c.prepareStatement(sql)) {
            if (param >= 0) ps.setInt(1, param);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(read(rs));
                }
            }
        }
        return list;
    }
}
