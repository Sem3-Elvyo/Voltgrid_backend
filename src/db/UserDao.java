package voltgrid.db;

import voltgrid.model.Role;
import voltgrid.model.User;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * MEMBER 2 - DAO = Data Access Object: all SQL for the users table is here.
 * Topics: PreparedStatement, executeQuery vs executeUpdate, ResultSet, typed getters, try-with-resources.
 *
 * Why PreparedStatement and not Statement? The "?" placeholders are filled with setXxx(), so user text can
 * never change the SQL itself (this stops SQL injection) and the database can reuse the compiled query.
 */
public class UserDao {

    /** Turns the current row of a ResultSet into a User object (Java-object mapping). */
    private static User read(ResultSet rs) throws SQLException {
        return new User(rs.getInt("id"), rs.getString("name"), rs.getString("email"), rs.getString("password_hash"),
                Role.valueOf(rs.getString("role")), rs.getString("city"), rs.getDouble("wallet_balance"));
    }

    /** Returns the user, or null when the email is not in the table. */
    public static User findByEmail(String email) throws SQLException {
        String sql = "SELECT * FROM users WHERE email = ?";
        try (Connection c = Db.get(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, email);                              // parameter numbers start at 1
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? read(rs) : null;              // next() moves to the next row, false = no row
            }
        }
    }

    public static User findById(int id) throws SQLException {
        try (Connection c = Db.get(); PreparedStatement ps = c.prepareStatement("SELECT * FROM users WHERE id = ?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? read(rs) : null;
            }
        }
    }

    public static List<User> listAll() throws SQLException {
        List<User> list = new ArrayList<>();
        try (Connection c = Db.get();
             Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT * FROM users ORDER BY id")) {
            while (rs.next()) {
                list.add(read(rs));
            }
        }
        return list;
    }

    /** CREATE. Returns the new id. */
    public static int create(String name, String email, String passwordHash, Role role, String city) throws SQLException {
        String sql = "INSERT INTO users (name, email, password_hash, role, city, wallet_balance, created_at) VALUES (?,?,?,?,?,0,?)";
        try (Connection c = Db.get(); PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, name);
            ps.setString(2, email);
            ps.setString(3, passwordHash);
            ps.setString(4, role.name());
            ps.setString(5, city);
            ps.setTimestamp(6, Timestamp.valueOf(LocalDateTime.now()));
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return keys.getInt(1);                           // the auto-generated id
            }
        }
    }
}
