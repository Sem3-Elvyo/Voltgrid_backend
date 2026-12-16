package voltgrid.db;

import voltgrid.exception.InsufficientBalanceException;
import voltgrid.exception.VoltGridException;
import voltgrid.model.Payment;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * MEMBER 2 - SQL for payments. Every money movement is ONE JDBC TRANSACTION:
 * wallet balance + wallet transaction + payment row (+ session status) are saved together or not at all.
 */
public class PaymentDao {
    private static int counter = 0;

    /** Unique receipt number like VG2612121530450007 (VG + date and time + a running number). */
    public static synchronized String newReference() {
        counter = (counter + 1) % 10000;
        return "VG" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyMMddHHmmss")) + String.format("%04d", counter);
    }

    private static final String SELECT = "SELECT p.*, u.name AS user_name FROM payments p JOIN users u ON u.id = p.user_id";

    private static Payment read(ResultSet rs) throws SQLException {
        return new Payment(rs.getInt("id"), rs.getInt("user_id"), rs.getString("user_name"), rs.getInt("session_id"),
                rs.getString("kind"), rs.getString("method"), rs.getString("detail"), rs.getDouble("amount"),
                rs.getDouble("discount"), rs.getString("promo"), rs.getString("reference"), rs.getString("status"),
                rs.getTimestamp("created_at").toLocalDateTime());
    }

    /** Inserts one payment row on a connection that is already open (it is part of a bigger transaction). */
    static void insert(Connection c, int userId, int sessionId, String kind, String method, String detail, double amount,
                       double discount, String promo, String reference, String status) throws SQLException {
        String sql = "INSERT INTO payments (user_id, session_id, kind, method, detail, amount, discount, promo, reference, status, created_at)"
                + " VALUES (?,?,?,?,?,?,?,?,?,?,?)";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, userId);
            if (sessionId > 0) ps.setInt(2, sessionId);
            else ps.setNull(2, Types.INTEGER);
            ps.setString(3, kind);
            ps.setString(4, method);
            ps.setString(5, detail);
            ps.setDouble(6, amount);
            ps.setDouble(7, discount);
            if (promo == null || promo.isEmpty()) ps.setNull(8, Types.VARCHAR);
            else ps.setString(8, promo);
            ps.setString(9, reference);
            ps.setString(10, status);
            ps.setTimestamp(11, Timestamp.valueOf(LocalDateTime.now()));
            ps.executeUpdate();
        }
    }

    /** A declined payment is still written to the table (status FAILED) so the history is honest. */
    public static void recordFailed(int userId, String kind, String method, String detail, double amount) throws SQLException {
        try (Connection c = Db.get()) {
            insert(c, userId, 0, kind, method, detail, amount, 0, null, newReference(), "FAILED");
        }
    }

    /** TOP-UP TRANSACTION: add money to the wallet + wallet transaction + payment row. */
    public static Payment topUp(int userId, double amount, String method, String detail) throws SQLException {
        String reference = newReference();
        try (Connection c = Db.get()) {
            c.setAutoCommit(false);
            try {
                try (PreparedStatement ps = c.prepareStatement("UPDATE users SET wallet_balance = wallet_balance + ? WHERE id = ?")) {
                    ps.setDouble(1, amount);
                    ps.setInt(2, userId);
                    ps.executeUpdate();
                }
                WalletDao.addTxn(c, userId, "TOPUP", amount, WalletDao.balanceIn(c, userId), "Top-up by " + method + " (" + reference + ")");
                insert(c, userId, 0, "TOPUP", method, detail, amount, 0, null, reference, "SUCCESS");
                c.commit();
            } catch (SQLException e) {
                c.rollback();
                throw e;
            }
        }
        return findByReference(reference);
    }

    /**
     * PAY-LATER TRANSACTION: a session that ended UNPAID (wallet was empty) is paid now.
     * With WALLET the money is taken from the wallet, with UPI/CARD it is paid directly.
     */
    public static Payment settleUnpaid(int userId, int sessionId, String method, String detail)
            throws SQLException, VoltGridException {
        String reference = newReference();
        try (Connection c = Db.get()) {
            c.setAutoCommit(false);
            try {
                double cost;
                String station;
                try (PreparedStatement ps = c.prepareStatement(
                        "SELECT s.user_id, s.status, s.cost, COALESCE(st.name, '(deleted station)') AS station"
                        + " FROM charging_sessions s LEFT JOIN stations st ON st.id = s.station_id WHERE s.id = ? FOR UPDATE")) {
                    ps.setInt(1, sessionId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next() || rs.getInt("user_id") != userId) throw new VoltGridException("That is not one of your sessions.");
                        if (!rs.getString("status").equals("UNPAID")) throw new VoltGridException("This session is not waiting for payment.");
                        cost = rs.getDouble("cost");
                        station = rs.getString("station");
                    }
                }
                if (method.equals("WALLET")) {
                    try (PreparedStatement ps = c.prepareStatement(
                            "UPDATE users SET wallet_balance = wallet_balance - ? WHERE id = ? AND wallet_balance >= ?")) {
                        ps.setDouble(1, cost);
                        ps.setInt(2, userId);
                        ps.setDouble(3, cost);
                        if (ps.executeUpdate() == 0) throw new InsufficientBalanceException(cost, WalletDao.balanceIn(c, userId));
                    }
                    WalletDao.addTxn(c, userId, "CHARGE", -cost, WalletDao.balanceIn(c, userId), "Paid session #" + sessionId + " at " + station);
                }
                try (PreparedStatement ps = c.prepareStatement("UPDATE charging_sessions SET status = 'COMPLETED' WHERE id = ?")) {
                    ps.setInt(1, sessionId);
                    ps.executeUpdate();
                }
                insert(c, userId, sessionId, "CHARGE", method, detail, cost, 0, null, reference, "SUCCESS");
                c.commit();
            } catch (SQLException | VoltGridException e) {
                c.rollback();
                throw e;
            }
        }
        return findByReference(reference);
    }

    /** REFUND TRANSACTION (admin): give the money of a paid session back to the wallet and mark the session REFUNDED. */
    public static Payment refund(int sessionId) throws SQLException, VoltGridException {
        String reference = newReference();
        try (Connection c = Db.get()) {
            c.setAutoCommit(false);
            try {
                int userId;
                double cost;
                try (PreparedStatement ps = c.prepareStatement("SELECT user_id, status, cost FROM charging_sessions WHERE id = ? FOR UPDATE")) {
                    ps.setInt(1, sessionId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) throw new VoltGridException("Session " + sessionId + " does not exist.");
                        String status = rs.getString("status");
                        if (status.equals("REFUNDED")) throw new VoltGridException("This session was already refunded.");
                        if (status.equals("UNPAID")) throw new VoltGridException("This session was never paid, so there is nothing to refund.");
                        userId = rs.getInt("user_id");
                        cost = rs.getDouble("cost");
                    }
                }
                try (PreparedStatement ps = c.prepareStatement("UPDATE users SET wallet_balance = wallet_balance + ? WHERE id = ?")) {
                    ps.setDouble(1, cost);
                    ps.setInt(2, userId);
                    ps.executeUpdate();
                }
                WalletDao.addTxn(c, userId, "REFUND", cost, WalletDao.balanceIn(c, userId), "Refund for session #" + sessionId);
                try (PreparedStatement ps = c.prepareStatement("UPDATE charging_sessions SET status = 'REFUNDED' WHERE id = ?")) {
                    ps.setInt(1, sessionId);
                    ps.executeUpdate();
                }
                insert(c, userId, sessionId, "REFUND", "WALLET", "refund to wallet", cost, 0, null, reference, "SUCCESS");
                c.commit();
            } catch (SQLException | VoltGridException e) {
                c.rollback();
                throw e;
            }
        }
        return findByReference(reference);
    }

    // ---------------------------------------------------------------- reading

    private static List<Payment> query(String sql, Object param) throws SQLException {
        List<Payment> list = new ArrayList<>();
        try (Connection c = Db.get(); PreparedStatement ps = c.prepareStatement(sql)) {
            if (param != null) ps.setObject(1, param);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(read(rs));
                }
            }
        }
        return list;
    }

    /** Newest first. */
    public static List<Payment> byUser(int userId) throws SQLException {
        return query(SELECT + " WHERE p.user_id = ? ORDER BY p.created_at DESC, p.id DESC", userId);
    }

    public static List<Payment> all() throws SQLException {
        return query(SELECT + " ORDER BY p.created_at DESC, p.id DESC", null);
    }

    public static Payment findByReference(String reference) throws SQLException {
        List<Payment> list = query(SELECT + " WHERE p.reference = ?", reference);
        return list.isEmpty() ? null : list.get(0);
    }

    /** The successful CHARGE payment of a session (or null). */
    public static Payment findBySession(int sessionId) throws SQLException {
        List<Payment> list = query(SELECT + " WHERE p.session_id = ? AND p.kind = 'CHARGE' AND p.status = 'SUCCESS' ORDER BY p.id DESC", sessionId);
        return list.isEmpty() ? null : list.get(0);
    }

    /** Money a driver has paid for charging, minus refunds. Decides the membership tier. */
    public static double lifetimeSpend(int userId) throws SQLException {
        String sql = "SELECT COALESCE(SUM(CASE kind WHEN 'CHARGE' THEN amount WHEN 'REFUND' THEN -amount ELSE 0 END), 0)"
                + " FROM payments WHERE user_id = ? AND status = 'SUCCESS'";
        try (Connection c = Db.get(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getDouble(1);
            }
        }
    }

    /** Has this driver already used this promo code? (one use per driver) */
    public static boolean promoUsed(int userId, String code) throws SQLException {
        try (Connection c = Db.get(); PreparedStatement ps = c.prepareStatement("SELECT COUNT(*) FROM payments WHERE user_id = ? AND promo = ?")) {
            ps.setInt(1, userId);
            ps.setString(2, code);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1) > 0;
            }
        }
    }

    /** Sessions of this driver that still wait for payment. */
    public static int unpaidCount(int userId) throws SQLException {
        try (Connection c = Db.get(); PreparedStatement ps = c.prepareStatement("SELECT COUNT(*) FROM charging_sessions WHERE user_id = ? AND status = 'UNPAID'")) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }
}
