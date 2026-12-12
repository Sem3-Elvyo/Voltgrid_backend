package voltgrid.db;

import voltgrid.model.LogEntry;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** MEMBER 2 - SQL for the activity log: every important action leaves one row (who, what, when). */
public class LogDao {

    /**
     * Writes one log row. A problem with the log must never break the real action,
     * so SQL errors are only printed here (they are not thrown).
     * userId 0 means "nobody" (stored as NULL).
     */
    public static void add(int userId, String action, String details) {
        String sql = "INSERT INTO activity_log (user_id, action, details, created_at) VALUES (?,?,?,?)";
        try (Connection c = Db.get(); PreparedStatement ps = c.prepareStatement(sql)) {
            if (userId > 0) ps.setInt(1, userId);
            else ps.setNull(1, java.sql.Types.INTEGER);
            ps.setString(2, action);
            ps.setString(3, details.length() > 200 ? details.substring(0, 200) : details);
            ps.setTimestamp(4, Timestamp.valueOf(LocalDateTime.now()));
            ps.executeUpdate();
        } catch (SQLException e) {
            System.out.println("[WARN] Could not write the activity log: " + e.getMessage());
        }
    }

    /** The newest rows first. */
    public static List<LogEntry> recent(int limit) throws SQLException {
        String sql = "SELECT l.*, u.name AS user_name FROM activity_log l LEFT JOIN users u ON u.id = l.user_id"
                + " ORDER BY l.created_at DESC, l.id DESC LIMIT ?";
        List<LogEntry> list = new ArrayList<>();
        try (Connection c = Db.get(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, limit);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String who = rs.getString("user_name");
                    list.add(new LogEntry(rs.getInt("id"), who == null ? "(system)" : who, rs.getString("action"),
                            rs.getString("details"), rs.getTimestamp("created_at").toLocalDateTime()));
                }
            }
        }
        return list;
    }
}
