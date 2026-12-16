package voltgrid.db;

import voltgrid.model.WalletTxn;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** MEMBER 2 - SQL for the wallet: the balance lives in users, every movement is a row in wallet_transactions. */
public class WalletDao {

    public static double balance(int userId) throws SQLException {
        try (Connection c = Db.get(); PreparedStatement ps = c.prepareStatement("SELECT wallet_balance FROM users WHERE id = ?")) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getDouble(1) : 0;
            }
        }
    }

    /** Reads the balance using a connection that is already open (so it sees the uncommitted change). */
    static double balanceIn(Connection c, int userId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT wallet_balance FROM users WHERE id = ?")) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getDouble(1);
            }
        }
    }

    /** Inserts one ledger row using a connection that is already open (part of a bigger transaction). */
    static void addTxn(Connection c, int userId, String type, double amount, double balanceAfter, String note) throws SQLException {
        String sql = "INSERT INTO wallet_transactions (user_id, txn_type, amount, balance_after, note, created_at) VALUES (?,?,?,?,?,?)";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ps.setString(2, type);
            ps.setDouble(3, amount);
            ps.setDouble(4, balanceAfter);
            ps.setString(5, note);
            ps.setTimestamp(6, Timestamp.valueOf(LocalDateTime.now()));
            ps.executeUpdate();
        }
    }

    /** Newest first. */
    public static List<WalletTxn> transactions(int userId) throws SQLException {
        String sql = "SELECT * FROM wallet_transactions WHERE user_id = ? ORDER BY created_at DESC, id DESC";
        List<WalletTxn> list = new ArrayList<>();
        try (Connection c = Db.get(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(new WalletTxn(rs.getInt("id"), rs.getString("txn_type"), rs.getDouble("amount"),
                            rs.getDouble("balance_after"), rs.getString("note"), rs.getTimestamp("created_at").toLocalDateTime()));
                }
            }
        }
        return list;
    }
}
