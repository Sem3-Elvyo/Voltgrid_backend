package voltgrid.db;

import voltgrid.model.Vehicle;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/** MEMBER 2 - SQL for the vehicles table (one user, many cars: a ONE-TO-MANY relation). */
public class VehicleDao {

    private static Vehicle read(ResultSet rs) throws SQLException {
        return new Vehicle(rs.getInt("id"), rs.getInt("user_id"), rs.getString("model"), rs.getString("plate"),
                rs.getDouble("battery_kwh"), rs.getDouble("max_kw"), rs.getDouble("soc"));
    }

    public static List<Vehicle> listByUser(int userId) throws SQLException {
        List<Vehicle> list = new ArrayList<>();
        try (Connection c = Db.get(); PreparedStatement ps = c.prepareStatement("SELECT * FROM vehicles WHERE user_id = ? ORDER BY id")) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(read(rs));
                }
            }
        }
        return list;
    }

    public static Vehicle findById(int id) throws SQLException {
        try (Connection c = Db.get(); PreparedStatement ps = c.prepareStatement("SELECT * FROM vehicles WHERE id = ?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? read(rs) : null;
            }
        }
    }

    public static boolean plateExists(String plate) throws SQLException {
        try (Connection c = Db.get(); PreparedStatement ps = c.prepareStatement("SELECT COUNT(*) FROM vehicles WHERE plate = ?")) {
            ps.setString(1, plate);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1) > 0;
            }
        }
    }

    public static int add(int userId, String model, String plate, double batteryKwh, double maxKw, double soc) throws SQLException {
        String sql = "INSERT INTO vehicles (user_id, model, plate, battery_kwh, max_kw, soc) VALUES (?,?,?,?,?,?)";
        try (Connection c = Db.get(); PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, userId);
            ps.setString(2, model);
            ps.setString(3, plate);
            ps.setDouble(4, batteryKwh);
            ps.setDouble(5, maxKw);
            ps.setDouble(6, soc);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return keys.getInt(1);
            }
        }
    }

    /** Deletes only if the car belongs to this user. Returns false when nothing was deleted. */
    public static boolean delete(int userId, int vehicleId) throws SQLException {
        try (Connection c = Db.get(); PreparedStatement ps = c.prepareStatement("DELETE FROM vehicles WHERE id = ? AND user_id = ?")) {
            ps.setInt(1, vehicleId);
            ps.setInt(2, userId);
            return ps.executeUpdate() > 0;
        }
    }

    public static void updateSoc(int vehicleId, double soc) throws SQLException {
        try (Connection c = Db.get(); PreparedStatement ps = c.prepareStatement("UPDATE vehicles SET soc = ? WHERE id = ?")) {
            ps.setDouble(1, Math.max(0, Math.min(100, soc)));    // keep between 0 and 100
            ps.setInt(2, vehicleId);
            ps.executeUpdate();
        }
    }
}
