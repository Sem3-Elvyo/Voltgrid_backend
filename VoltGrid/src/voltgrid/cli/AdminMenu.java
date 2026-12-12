package voltgrid.cli;

import voltgrid.db.Db;
import voltgrid.db.LogDao;
import voltgrid.db.PaymentDao;
import voltgrid.db.SessionDao;
import voltgrid.db.UserDao;
import voltgrid.exception.VoltGridException;
import voltgrid.model.Booking;
import voltgrid.model.LogEntry;
import voltgrid.model.Payment;
import voltgrid.model.SessionRecord;
import voltgrid.model.Station;
import voltgrid.model.User;
import voltgrid.service.BookingService;
import voltgrid.service.FileService;
import voltgrid.service.PaymentService;
import voltgrid.service.Reports;
import voltgrid.service.StationService;
import voltgrid.util.Input;
import voltgrid.util.Pair;
import voltgrid.util.TextUtil;

import java.io.IOException;
import java.sql.SQLException;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** MEMBER 2 / 3 / 4 - the admin panel: station CRUD, file import and backup, reports, users and the log. */
public class AdminMenu {

    public static void run(User admin) {
        System.out.println("Welcome, " + admin.getName() + " (admin).");
        while (true) {
            System.out.println();
            System.out.println(" 1) Add station                 7) Reports (streams)");
            System.out.println(" 2) Change price / availability 8) All drivers");
            System.out.println(" 3) Delete station              9) All upcoming reservations");
            System.out.println(" 4) Import stations from CSV   10) Activity log");
            System.out.println(" 5) Bulk price update (file)   11) Backup to files");
            System.out.println(" 6) Export stations to CSV     12) Reset demo data");
            System.out.println("13) Refund a session           14) Payments report / export");
            System.out.println(" 0) Log out");
            int choice = Input.integer("> ", 0, 14);
            try {
                switch (choice) {
                    case 1: addStation(admin); break;
                    case 2: changeStation(admin); break;
                    case 3: deleteStation(admin); break;
                    case 4: importStations(admin); break;
                    case 5: priceFile(admin); break;
                    case 6: System.out.println("Saved " + FileService.exportStationsCsv(StationService.list(), FileService.EXPORT_DIR + "/stations.csv")
                            + " stations to exports/stations.csv"); break;
                    case 7: reports(); break;
                    case 8: drivers(); break;
                    case 9: upcoming(); break;
                    case 10: log(); break;
                    case 11: System.out.println("Backup saved in " + FileService.backupAll()); break;
                    case 12:
                        if (Input.yesNo("This deletes ALL data and loads the demo data again. Sure?")) {
                            Db.resetDemo();
                            System.out.println("Demo data loaded. Please log in again.");
                            return;
                        }
                        break;
                    case 13: refund(admin); break;
                    case 14: payments(); break;
                    default: return;
                }
            } catch (SQLException e) {
                System.out.println("Database error: " + e.getMessage());
            } catch (IOException e) {
                System.out.println("File error: " + e.getMessage());
            } catch (VoltGridException e) {
                System.out.println(e.getMessage());
            }
        }
    }

    private static Station pick() throws SQLException {
        List<Station> list = StationService.list();
        Main.printStations(list);
        int id = Input.integer("Station ID (0 = back): ", 0, Integer.MAX_VALUE);
        if (id == 0) return null;
        Station s = StationService.get(id);
        if (s == null) System.out.println("No station with that ID.");
        return s;
    }

    private static void addStation(User admin) throws SQLException, VoltGridException {
        String name = Input.line("Name: ");
        String city = Input.line("City: ");
        String type = Input.line("Type (AC or DC): ");
        int ports = Input.integer("Ports: ", 1, 20);
        double power = Input.decimal("Power kW: ", 1, 400, null);
        double price = Input.decimal("Price per kWh: ", 1, 200, null);
        double dist = Input.decimal("Distance km: ", 0, 500, null);
        int id = StationService.add(admin.getId(), name, city, type, ports, power, price, dist);
        System.out.println("Added station #" + id + ".");
    }

    private static void changeStation(User admin) throws SQLException, VoltGridException {
        Station s = pick();
        if (s == null) return;
        double price = Input.decimal("New price per kWh [" + s.getPricePerKwh() + "]: ", 1, 200, s.getPricePerKwh());
        boolean available = Input.yesNo("Available?");
        StationService.update(admin.getId(), s.getId(), price, available);
        System.out.println("Updated.");
    }

    private static void deleteStation(User admin) throws SQLException, VoltGridException {
        Station s = pick();
        if (s == null) return;
        if (Input.yesNo("Delete " + s.getName() + "? (history is kept)")) {
            StationService.delete(admin.getId(), s.getId());
            System.out.println("Deleted.");
        }
    }

    private static void importStations(User admin) throws IOException, SQLException {
        String path = pathOrDefault("CSV file [data/new_stations.csv]: ", "data/new_stations.csv");
        FileService.ImportResult r = FileService.importStationsCsv(path);
        System.out.println(r.accepted + " station(s) imported, " + r.errors.size() + " line(s) rejected.");
        r.errors.forEach(e -> System.out.println("  rejected: " + e));                   // lambda + forEach
        LogDao.add(admin.getId(), "IMPORT", r.accepted + " stations from " + path);
    }

    private static void priceFile(User admin) throws IOException, SQLException {
        String path = pathOrDefault("Price file [data/price_updates.txt]: ", "data/price_updates.txt");
        FileService.ImportResult r = FileService.applyPriceFile(path);
        System.out.println(r.accepted + " price(s) updated, " + r.errors.size() + " problem(s).");
        r.errors.forEach(e -> System.out.println("  problem: " + e));
        LogDao.add(admin.getId(), "PRICE_FILE", r.accepted + " prices from " + path);
    }

    private static String pathOrDefault(String prompt, String def) {
        String p = Input.line(prompt);
        return p.isEmpty() ? def : p;
    }

    private static void reports() throws SQLException {
        List<SessionRecord> all = SessionDao.listAll();
        System.out.println(String.format("Sessions: %d | Energy: %.2f kWh | Revenue: Rs.%.2f", all.size(), Reports.totalEnergy(all), Reports.totalRevenue(all)));
        System.out.println("Status counts: " + Reports.statusCounts(all));
        System.out.println("Revenue by station (top 5):");
        for (Pair<String, Double> p : Reports.revenueByStation(all).stream().limit(5).collect(Collectors.toList())) {
            System.out.println(String.format("  %-28s Rs.%9.2f", p.getFirst(), p.getSecond()));
        }
        System.out.println("Top spenders:");
        for (Pair<String, Double> p : Reports.topSpenders(all, 3)) {
            System.out.println(String.format("  %-28s Rs.%9.2f", p.getFirst(), p.getSecond()));
        }
        int[] hours = Reports.sessionsByHour(all);
        int busiest = 0;
        for (int h = 1; h < 24; h++) if (hours[h] > hours[busiest]) busiest = h;
        System.out.println("Busiest start hour: " + busiest + ":00 (" + hours[busiest] + " sessions)");
    }

    private static void refund(User admin) throws SQLException, VoltGridException, IOException {
        int id = Input.integer("Session # to refund (0 = back): ", 0, Integer.MAX_VALUE);
        if (id == 0) return;
        SessionRecord r = SessionDao.getById(id);
        if (r == null) {
            System.out.println("Session " + id + " does not exist.");
            return;
        }
        System.out.println(String.format("Session #%d: %s at %s, Rs.%.2f, status %s", r.getId(), r.getUserName(), r.getStationName(), r.getCost(), r.getStatus()));
        if (Input.yesNo("Refund this amount to the driver's wallet?")) {
            Payment p = PaymentService.refund(admin, id);
            System.out.println("[SUCCESS] Refunded " + TextUtil.money(p.getAmount()) + ". Receipt: receipts/payment_" + p.getReference() + ".csv");
        }
    }

    private static void payments() throws SQLException, IOException {
        List<Payment> all = PaymentDao.all();
        System.out.println("Payments: " + all.size() + " | failed: " + Reports.failedPayments(all)
                + String.format(" | refunded: Rs.%.2f | discounts given: Rs.%.2f", Reports.refundTotal(all), Reports.discountTotal(all)));
        System.out.println("Money collected by method:");
        for (Pair<String, Double> p : Reports.amountByMethod(all)) {
            System.out.println(String.format("  %-8s Rs.%10.2f", p.getFirst(), p.getSecond()));
        }
        if (Input.yesNo("Export all payments to exports/payments.csv?")) {
            System.out.println("Saved " + FileService.exportPaymentsCsv(all, FileService.EXPORT_DIR + "/payments.csv") + " rows.");
        }
    }

    private static void drivers() throws SQLException {
        List<User> sorted = UserDao.listAll().stream()
                .filter(u -> !u.isAdmin())
                .sorted(Comparator.comparingDouble(User::getWalletBalance).reversed())      // richest wallet first
                .collect(Collectors.toList());
        for (User u : sorted) {
            System.out.println(String.format("#%-3d %-18s %-24s %-11s wallet %s", u.getId(), u.getName(), u.getEmail(), u.getCity(), TextUtil.money(u.getWalletBalance())));
        }
    }

    private static void upcoming() throws SQLException {
        List<Booking> list = BookingService.allUpcoming();
        if (list.isEmpty()) System.out.println("No upcoming reservations.");
        for (Booking b : list) {
            System.out.println(String.format("#%-4d %-16s %-27s %s -> %s", b.getId(), b.getUserName(), b.getStationName(),
                    b.getStart().format(Input.FORMAT), b.getEnd().format(Input.FORMAT)));
        }
    }

    private static void log() throws SQLException, IOException {
        List<LogEntry> list = LogDao.recent(15);
        for (LogEntry e : list) {
            System.out.println(String.format("%s  %-16s %-14s %s", e.getTime().format(Input.FORMAT), e.getUserName(), e.getAction(), e.getDetails()));
        }
        if (Input.yesNo("Export the last 1000 log lines to exports/activity_log.txt?")) {
            System.out.println("Saved " + FileService.exportLog(LogDao.recent(1000), FileService.EXPORT_DIR + "/activity_log.txt") + " lines.");
        }
    }
}
