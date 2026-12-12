package voltgrid.db;

import voltgrid.model.Review;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** MEMBER 2 - SQL for reviews. */
public class ReviewDao {

    /** Insert, or UPDATE the old review when this user already reviewed this station (UNIQUE KEY + ON DUPLICATE KEY). */
    public static void save(int userId, int stationId, int rating, String comment) throws SQLException {
        String sql = "INSERT INTO reviews (user_id, station_id, rating, comment, created_at) VALUES (?,?,?,?,?)"
                + " ON DUPLICATE KEY UPDATE rating = VALUES(rating), comment = VALUES(comment), created_at = VALUES(created_at)";
        try (Connection c = Db.get(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ps.setInt(2, stationId);
            ps.setInt(3, rating);
            ps.setString(4, comment);
            ps.setTimestamp(5, Timestamp.valueOf(LocalDateTime.now()));
            ps.executeUpdate();
        }
    }

    /** Has this driver charged at this station at least once? Only then they may review it. */
    public static boolean hasCharged(int userId, int stationId) throws SQLException {
        String sql = "SELECT COUNT(*) FROM charging_sessions WHERE user_id = ? AND station_id = ?";
        try (Connection c = Db.get(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ps.setInt(2, stationId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1) > 0;
            }
        }
    }

    public static List<Review> forStation(int stationId) throws SQLException {
        String sql = "SELECT r.*, u.name AS user_name, st.name AS station_name FROM reviews r"
                + " JOIN users u ON u.id = r.user_id JOIN stations st ON st.id = r.station_id"
                + " WHERE r.station_id = ? ORDER BY r.created_at DESC, r.id DESC";
        List<Review> list = new ArrayList<>();
        try (Connection c = Db.get(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, stationId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(new Review(rs.getInt("id"), rs.getInt("station_id"), rs.getString("station_name"),
                            rs.getString("user_name"), rs.getInt("rating"), rs.getString("comment"),
                            rs.getTimestamp("created_at").toLocalDateTime()));
                }
            }
        }
        return list;
    }
}
