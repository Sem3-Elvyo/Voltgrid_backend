package voltgrid.cli;

import voltgrid.db.Db;
import voltgrid.db.DemoData;
import voltgrid.db.PaymentDao;
import voltgrid.db.ReviewDao;
import voltgrid.db.SessionDao;
import voltgrid.db.UserDao;
import voltgrid.db.VehicleDao;
import voltgrid.db.WalletDao;
import voltgrid.exception.InsufficientBalanceException;
import voltgrid.exception.VoltGridException;
import voltgrid.model.Booking;
import voltgrid.model.Charger;
import voltgrid.model.Payment;
import voltgrid.model.Review;
import voltgrid.model.SessionRecord;
import voltgrid.model.Station;
import voltgrid.model.User;
import voltgrid.model.Vehicle;
import voltgrid.model.WalletTxn;
import voltgrid.pricing.CostCalculator;
import voltgrid.pricing.Tariff;
import voltgrid.service.AuthService;
import voltgrid.service.BookingService;
import voltgrid.service.ChargingSession;
import voltgrid.service.FileService;
import voltgrid.service.Recommender;
import voltgrid.service.ReviewService;
import voltgrid.service.Reports;
import voltgrid.service.StationCatalog;
import voltgrid.service.StationService;
import voltgrid.service.VehicleService;
import voltgrid.service.PayInfo;
import voltgrid.service.PaymentService;
import voltgrid.service.PromoService;
import voltgrid.util.Input;
import voltgrid.util.Lists;
import voltgrid.util.Pair;
import voltgrid.util.TextUtil;

import java.io.IOException;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;

/**
 * VoltGrid - EV charging reservation and simulator (terminal + MySQL).
 * MEMBER 4: login and the driver menu. Every option calls the class of the member who owns that feature.
 * Run the web version instead with voltgrid.web.WebApp (same services, a browser instead of this menu).
 */
public class Main {
    private static User user;
    private static Vehicle car;                                    // the car used for charging and estimates
    private static final Deque<Station> RECENT = new ArrayDeque<>();   // DEQUE: recently viewed stations (newest first)

    public static void main(String[] args) {
        try {
            Db.ensureDatabase();
            Db.createTables();
            if (Db.countRows("users") == 0
                    && Input.yesNo("Database is empty. Load demo data (13 users, 14 cars, 16 stations, history)?")) {
                DemoData.seed();
            }
            Runtime.getRuntime().addShutdownHook(new Thread(ChargingSession::stopAll));   // save running sessions on Ctrl+C
            System.out.println("=== VoltGrid: EV charging and reservations ===");
            while (true) {
                if (!welcome()) break;
                if (user.isAdmin()) AdminMenu.run(user);
                else menu();
                ChargingSession.stopAll();
                user = null;
                car = null;
            }
            System.out.println("Bye!");
        } catch (SQLException e) {
            System.out.println("Database error: " + e.getMessage());
            System.out.println("Check: MySQL is running, config.properties is correct, and the connector jar is in lib/");
        }
    }

    // ---------------------------------------------------------------- login / register

    /** Returns false when the user chooses to quit. */
    private static boolean welcome() throws SQLException {
        while (true) {
            System.out.println("\n1) Log in   2) Register   0) Quit");
            System.out.println("   demo driver: demo@voltgrid.com / demo123    admin: admin@voltgrid.com / admin123");
            int c = Input.integer("> ", 0, 2);
            if (c == 0) return false;
            try {
                if (c == 1) {
                    String email = Input.line("Email: ");
                    if (!TextUtil.isValidEmail(email)) {
                        System.out.println("  That does not look like an email address.");
                        continue;
                    }
                    user = AuthService.login(email, Input.line("Password: "));
                } else {
                    user = AuthService.register(Input.line("Name: "), Input.line("Email: "),
                            Input.line("Password (6+ chars, letter + digit): "), Input.line("City: "));
                }
            } catch (VoltGridException e) {
                System.out.println("  " + e.getMessage());
                continue;
            }
            List<Vehicle> cars = VehicleDao.listByUser(user.getId());
            car = cars.isEmpty() ? null : cars.get(0);
            System.out.println("Welcome, " + user.getName() + "!" + (car == null ? "" : " Active car: " + car));
            return true;
        }
    }

    // ---------------------------------------------------------------- menu

    private static void menu() {
        while (true) {
            System.out.println();
            ChargingSession live = ChargingSession.getFor(user.getId());
            if (live != null) System.out.println("Charging in background: " + live.statusLine());
            String last = ChargingSession.takeLastMessage(user.getId());
            if (last != null) System.out.println("[Last session] " + last);
            System.out.println(" 1) Stations                  8) Charging history / export");
            System.out.println(" 2) Best charger for my car   9) Rate a station / reviews");
            System.out.println(" 3) Reserve a slot           10) My cars");
            System.out.println(" 4) My reservations / cancel 11) My stats");
            System.out.println(" 5) Start charging           12) Cost estimate");
            System.out.println(" 6) Battery / stop charging  13) Java concept demos");
            System.out.println(" 7) Wallet & payments         0) Log out");
            int choice = Input.integer("> ", 0, 13);
            try {
                switch (choice) {
                    case 1: stations(); break;
                    case 2: recommend(); break;
                    case 3: reserve(); break;
                    case 4: myReservations(); break;
                    case 5: startCharging(); break;
                    case 6: batteryStatus(); break;
                    case 7: wallet(); break;
                    case 8: history(); break;
                    case 9: reviews(); break;
                    case 10: myCars(); break;
                    case 11: myStats(); break;
                    case 12: costEstimate(); break;
                    case 13: DemoMenu.run(); break;
                    default: return;
                }
            } catch (SQLException e) {
                System.out.println("Database error: " + e.getMessage());          // keep running: the user can try again
            } catch (IOException e) {
                System.out.println("File error: " + e.getMessage());
            }
        }
    }

    /** Refreshes the active car from the database (its battery % changes after charging). */
    private static boolean needCar() throws SQLException {
        if (car == null) {
            System.out.println("You have no car yet. Add one in option 10 first.");
            return false;
        }
        car = VehicleDao.findById(car.getId());
        return true;
    }

    // ---------------------------------------------------------------- stations (collections)

    static void printStations(List<Station> list) {
        System.out.println(String.format("%-3s %-27s %-11s %-4s %5s %8s %-7s %9s %8s %-6s", "ID", "Name", "City", "Type", "Free", "Power", "Plug", "Price/kWh", "Distance", "Rating"));
        for (Station s : list) {
            Charger charger = Charger.of(s);               // POLYMORPHISM: AcCharger or DcCharger decides the plug
            String rating = s.getReviewCount() == 0 ? "-" : String.format("%.1f(%d)", s.getAvgRating(), s.getReviewCount());
            String free = s.isAvailable() ? s.getFreePorts() + "/" + s.getPorts() : "off";
            System.out.println(String.format("%-3d %-27s %-11s %-4s %5s %6.1fkW %-7s %9.2f %6.1fkm %-6s", s.getId(),
                    TextUtil.shorten(s.getName(), 27), s.getCity(), s.getType(), free, s.getPowerKw(), charger.connector(),
                    s.getPricePerKwh(), s.getDistanceKm(), rating));
        }
    }

    private static void stations() throws SQLException {
        StationCatalog catalog = new StationCatalog(StationService.list());
        if (!RECENT.isEmpty()) System.out.println("Recently viewed: " + RECENT);
        System.out.println("1) Nearest  2) Furthest  3) A-Z  4) Cheapest 3  5) Fastest  6) Top rated");
        System.out.println("7) Search   8) By city   9) Station details + reviews   10) Quick facts");
        int c = Input.integer("> ", 1, 10);
        switch (c) {
            case 1: printStations(catalog.sortedByDistance()); break;
            case 2: printStations(catalog.furthestFirst()); break;
            case 3: printStations(catalog.sortedByName()); break;
            case 4: printStations(catalog.cheapest(3)); break;
            case 5: printStations(catalog.sortedBy(StationCatalog.BY_POWER)); break;
            case 6: printStations(Reports.topRated(catalog.all(), 2, 5)); break;
            case 7:
                List<Station> found = catalog.search(Input.line("Search text (name, city or AC/DC): "));
                if (found.isEmpty()) System.out.println("Nothing found.");
                else printStations(found);
                break;
            case 8:
                System.out.println("Cities: " + Reports.cities(catalog.all()));
                String city = Input.line("City: ");
                List<Station> inCity = catalog.filter(s -> s.getCity().equalsIgnoreCase(city));       // lambda as a Predicate
                if (inCity.isEmpty()) System.out.println("No stations in that city.");
                else printStations(inCity);
                break;
            case 9: stationDetails(catalog); break;
            default:
                System.out.println("Nearest station:  " + catalog.nearest());
                System.out.println("Farthest station: " + catalog.farthest());
                System.out.println("Types (HashSet, no order):  " + catalog.typesHash());
                System.out.println("Types (TreeSet, sorted):    " + catalog.typesSorted());
                System.out.println("Cities (LinkedHashSet, order of first appearance): " + catalog.citiesInOrder());
                System.out.println("Stations per city (TreeMap):");
                for (Map.Entry<String, List<Station>> e : catalog.byCity().entrySet()) {
                    System.out.println("  " + e.getKey() + ": " + e.getValue().size());
                }
                System.out.println("Highest average rating (generic maxOf): " + Reports.bestAverageRating(catalog.all()));
                System.out.println("Charger objects created so far (static counter): " + Charger.getCreated());
        }
    }

    private static void stationDetails(StationCatalog catalog) throws SQLException {
        Station s = pickStation(catalog.all());
        if (s == null) return;
        RECENT.remove(s);
        RECENT.push(s);                                              // push = add at the front
        if (RECENT.size() > 5) RECENT.removeLast();                  // keep only 5
        System.out.println(Charger.of(s).describe());
        System.out.println(String.format("%s | %d port(s), %d free now | Rs.%.2f per kWh | %.1f km away | %s",
                s.getCity(), s.getPorts(), s.getFreePorts(), s.getPricePerKwh(), s.getDistanceKm(), s.isAvailable() ? "open" : "closed"));
        List<Review> reviews = ReviewDao.forStation(s.getId());
        if (reviews.isEmpty()) System.out.println("No reviews yet.");
        for (Review r : Lists.pageOf(reviews, 1, 5)) {
            System.out.println(String.format("  %-5s %-16s %s", TextUtil.stars(r.getRating()), r.getUserName(), r.getComment()));
        }
    }

    /** Shows a list of stations and asks for an id. Returns null if the user goes back. */
    private static Station pickStation(List<Station> list) {
        if (list.isEmpty()) {
            System.out.println("No stations in the database.");
            return null;
        }
        printStations(list);
        int id = Input.integer("Station ID (0 = back): ", 0, Integer.MAX_VALUE);
        if (id == 0) return null;
        Station s = new StationCatalog(list).getById(id);              // HashMap lookup by id
        if (s == null) System.out.println("No station with that ID.");
        return s;
    }

    private static void recommend() throws SQLException {
        if (!needCar()) return;
        List<Station> all = StationService.list();
        List<Pair<Station, Double>> best = Recommender.best(all, car, 3);
        System.out.println("Best chargers for " + car + " (battery " + String.format("%.0f", car.getSoc()) + "%):");
        for (int i = 0; i < best.size(); i++) {
            Station s = best.get(i).getFirst();
            System.out.println(String.format(" %d. %-27s score %5.1f / 100   (%s, %.0f kW, Rs.%.1f, %.1f km)",
                    i + 1, s.getName(), best.get(i).getSecond(), s.getCity(), s.getPowerKw(), s.getPricePerKwh(), s.getDistanceKm()));
        }
        if (!best.isEmpty()) {
            System.out.println("Why #1? Points from each rule:");
            for (Map.Entry<String, Double> e : Recommender.breakdown(best.get(0).getFirst(), car, all).entrySet()) {
                System.out.println(String.format("   %-13s %5.1f", e.getKey(), e.getValue()));
            }
        }
    }

    // ---------------------------------------------------------------- reservations (JDBC transaction)

    private static void reserve() throws SQLException {
        Station s = pickStation(StationService.list());
        if (s == null) return;
        LocalDateTime start = Input.dateTime("Start (yyyy-MM-dd HH:mm, or HH:mm for today): ");
        int minutes = Input.integer("Duration in minutes (30-180, steps of 30): ", 0, 100000);
        try {
            int id = BookingService.reserve(user, s.getId(), start, minutes);
            System.out.println("[SUCCESS] Reservation #" + id + " confirmed at " + s.getName()
                    + " from " + start.format(Input.FORMAT) + " for " + minutes + " min.");
        } catch (VoltGridException e) {
            System.out.println("Reservation not made: " + e.getMessage());
            if (e.getCause() != null) System.out.println("  Cause: " + e.getCause().getMessage());   // exception chaining
        }
    }

    private static void myReservations() throws SQLException {
        List<Booking> list = BookingService.upcoming(user.getId());
        if (list.isEmpty()) {
            System.out.println("You have no upcoming reservations.");
            return;
        }
        for (Booking b : list) {
            System.out.println(String.format("#%-4d %-27s %s -> %s", b.getId(), b.getStationName(),
                    b.getStart().format(Input.FORMAT), b.getEnd().format(Input.FORMAT)));
        }
        int id = Input.integer("Booking # to cancel (0 = back): ", 0, Integer.MAX_VALUE);
        if (id == 0) return;
        if (BookingService.cancel(user.getId(), id)) {
            System.out.println("[SUCCESS] Reservation #" + id + " cancelled.");
        } else {
            System.out.println("Could not cancel: it must be your own active reservation that has not started yet.");
        }
    }

    // ---------------------------------------------------------------- charging (threads + wallet)

    private static void startCharging() throws SQLException {
        if (!needCar()) return;
        Station s = pickStation(StationService.list());
        if (s == null) return;
        double target = Input.decimal("Target charge % [80]: ", 1, 100, 80.0);
        System.out.println("Pricing plan: 1) Flat   2) Peak / off-peak");
        Tariff plan = CostCalculator.planFor(Input.integer("> ", 1, 2));
        String promo = Input.line("Promo code " + PromoService.codes() + " (Enter to skip): ");
        try {
            ChargingSession.start(user, car, s, target, plan, promo);
            double energy = CostCalculator.energyKwh(car, car.getSoc(), target);
            double price = plan.priceFor(s.getPricePerKwh(), LocalDateTime.now().getHour());
            System.out.println(String.format("[INFO] Charging started at %s. Estimate: %.2f kWh, %s, Rs.%.2f",
                    s.getName(), energy, TextUtil.hms(CostCalculator.hours(s, car, energy) * 3600), energy * price));
            System.out.println("It runs in the background: use option 6 to watch it or stop it.");
        } catch (InsufficientBalanceException e) {                       // the most specific catch comes first
            System.out.println("Cannot start: " + e.getMessage());
        } catch (VoltGridException | IllegalStateException e) {         // MULTI-CATCH: checked + unchecked
            System.out.println("Cannot start: " + e.getMessage());
        }
    }

    private static void batteryStatus() throws SQLException {
        if (!needCar()) return;
        ChargingSession s = ChargingSession.getFor(user.getId());
        System.out.println(String.format("%s | battery %.1f kWh | max charge %.1f kW", car, car.getBatteryKwh(), car.getMaxKw()));
        if (s == null) {
            System.out.println(TextUtil.bar(car.getSoc(), 30) + String.format(" %.1f%%", car.getSoc()));
            System.out.println("No charging session is running.");
            return;
        }
        System.out.println(s.statusLine());
        System.out.println("Charging thread state: " + s.getThreadState());
        if (Input.yesNo("Stop charging now?")) {
            s.stopAndWait();                                             // the session saves itself and pays
            String message = ChargingSession.takeLastMessage(user.getId());
            if (message != null) System.out.println(message);
            user = UserDao.findById(user.getId());
        }
    }

    // ---------------------------------------------------------------- wallet and payments

    /** Asks how the driver wants to pay and reads the details (the demo cards are explained on screen). */
    private static PayInfo askPayInfo(boolean walletAllowed) {
        System.out.println("Pay with: 1) UPI   2) Card" + (walletAllowed ? "   3) Wallet" : ""));
        int c = Input.integer("> ", 1, walletAllowed ? 3 : 2);
        if (c == 1) return PayInfo.upi(Input.line("UPI id (name@bank): "));
        if (c == 2) {
            System.out.println("  Demo cards: 4242 4242 4242 4242 works, 4000 0000 0000 0002 is declined. Nothing is really charged.");
            return PayInfo.card(Input.line("Card number: "), Input.line("Expiry (MM/YY): "), Input.line("CVV: "));
        }
        return PayInfo.wallet();
    }

    private static void showReceipt(Payment p) throws SQLException, IOException {
        SessionRecord session = p.getSessionId() > 0 ? SessionDao.getById(p.getSessionId()) : null;
        String path = FileService.writePaymentReceiptCsv(p, session);
        System.out.println("CSV receipt saved: " + path);
        System.out.println(FileService.readText(path));
    }

    private static void wallet() throws SQLException, IOException {
        user = UserDao.findById(user.getId());
        String tier = PromoService.tierOf(PaymentDao.lifetimeSpend(user.getId()));
        System.out.println(String.format("Wallet balance: %s | Member tier: %s (%.0f%% off charging)", TextUtil.money(user.getWalletBalance()),
                tier, PromoService.tierPercent(tier) * 100));
        int unpaid = PaymentDao.unpaidCount(user.getId());
        if (unpaid > 0) System.out.println("You have " + unpaid + " unpaid session(s): choose option 4 to pay.");
        System.out.println("1) Add money (UPI / card)   2) Wallet transactions   3) My payments + CSV receipt   4) Pay an unpaid session   0) Back");
        int c = Input.integer("> ", 0, 4);
        try {
            if (c == 1) {
                double amount = Input.decimal("Amount (Rs." + (int) PaymentService.MIN_TOPUP + " - Rs." + (int) PaymentService.MAX_TOPUP + "): ", 0, 1000000, null);
                Payment p = PaymentService.topUp(user, amount, askPayInfo(false));
                System.out.println("[SUCCESS] Paid " + TextUtil.money(p.getAmount()) + " by " + p.getMethod() + ". New balance: " + TextUtil.money(user.getWalletBalance()));
                showReceipt(p);
            } else if (c == 2) {
                for (WalletTxn t : Lists.pageOf(WalletDao.transactions(user.getId()), 1, 10)) {
                    System.out.println(String.format("%s  %-6s %10.2f  balance %10.2f  %s",
                            t.getTime().format(Input.FORMAT), t.getType(), t.getAmount(), t.getBalanceAfter(), t.getNote()));
                }
            } else if (c == 3) {
                List<Payment> mine = Lists.pageOf(PaymentDao.byUser(user.getId()), 1, 10);
                for (Payment p : mine) {
                    System.out.println(String.format("%-20s %s  %-6s %-6s %-16s Rs.%9.2f %s", p.getReference(), p.getTime().format(Input.FORMAT),
                            p.getKind(), p.getMethod(), TextUtil.shorten(p.getDetail(), 16), p.getAmount(), p.getStatus()));
                }
                String ref = Input.line("Receipt number to save as CSV (Enter = back): ");
                if (!ref.isEmpty()) {
                    Payment p = mine.stream().filter(x -> x.getReference().equalsIgnoreCase(ref)).findFirst().orElse(null);
                    if (p == null) System.out.println("Not in the list above.");
                    else showReceipt(p);
                }
            } else if (c == 4) {
                List<SessionRecord> open = SessionDao.historyOf(user.getId()).stream().filter(r -> r.getStatus().equals("UNPAID")).collect(java.util.stream.Collectors.toList());
                if (open.isEmpty()) {
                    System.out.println("No unpaid sessions.");
                    return;
                }
                for (SessionRecord r : open) System.out.println(String.format("#%-4d %s  %-27s Rs.%.2f", r.getId(), r.getDate().format(Input.FORMAT), r.getStationName(), r.getCost()));
                int id = Input.integer("Session # to pay (0 = back): ", 0, Integer.MAX_VALUE);
                if (id == 0) return;
                Payment p = PaymentService.payUnpaid(user, id, askPayInfo(true));
                System.out.println("[SUCCESS] Paid " + TextUtil.money(p.getAmount()) + " by " + p.getMethod() + ".");
                showReceipt(p);
            }
        } catch (VoltGridException e) {
            System.out.println(e.getMessage());
        }
    }

    // ---------------------------------------------------------------- history, files

    private static void history() throws SQLException, IOException {
        List<SessionRecord> all = SessionDao.historyOf(user.getId());
        if (all.isEmpty()) {
            System.out.println("No charging sessions yet.");
            return;
        }
        int page = 1, size = 8;
        while (true) {
            System.out.println("Page " + page + " (newest first)");
            for (SessionRecord r : Reports.historyPage(all, page, size)) {
                System.out.println(String.format("#%-4d %s  %-27s %5.1f%% -> %5.1f%%  %7.2f kWh  Rs.%8.2f  %s", r.getId(),
                        r.getDate().format(Input.FORMAT), TextUtil.shorten(r.getStationName(), 27), r.getStartSoc(), r.getEndSoc(),
                        r.getEnergyKwh(), r.getCost(), r.getStatus()));
            }
            System.out.println(String.format("Total: %d sessions, %.2f kWh, Rs.%.2f", all.size(), Reports.totalEnergy(all), Reports.totalRevenue(all)));
            System.out.println("n) next page  p) previous page  e) export CSV  r) show receipt  0) back");
            String c = Input.line("> ").toLowerCase();
            if (c.equals("n") && page * size < all.size()) page++;
            else if (c.equals("p") && page > 1) page--;
            else if (c.equals("e")) {
                String path = FileService.EXPORT_DIR + "/history_user" + user.getId() + ".csv";
                System.out.println("Saved " + FileService.exportHistoryCsv(all, path) + " rows to " + path);
            } else if (c.equals("r")) {
                int id = Input.integer("Session # : ", 1, Integer.MAX_VALUE);
                SessionRecord r = all.stream().filter(x -> x.getId() == id).findFirst().orElse(null);
                if (r == null) System.out.println("That is not one of your sessions.");
                else System.out.println(FileService.readText(FileService.writeReceipt(r)));
            } else if (c.equals("0")) return;
        }
    }

    // ---------------------------------------------------------------- reviews

    private static void reviews() throws SQLException {
        System.out.println("1) Rate a station   2) Read reviews of a station");
        int c = Input.integer("> ", 1, 2);
        Station s = pickStation(StationService.list());
        if (s == null) return;
        if (c == 1) {
            int rating = Input.integer("Stars (1-5): ", 1, 5);
            String comment = Input.line("Comment: ");
            try {
                ReviewService.add(user, s.getId(), rating, comment);
                System.out.println("[SUCCESS] Thank you! Your rating for " + s.getName() + " is saved.");
            } catch (VoltGridException e) {
                System.out.println(e.getMessage());
            }
        } else {
            List<Review> list = ReviewDao.forStation(s.getId());
            if (list.isEmpty()) System.out.println("No reviews yet.");
            for (Review r : list) {
                System.out.println(String.format("%s  %-5s %-16s %s", r.getTime().format(Input.FORMAT), TextUtil.stars(r.getRating()), r.getUserName(), r.getComment()));
            }
        }
    }

    // ---------------------------------------------------------------- cars

    private static void myCars() throws SQLException {
        List<Vehicle> cars = VehicleDao.listByUser(user.getId());
        for (Vehicle v : cars) {
            System.out.println(String.format("#%-3d %-28s %5.1f kWh  max %5.1f kW  battery %5.1f%% %s", v.getId(), v,
                    v.getBatteryKwh(), v.getMaxKw(), v.getSoc(), car != null && car.getId() == v.getId() ? "<- active" : ""));
        }
        System.out.println("1) Add a car   2) Remove a car   3) Switch active car   0) Back");
        int c = Input.integer("> ", 0, 3);
        try {
            if (c == 1) {
                String model = Input.line("Model: ");
                String plate = Input.line("Number plate (e.g. PB11CA1001): ");
                double battery = Input.decimal("Battery size kWh: ", 5, 200, null);
                double maxKw = Input.decimal("Max charging power kW: ", 1, 350, null);
                double soc = Input.decimal("Current battery % [50]: ", 0, 100, 50.0);
                int id = VehicleService.add(user, model, plate, battery, maxKw, soc);
                System.out.println("[SUCCESS] Car #" + id + " added.");
                if (car == null) car = VehicleDao.findById(id);
            } else if (c == 2 || c == 3) {
                int id = Input.integer("Car #: ", 0, Integer.MAX_VALUE);
                if (c == 2) {
                    VehicleService.remove(user, id);
                    System.out.println("[SUCCESS] Car removed.");
                    if (car != null && car.getId() == id) {
                        List<Vehicle> left = VehicleDao.listByUser(user.getId());
                        car = left.isEmpty() ? null : left.get(0);
                    }
                } else {
                    Vehicle v = VehicleDao.findById(id);
                    if (v == null || v.getUserId() != user.getId()) System.out.println("That is not your car.");
                    else {
                        car = v;
                        System.out.println("Active car: " + car);
                    }
                }
            }
        } catch (VoltGridException e) {
            System.out.println(e.getMessage());
        }
    }

    // ---------------------------------------------------------------- stats (streams)

    private static void myStats() throws SQLException {
        List<SessionRecord> mine = SessionDao.historyOf(user.getId());
        Reports.UserStats st = Reports.statsOf(mine);
        System.out.println(String.format("Sessions: %d | Energy: %.2f kWh | Spent: Rs.%.2f | Average: Rs.%.2f per kWh",
                st.sessions, st.totalKwh, st.totalCost, st.costPerKwh));
        System.out.println("Favourite station: " + st.favouriteStation);
        System.out.println("Latest 3 sessions:");
        for (SessionRecord r : Reports.latest(mine, 3)) {
            System.out.println(String.format("  %s  %-27s %6.2f kWh  Rs.%8.2f", r.getDate().format(Input.FORMAT), r.getStationName(), r.getEnergyKwh(), r.getCost()));
        }
        int[] hours = Reports.sessionsByHour(mine);
        StringBuilder sb = new StringBuilder("Sessions by start hour: ");
        for (int h = 0; h < 24; h++) {
            if (hours[h] > 0) sb.append(h).append("h x").append(hours[h]).append("  ");
        }
        System.out.println(sb.toString().trim());
    }

    // ---------------------------------------------------------------- cost estimate (interface + 2D array)

    private static void costEstimate() throws SQLException {
        if (!needCar()) return;
        List<Station> list = StationService.list();
        System.out.println("Pricing plan: 1) Flat   2) Peak / off-peak");
        Tariff plan = CostCalculator.planFor(Input.integer("> ", 1, 2));                       // interface variable
        int hour = plan instanceof voltgrid.pricing.PeakTariff ? Input.integer("Start hour of the day (0-23): ", 0, 23) : 12;
        System.out.println("Using: " + plan.describe());
        System.out.println(String.format("Cost to charge from %.0f%% (%s):", car.getSoc(), car));
        double[] targets = {50, 80, 100};
        double[][] table = CostCalculator.costTable(list, car, plan, hour, targets);          // 2D array
        System.out.println(String.format("%-3s %-27s %10s %10s %10s", "ID", "Station", "to 50%", "to 80%", "to 100%"));
        for (int row = 0; row < table.length; row++) {
            System.out.println(String.format("%-3d %-27s %10.2f %10.2f %10.2f", list.get(row).getId(),
                    TextUtil.shorten(list.get(row).getName(), 27), table[row][0], table[row][1], table[row][2]));
        }
    }
}
