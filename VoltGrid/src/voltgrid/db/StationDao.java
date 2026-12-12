package voltgrid.db;

import voltgrid.model.Station;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** MEMBER 2 - SQL for the stations table: CRUD (Create, Read, Update, Delete). */
public class StationDao {

    /**
     * READ (all rows). Four SUBQUERIES add live values to every station:
     * average rating, number of reviews, bookings running right now, and bookings starting in the next 3 hours.
     */
    private static final String SELECT_WITH_STATS =
            "SELECT st.*,"
            + " COALESCE((SELECT AVG(r.rating) FROM reviews r WHERE r.station_id = st.id), 0) AS avg_rating,"
            + " (SELECT COUNT(*) FROM reviews r WHERE r.station_id = st.id) AS review_count,"
            + " (SELECT COUNT(*) FROM bookings b WHERE b.station_id = st.id AND b.status = 'ACTIVE'"
            + "     AND b.start_time <= ? AND b.end_time > ?) AS booked_now,"
            + " (SELECT COUNT(*) FROM bookings b WHERE b.station_id = st.id AND b.status = 'ACTIVE'"
            + "     AND b.start_time > ? AND b.start_time <= ?) AS coming_soon"
            + " FROM stations st";

    private static Station read(ResultSet rs) throws SQLException {
        return new Station(rs.getInt("id"), rs.getString("name"), rs.getString("city"), rs.getString("type"),
                rs.getInt("ports"), rs.getDouble("power_kw"), rs.getDouble("price_per_kwh"),
                rs.getDouble("distance_km"), rs.getBoolean("available"),
                rs.getDouble("avg_rating"), rs.getInt("review_count"), rs.getInt("booked_now"), rs.getInt("coming_soon"));
    }

    public static List<Station> listAll() throws SQLException {
        List<Station> list = new ArrayList<>();
        LocalDateTime now = LocalDateTime.now();
        try (Connection c = Db.get(); PreparedStatement ps = c.prepareStatement(SELECT_WITH_STATS + " ORDER BY st.id")) {
            ps.setTimestamp(1, Timestamp.valueOf(now));
            ps.setTimestamp(2, Timestamp.valueOf(now));
            ps.setTimestamp(3, Timestamp.valueOf(now));
            ps.setTimestamp(4, Timestamp.valueOf(now.plusHours(3)));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(read(rs));
                }
            }
        }
        return list;
    }

    /** READ (one row). Returns null when the id does not exist. */
    public static Station getById(int id) throws SQLException {
        for (Station s : listAll()) {
            if (s.getId() == id) return s;
        }
        return null;
    }

    public static boolean nameExists(String name) throws SQLException {
        try (Connection c = Db.get(); PreparedStatement ps = c.prepareStatement("SELECT COUNT(*) FROM stations WHERE LOWER(name) = LOWER(?)")) {
            ps.setString(1, name);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1) > 0;
            }
        }
    }

    /** CREATE. Returns the new id. */
    public static int add(String name, String city, String type, int ports, double powerKw, double price, double distanceKm) throws SQLException {
        String sql = "INSERT INTO stations (name, city, type, ports, power_kw, price_per_kwh, distance_km) VALUES (?,?,?,?,?,?,?)";
        try (Connection c = Db.get(); PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, name);
            ps.setString(2, city);
            ps.setString(3, type);
            ps.setInt(4, ports);
            ps.setDouble(5, powerKw);
            ps.setDouble(6, price);
            ps.setDouble(7, distanceKm);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return keys.getInt(1);                           // the auto-generated id
            }
        }
    }

    /** CREATE many (used by the CSV import): one batch inside one transaction, so all stations are saved or none. */
    public static void addAll(List<Station> stations) throws SQLException {
        String sql = "INSERT INTO stations (name, city, type, ports, power_kw, price_per_kwh, distance_km) VALUES (?,?,?,?,?,?,?)";
        try (Connection c = Db.get()) {
            c.setAutoCommit(false);
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                for (Station s : stations) {
                    ps.setString(1, s.getName());
                    ps.setString(2, s.getCity());
                    ps.setString(3, s.getType());
                    ps.setInt(4, s.getPorts());
                    ps.setDouble(5, s.getPowerKw());
                    ps.setDouble(6, s.getPricePerKwh());
                    ps.setDouble(7, s.getDistanceKm());
                    ps.addBatch();
                }
                ps.executeBatch();
                c.commit();
            } catch (SQLException e) {
                c.rollback();
                throw e;
            }
        }
    }

    /** UPDATE. Returns false if no station has this id. */
    public static boolean update(int id, double price, boolean available) throws SQLException {
        String sql = "UPDATE stations SET price_per_kwh = ?, available = ? WHERE id = ?";
        try (Connection c = Db.get(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setDouble(1, price);
            ps.setBoolean(2, available);
            ps.setInt(3, id);
            return ps.executeUpdate() > 0;                       // executeUpdate returns the number of rows changed
        }
    }

    /** UPDATE only the price. Returns false if no station has this id. */
    public static boolean updatePrice(int id, double price) throws SQLException {
        try (Connection c = Db.get(); PreparedStatement ps = c.prepareStatement("UPDATE stations SET price_per_kwh = ? WHERE id = ?")) {
            ps.setDouble(1, price);
            ps.setInt(2, id);
            return ps.executeUpdate() > 0;
        }
    }

    /** DELETE. Returns false if no station has this id. */
    public static boolean delete(int id) throws SQLException {
        try (Connection c = Db.get(); PreparedStatement ps = c.prepareStatement("DELETE FROM stations WHERE id = ?")) {
            ps.setInt(1, id);
            return ps.executeUpdate() > 0;
        }
    }
}
