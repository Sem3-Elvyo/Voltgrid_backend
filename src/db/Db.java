package voltgrid.db;

import voltgrid.util.Config;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * MEMBER 2 - JDBC basics: driver, URL, DriverManager, Connection.
 * Also creates the database and the 9 tables. The settings come from config.properties.
 */
public class Db {
    // JDBC URL = jdbc:<database type>://<host>:<port>/<database name>
    private static String serverUrl() {
        return "jdbc:mysql://" + Config.get("db.host", "localhost") + ":" + Config.getInt("db.port", 3306) + "/";
    }

    private static final String OPTIONS = "?useSSL=false&allowPublicKeyRetrieval=true";

    private static String user() { return Config.get("db.user", "root"); }
    private static String pass() { return Config.get("db.password", ""); }
    public static String databaseName() { return Config.get("db.name", "voltgrid"); }

    /** Opens a new connection to our database. Callers close it using try-with-resources. */
    public static Connection get() throws SQLException {
        return DriverManager.getConnection(serverUrl() + databaseName() + OPTIONS, user(), pass());
    }

    /** Creates the database itself if it does not exist yet, so nobody has to type CREATE DATABASE by hand. */
    public static void ensureDatabase() throws SQLException {
        try (Connection c = DriverManager.getConnection(serverUrl() + OPTIONS, user(), pass());
             Statement st = c.createStatement()) {
            st.executeUpdate("CREATE DATABASE IF NOT EXISTS `" + databaseName() + "` CHARACTER SET utf8mb4");
        }
    }

    /** The 9 tables. Order matters: a table must exist before another table points to it (FOREIGN KEY). */
    private static final String[] TABLES = {
        "CREATE TABLE IF NOT EXISTS users ("
            + " id INT AUTO_INCREMENT PRIMARY KEY, name VARCHAR(100) NOT NULL, email VARCHAR(120) NOT NULL UNIQUE,"
            + " password_hash CHAR(64) NOT NULL, role VARCHAR(10) NOT NULL DEFAULT 'DRIVER', city VARCHAR(60) NOT NULL,"
            + " wallet_balance DECIMAL(10,2) NOT NULL DEFAULT 0, created_at DATETIME NOT NULL)",

        "CREATE TABLE IF NOT EXISTS vehicles ("
            + " id INT AUTO_INCREMENT PRIMARY KEY, user_id INT NOT NULL, model VARCHAR(80) NOT NULL,"
            + " plate VARCHAR(15) NOT NULL UNIQUE, battery_kwh DECIMAL(6,1) NOT NULL, max_kw DECIMAL(6,1) NOT NULL,"
            + " soc DECIMAL(5,2) NOT NULL,"
            + " FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE)",

        "CREATE TABLE IF NOT EXISTS stations ("
            + " id INT AUTO_INCREMENT PRIMARY KEY, name VARCHAR(100) NOT NULL UNIQUE, city VARCHAR(60) NOT NULL,"
            + " type VARCHAR(10) NOT NULL, ports INT NOT NULL DEFAULT 1, power_kw DECIMAL(6,1) NOT NULL,"
            + " price_per_kwh DECIMAL(6,2) NOT NULL, distance_km DECIMAL(6,1) NOT NULL, available TINYINT(1) NOT NULL DEFAULT 1)",

        "CREATE TABLE IF NOT EXISTS bookings ("
            + " id INT AUTO_INCREMENT PRIMARY KEY, user_id INT NOT NULL, station_id INT NOT NULL,"
            + " start_time DATETIME NOT NULL, end_time DATETIME NOT NULL, status VARCHAR(12) NOT NULL DEFAULT 'ACTIVE',"
            + " INDEX idx_booking_station (station_id, start_time),"
            + " FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,"
            + " FOREIGN KEY (station_id) REFERENCES stations(id) ON DELETE CASCADE)",

        // station_id and vehicle_id may become NULL (ON DELETE SET NULL): the history is kept when a station is deleted
        "CREATE TABLE IF NOT EXISTS charging_sessions ("
            + " id INT AUTO_INCREMENT PRIMARY KEY, user_id INT NOT NULL, vehicle_id INT NULL, station_id INT NULL,"
            + " session_date DATETIME NOT NULL, start_soc DECIMAL(5,2) NOT NULL, end_soc DECIMAL(5,2) NOT NULL,"
            + " energy_kwh DECIMAL(8,3) NOT NULL, cost DECIMAL(10,2) NOT NULL, status VARCHAR(12) NOT NULL,"
            + " FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,"
            + " FOREIGN KEY (vehicle_id) REFERENCES vehicles(id) ON DELETE SET NULL,"
            + " FOREIGN KEY (station_id) REFERENCES stations(id) ON DELETE SET NULL)",

        "CREATE TABLE IF NOT EXISTS wallet_transactions ("
            + " id INT AUTO_INCREMENT PRIMARY KEY, user_id INT NOT NULL, txn_type VARCHAR(10) NOT NULL,"
            + " amount DECIMAL(10,2) NOT NULL, balance_after DECIMAL(10,2) NOT NULL, note VARCHAR(120) NOT NULL,"
            + " created_at DATETIME NOT NULL,"
            + " FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE)",

        // every money movement: TOPUP, CHARGE or REFUND, by UPI / CARD / WALLET. Card numbers are never stored (only "Card ****1234").
        "CREATE TABLE IF NOT EXISTS payments ("
            + " id INT AUTO_INCREMENT PRIMARY KEY, user_id INT NOT NULL, session_id INT NULL, kind VARCHAR(10) NOT NULL,"
            + " method VARCHAR(10) NOT NULL, detail VARCHAR(40) NOT NULL, amount DECIMAL(10,2) NOT NULL,"
            + " discount DECIMAL(10,2) NOT NULL DEFAULT 0, promo VARCHAR(20) NULL, reference VARCHAR(30) NOT NULL UNIQUE,"
            + " status VARCHAR(10) NOT NULL, created_at DATETIME NOT NULL,"
            + " FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,"
            + " FOREIGN KEY (session_id) REFERENCES charging_sessions(id) ON DELETE SET NULL)",

        // one review per user per station (UNIQUE KEY); the rating must be 1..5 (CHECK)
        "CREATE TABLE IF NOT EXISTS reviews ("
            + " id INT AUTO_INCREMENT PRIMARY KEY, user_id INT NOT NULL, station_id INT NOT NULL, rating INT NOT NULL,"
            + " comment VARCHAR(200) NOT NULL, created_at DATETIME NOT NULL,"
            + " UNIQUE KEY one_review_per_user (user_id, station_id), CHECK (rating BETWEEN 1 AND 5),"
            + " FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,"
            + " FOREIGN KEY (station_id) REFERENCES stations(id) ON DELETE CASCADE)",

        "CREATE TABLE IF NOT EXISTS activity_log ("
            + " id INT AUTO_INCREMENT PRIMARY KEY, user_id INT NULL, action VARCHAR(30) NOT NULL,"
            + " details VARCHAR(200) NOT NULL, created_at DATETIME NOT NULL,"
            + " FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE SET NULL)"
    };

    private static final String[] TABLE_NAMES = {
        "activity_log", "reviews", "payments", "wallet_transactions", "charging_sessions", "bookings", "vehicles", "stations", "users"
    };

    public static void createTables() throws SQLException {
        try (Connection c = get(); Statement st = c.createStatement()) {
            for (String sql : TABLES) {
                st.executeUpdate(sql);               // CREATE/INSERT/UPDATE/DELETE use executeUpdate
            }
        }
    }

    /** Deletes all tables (children first) so demo data can be loaded again from zero. */
    public static void dropAll() throws SQLException {
        try (Connection c = get(); Statement st = c.createStatement()) {
            st.executeUpdate("SET FOREIGN_KEY_CHECKS = 0");
            for (String table : TABLE_NAMES) {
                st.executeUpdate("DROP TABLE IF EXISTS " + table);
            }
            st.executeUpdate("SET FOREIGN_KEY_CHECKS = 1");
        }
    }

    /** Drop everything, create the tables again and load the demo data. */
    public static void resetDemo() throws SQLException {
        dropAll();
        createTables();
        DemoData.seed();
    }

    public static int countRows(String table) throws SQLException {
        try (Connection c = get();
             Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM " + table)) {      // table name is ours, never user input
            rs.next();
            return rs.getInt(1);
        }
    }

    /** BATCH: add many rows, then send them to the database together. setObject picks the right type. */
    public static void batchInsert(Connection c, String sql, Object[][] rows) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            for (Object[] row : rows) {
                for (int i = 0; i < row.length; i++) {
                    ps.setObject(i + 1, row[i]);
                }
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }
}
