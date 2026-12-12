package voltgrid.web;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import voltgrid.db.Db;
import voltgrid.db.DemoData;
import voltgrid.db.LogDao;
import voltgrid.db.PaymentDao;
import voltgrid.db.ReviewDao;
import voltgrid.db.SessionDao;
import voltgrid.db.UserDao;
import voltgrid.db.VehicleDao;
import voltgrid.db.WalletDao;
import voltgrid.exception.VoltGridException;
import voltgrid.model.Payment;
import voltgrid.model.SessionRecord;
import voltgrid.model.Station;
import voltgrid.model.User;
import voltgrid.model.Vehicle;
import voltgrid.pricing.CostCalculator;
import voltgrid.pricing.Tariff;
import voltgrid.service.AuthService;
import voltgrid.service.BookingService;
import voltgrid.service.ChargingSession;
import voltgrid.service.FileService;
import voltgrid.service.PayInfo;
import voltgrid.service.PaymentService;
import voltgrid.service.PromoService;
import voltgrid.service.Recommender;
import voltgrid.service.Reports;
import voltgrid.service.ReviewService;
import voltgrid.service.StationCatalog;
import voltgrid.service.StationService;
import voltgrid.service.VehicleService;
import voltgrid.util.Config;
import voltgrid.util.Input;
import voltgrid.util.Json;
import voltgrid.util.Lists;
import voltgrid.util.Pair;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;

/**
 * MEMBER 4 - the WEB FRONTEND server. It uses the JDK's built-in HttpServer (no framework, no extra jar).
 * The browser page (folder web/) talks to this class with small JSON requests; every request is answered by
 * the SAME service classes that the terminal menu uses. So there is no second copy of the business rules.
 *
 *   browser  --HTTP-->  WebApp (routes)  -->  services (rules)  -->  DAOs (SQL)  -->  MySQL
 */
public class WebApp {
    private static final Map<String, Integer> TOKENS = new HashMap<>();      // login token -> user id

    /** An error with an HTTP status code (401 = not logged in, 403 = not allowed). */
    static class HttpError extends RuntimeException {
        private static final long serialVersionUID = 1L;
        final int status;

        HttpError(int status, String message) {
            super(message);
            this.status = status;
        }
    }

    public static void main(String[] args) throws Exception {
        Db.ensureDatabase();
        Db.createTables();
        if (Db.countRows("users") == 0) {
            DemoData.seed();
            System.out.println("Database was empty: demo data loaded.");
        }
        int port = Config.getInt("web.port", 8080);
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/api/", WebApp::handleApi);
        server.createContext("/", WebApp::handleStatic);
        server.setExecutor(Executors.newFixedThreadPool(8));                   // 8 worker threads answer requests
        Runtime.getRuntime().addShutdownHook(new Thread(ChargingSession::stopAll));
        server.start();
        System.out.println("VoltGrid web is running:  http://localhost:" + port + "   (Ctrl+C to stop)");
        System.out.println("Demo login: demo@voltgrid.com / demo123    Admin: admin@voltgrid.com / admin123");
    }

    // ---------------------------------------------------------------- static files (the page itself)

    private static void handleStatic(HttpExchange ex) throws IOException {
        String path = ex.getRequestURI().getPath();
        if (path.equals("/")) path = "/index.html";
        File file = new File("web", path).getCanonicalFile();
        File root = new File("web").getCanonicalFile();
        if (!file.getPath().startsWith(root.getPath()) || !file.isFile()) {   // blocks ../ tricks and missing files
            send(ex, 404, "text/plain; charset=utf-8", "Not found".getBytes(StandardCharsets.UTF_8));
            return;
        }
        byte[] bytes;
        try (InputStream in = new FileInputStream(file)) {                      // byte stream
            bytes = in.readAllBytes();
        }
        send(ex, 200, contentType(path), bytes);
    }

    private static String contentType(String path) {
        if (path.endsWith(".html")) return "text/html; charset=utf-8";
        if (path.endsWith(".css")) return "text/css; charset=utf-8";
        if (path.endsWith(".js")) return "application/javascript; charset=utf-8";
        if (path.endsWith(".svg")) return "image/svg+xml";
        return "application/octet-stream";
    }

    private static void send(HttpExchange ex, int status, String type, byte[] bytes) throws IOException {
        ex.getResponseHeaders().set("Content-Type", type);
        ex.getResponseHeaders().set("Cache-Control", "no-store");
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = ex.getResponseBody()) {
            out.write(bytes);
        }
    }

    // ---------------------------------------------------------------- API

    private static void handleApi(HttpExchange ex) throws IOException {
        int status = 200;
        String type = "application/json; charset=utf-8";
        String body;
        try {
            String path = ex.getRequestURI().getPath().substring(4);            // cut "/api"
            Map<String, String> p = params(ex);
            body = route(path, p, ex);
            if (path.endsWith(".csv") || path.equals("/receipt")) type = "text/plain; charset=utf-8";
        } catch (HttpError e) {
            status = e.status;
            body = Json.obj().put("error", e.getMessage()).toString();
        } catch (VoltGridException | IllegalStateException e) {                // a rule was broken: the user can fix it
            status = 400;
            body = Json.obj().put("error", e.getMessage()).toString();
        } catch (SQLException e) {
            status = 500;
            body = Json.obj().put("error", "Database error: " + e.getMessage()).toString();
        } catch (Exception e) {
            status = 500;
            body = Json.obj().put("error", "Server error: " + e).toString();
        }
        send(ex, status, type, body.getBytes(StandardCharsets.UTF_8));
    }

    /** Reads the query string AND the form body into one Map (name -> value). */
    private static Map<String, String> params(HttpExchange ex) throws IOException {
        Map<String, String> map = new HashMap<>();
        String query = ex.getRequestURI().getRawQuery();
        if (query != null) readPairs(query, map);
        if (ex.getRequestMethod().equals("POST")) {
            try (InputStream in = ex.getRequestBody()) {
                readPairs(new String(in.readAllBytes(), StandardCharsets.UTF_8), map);
            }
        }
        return map;
    }

    private static void readPairs(String text, Map<String, String> map) {
        for (String pair : text.split("&")) {
            if (pair.isEmpty()) continue;
            int eq = pair.indexOf('=');
            String key = eq < 0 ? pair : pair.substring(0, eq);
            String value = eq < 0 ? "" : pair.substring(eq + 1);
            map.put(URLDecoder.decode(key, StandardCharsets.UTF_8), URLDecoder.decode(value, StandardCharsets.UTF_8));
        }
    }

    private static int num(Map<String, String> p, String key, int def) {
        try {
            return Integer.parseInt(p.getOrDefault(key, "").trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static double dec(Map<String, String> p, String key, double def) {
        try {
            return Double.parseDouble(p.getOrDefault(key, "").trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    /** Who is calling? The browser sends the login token in the X-Token header (or ?token= for downloads). */
    private static User auth(HttpExchange ex, Map<String, String> p) throws SQLException {
        String token = ex.getRequestHeaders().getFirst("X-Token");
        if (token == null) token = p.get("token");
        Integer id;
        synchronized (TOKENS) {
            id = token == null ? null : TOKENS.get(token);
        }
        User u = id == null ? null : UserDao.findById(id);
        if (u == null) throw new HttpError(401, "Please log in.");
        return u;
    }

    private static User admin(HttpExchange ex, Map<String, String> p) throws SQLException {
        User u = auth(ex, p);
        if (!u.isAdmin()) throw new HttpError(403, "Admins only.");
        return u;
    }

    private static String login(User u) {
        String token = UUID.randomUUID().toString();
        synchronized (TOKENS) {
            TOKENS.put(token, u.getId());
        }
        return Json.obj().put("token", token).raw("user", JsonView.user(u)).toString();
    }

    /** One case per URL. Each case checks who is calling, calls a service, and returns JSON text. */
    private static String route(String path, Map<String, String> p, HttpExchange ex)
            throws VoltGridException, SQLException, IOException {
        switch (path) {
            // ---- account
            case "/login":
                return login(AuthService.login(p.get("email"), p.get("password")));
            case "/register":
                return login(AuthService.register(p.get("name"), p.get("email"), p.get("password"), p.get("city")));
            case "/logout": {
                String token = ex.getRequestHeaders().getFirst("X-Token");
                synchronized (TOKENS) {
                    TOKENS.remove(token);
                }
                return Json.obj().put("ok", true).toString();
            }
            case "/me": {
                User u = auth(ex, p);
                List<Vehicle> cars = VehicleDao.listByUser(u.getId());
                return Json.obj().raw("user", JsonView.user(u)).raw("vehicles", JsonView.list(cars, JsonView::vehicle)).toString();
            }

            // ---- stations
            case "/stations":
                auth(ex, p);
                return stations(p);
            case "/station": {
                auth(ex, p);
                Station s = StationService.get(num(p, "id", 0));
                if (s == null) throw new VoltGridException("Station not found.");
                return Json.obj().raw("station", JsonView.station(s))
                        .raw("reviews", JsonView.list(ReviewDao.forStation(s.getId()), JsonView::review)).toString();
            }
            case "/recommend": {
                User u = auth(ex, p);
                Vehicle car = ownCar(u, num(p, "vehicleId", 0));
                List<Station> all = StationService.list();
                List<Pair<Station, Double>> best = Recommender.best(all, car, 3);
                return JsonView.list(best, b -> Json.obj().raw("station", JsonView.station(b.getFirst())).put("score", b.getSecond())
                        .raw("points", pointsJson(Recommender.breakdown(b.getFirst(), car, all))).toString());
            }
            case "/estimate": {
                User u = auth(ex, p);
                Vehicle car = ownCar(u, num(p, "vehicleId", 0));
                Tariff plan = CostCalculator.planFor(num(p, "plan", 1));
                int hour = Math.max(0, Math.min(23, num(p, "hour", 12)));
                List<Station> all = StationService.list();
                double[][] table = CostCalculator.costTable(all, car, plan, hour, new double[] {50, 80, 100});    // 2D array
                StringBuilder rows = new StringBuilder("[");
                for (int i = 0; i < table.length; i++) {
                    if (i > 0) rows.append(',');
                    rows.append(Json.obj().put("id", all.get(i).getId()).put("name", all.get(i).getName())
                            .put("to50", table[i][0]).put("to80", table[i][1]).put("to100", table[i][2]));
                }
                return Json.obj().put("plan", plan.describe()).raw("rows", rows.append(']').toString()).toString();
            }

            // ---- bookings
            case "/book": {
                User u = auth(ex, p);
                int id = BookingService.reserve(u, num(p, "stationId", 0), Input.parseDateTime(p.get("start")), num(p, "minutes", 0));
                return Json.obj().put("id", id).toString();
            }
            case "/bookings": {
                User u = auth(ex, p);
                return JsonView.list(BookingService.upcoming(u.getId()), JsonView::booking);
            }
            case "/cancel": {
                User u = auth(ex, p);
                if (!BookingService.cancel(u.getId(), num(p, "id", 0))) {
                    throw new VoltGridException("Could not cancel: it must be your own active reservation that has not started yet.");
                }
                return Json.obj().put("ok", true).toString();
            }

            // ---- charging (threads)
            case "/charge/start": {
                User u = auth(ex, p);
                Vehicle car = ownCar(u, num(p, "vehicleId", 0));
                Station s = StationService.get(num(p, "stationId", 0));
                if (s == null) throw new VoltGridException("Station not found.");
                ChargingSession.start(u, car, s, dec(p, "target", 80), CostCalculator.planFor(num(p, "plan", 1)), p.getOrDefault("promo", ""));
                return Json.obj().put("ok", true).toString();
            }
            case "/charge/status": {
                User u = auth(ex, p);
                ChargingSession s = ChargingSession.getFor(u.getId());
                if (s != null) return JsonView.charging(s);
                String message = ChargingSession.takeLastMessage(u.getId());
                return Json.obj().put("running", false).put("message", message).toString();
            }
            case "/charge/stop": {
                User u = auth(ex, p);
                ChargingSession s = ChargingSession.getFor(u.getId());
                if (s == null) throw new VoltGridException("No charging session is running.");
                s.stopAndWait();                                               // waits until the session is saved
                String message = ChargingSession.takeLastMessage(u.getId());
                return Json.obj().put("ok", true).put("message", message).toString();
            }

            // ---- wallet
            case "/wallet": {
                User u = auth(ex, p);
                String tier = PromoService.tierOf(PaymentDao.lifetimeSpend(u.getId()));
                List<SessionRecord> unpaid = SessionDao.historyOf(u.getId()).stream().filter(r -> r.getStatus().equals("UNPAID")).collect(java.util.stream.Collectors.toList());
                return Json.obj().put("balance", u.getWalletBalance()).put("tier", tier).put("tierPercent", PromoService.tierPercent(tier) * 100)
                        .put("minTopup", PaymentService.MIN_TOPUP).put("maxTopup", PaymentService.MAX_TOPUP)
                        .raw("promoCodes", Json.list(new java.util.ArrayList<>(PromoService.codes()), Json::quote))
                        .raw("unpaid", JsonView.list(unpaid, JsonView::session))
                        .raw("transactions", JsonView.list(Lists.pageOf(WalletDao.transactions(u.getId()), 1, 30), JsonView::txn)).toString();
            }
            case "/wallet/topup": {                                                // money in by UPI or card (demo gateway)
                User u = auth(ex, p);
                Payment pay = PaymentService.topUp(u, dec(p, "amount", Double.NaN), payInfo(p));
                return Json.obj().put("balance", u.getWalletBalance()).raw("payment", JsonView.payment(pay)).toString();
            }
            case "/pay/unpaid": {                                                  // pay-later for an UNPAID session
                User u = auth(ex, p);
                Payment pay = PaymentService.payUnpaid(u, num(p, "sessionId", 0), payInfo(p));
                return Json.obj().put("balance", u.getWalletBalance()).raw("payment", JsonView.payment(pay)).toString();
            }
            case "/payments": {
                User u = auth(ex, p);
                List<Payment> mine = PaymentDao.byUser(u.getId());
                int page = Math.max(1, num(p, "page", 1)), size = Math.max(1, Math.min(50, num(p, "size", 10)));
                return Json.obj().put("total", mine.size()).put("page", page).put("size", size)
                        .raw("items", JsonView.list(Lists.pageOf(mine, page, size), JsonView::payment)).toString();
            }
            case "/payment/receipt.csv": {                                         // CSV receipt (re-created each time, so old ones can be downloaded again)
                User u = auth(ex, p);
                Payment pay = PaymentDao.findByReference(p.getOrDefault("ref", "").trim());
                if (pay == null || (pay.getUserId() != u.getId() && !u.isAdmin())) throw new VoltGridException("That is not one of your payments.");
                SessionRecord session = pay.getSessionId() > 0 ? SessionDao.getById(pay.getSessionId()) : null;
                return FileService.readText(FileService.writePaymentReceiptCsv(pay, session));
            }

            // ---- history, receipts, reviews
            case "/history": {
                User u = auth(ex, p);
                List<SessionRecord> mine = SessionDao.historyOf(u.getId());
                int page = Math.max(1, num(p, "page", 1)), size = Math.max(1, Math.min(50, num(p, "size", 8)));
                Reports.UserStats st = Reports.statsOf(mine);
                return Json.obj().put("total", mine.size()).put("page", page).put("size", size)
                        .raw("items", JsonView.list(Reports.historyPage(mine, page, size), JsonView::session))
                        .raw("stats", Json.obj().put("sessions", st.sessions).put("kwh", st.totalKwh).put("cost", st.totalCost)
                                .put("costPerKwh", st.costPerKwh).put("favourite", st.favouriteStation)
                                .raw("hours", JsonView.numbers(Reports.sessionsByHour(mine))).toString()).toString();
            }
            case "/history.csv": {
                User u = auth(ex, p);
                String path2 = FileService.EXPORT_DIR + "/history_user" + u.getId() + ".csv";
                FileService.exportHistoryCsv(SessionDao.historyOf(u.getId()), path2);      // file handling, then send the file
                return FileService.readText(path2);
            }
            case "/receipt": {
                User u = auth(ex, p);
                SessionRecord r = SessionDao.getById(num(p, "id", 0));
                if (r == null || r.getUserId() != u.getId()) throw new VoltGridException("That is not one of your sessions.");
                return FileService.readText(FileService.writeReceipt(r));
            }
            case "/review": {
                User u = auth(ex, p);
                ReviewService.add(u, num(p, "stationId", 0), num(p, "rating", 0), p.get("comment"));
                return Json.obj().put("ok", true).toString();
            }

            // ---- cars
            case "/vehicle/add": {
                User u = auth(ex, p);
                int id = VehicleService.add(u, p.get("model"), p.get("plate"), dec(p, "battery", 0), dec(p, "maxKw", 0), dec(p, "soc", 50));
                return Json.obj().put("id", id).toString();
            }
            case "/vehicle/remove": {
                User u = auth(ex, p);
                VehicleService.remove(u, num(p, "id", 0));
                return Json.obj().put("ok", true).toString();
            }

            // ---- admin
            case "/admin/reports": {
                admin(ex, p);
                List<SessionRecord> all = SessionDao.listAll();
                List<Station> stations = StationService.list();
                return Json.obj().put("sessions", all.size()).put("kwh", Reports.totalEnergy(all)).put("revenue", Reports.totalRevenue(all))
                        .raw("status", JsonView.counts(Reports.statusCounts(all)))
                        .raw("revenueByStation", JsonView.list(Reports.revenueByStation(all), JsonView::pair))
                        .raw("topSpenders", JsonView.list(Reports.topSpenders(all, 5), JsonView::pair))
                        .raw("hours", JsonView.numbers(Reports.sessionsByHour(all)))
                        .raw("topRated", JsonView.list(Reports.topRated(stations, 2, 5), JsonView::station)).toString();
            }
            case "/admin/users": {
                admin(ex, p);
                return JsonView.list(UserDao.listAll(), JsonView::user);
            }
            case "/admin/bookings": {
                admin(ex, p);
                return JsonView.list(BookingService.allUpcoming(), JsonView::booking);
            }
            case "/admin/log": {
                admin(ex, p);
                return JsonView.list(LogDao.recent(40), JsonView::log);
            }
            case "/admin/payments": {                                              // payments report (same Reports methods as the terminal)
                admin(ex, p);
                List<Payment> all = PaymentDao.all();
                int page = Math.max(1, num(p, "page", 1)), size = Math.max(1, Math.min(50, num(p, "size", 15)));
                return Json.obj().put("total", all.size()).put("failed", (int) Reports.failedPayments(all))
                        .put("refunded", Reports.refundTotal(all)).put("discounts", Reports.discountTotal(all))
                        .raw("byMethod", JsonView.list(Reports.amountByMethod(all), JsonView::pair))
                        .put("page", page).put("size", size)
                        .raw("items", JsonView.list(Lists.pageOf(all, page, size), JsonView::payment)).toString();
            }
            case "/admin/payments.csv": {
                admin(ex, p);
                String file = FileService.EXPORT_DIR + "/payments.csv";
                FileService.exportPaymentsCsv(PaymentDao.all(), file);
                return FileService.readText(file);
            }
            case "/admin/sessions": {                                              // sessions list, so the admin can pick one to refund
                admin(ex, p);
                List<SessionRecord> all = SessionDao.listAll();
                int page = Math.max(1, num(p, "page", 1)), size = Math.max(1, Math.min(50, num(p, "size", 15)));
                return Json.obj().put("total", all.size()).put("page", page).put("size", size)
                        .raw("items", JsonView.list(Lists.pageOf(all, page, size), JsonView::session)).toString();
            }
            case "/admin/refund": {
                User a = admin(ex, p);
                Payment pay = PaymentService.refund(a, num(p, "sessionId", 0));
                return Json.obj().raw("payment", JsonView.payment(pay)).toString();
            }
            case "/admin/station/add": {
                User a = admin(ex, p);
                int id = StationService.add(a.getId(), p.get("name"), p.get("city"), p.get("type"), num(p, "ports", 0),
                        dec(p, "power", 0), dec(p, "price", 0), dec(p, "distance", -1));
                return Json.obj().put("id", id).toString();
            }
            case "/admin/station/update": {
                User a = admin(ex, p);
                StationService.update(a.getId(), num(p, "id", 0), dec(p, "price", 0), p.getOrDefault("available", "true").equals("true"));
                return Json.obj().put("ok", true).toString();
            }
            case "/admin/station/delete": {
                User a = admin(ex, p);
                StationService.delete(a.getId(), num(p, "id", 0));
                return Json.obj().put("ok", true).toString();
            }
            default:
                throw new HttpError(404, "Unknown address: " + path);
        }
    }

    /** Reads the payment details the browser sent. Card number and CVV are only used for the check and never saved. */
    private static PayInfo payInfo(Map<String, String> p) {
        return PayInfo.of(p.get("method"), p.get("upiId"), p.get("cardNumber"), p.get("expiry"), p.get("cvv"));
    }

    /** The car must belong to the caller. */
    private static Vehicle ownCar(User u, int vehicleId) throws SQLException, VoltGridException {
        Vehicle v = VehicleDao.findById(vehicleId);
        if (v == null || v.getUserId() != u.getId()) throw new VoltGridException("Choose one of your cars first.");
        return v;
    }

    private static String pointsJson(Map<String, Double> points) {
        Json.Obj o = Json.obj();
        for (Map.Entry<String, Double> e : points.entrySet()) o.put(e.getKey(), e.getValue());
        return o.toString();
    }

    /** Station list with the same collection code as the terminal menu: filter, search and sort. */
    private static String stations(Map<String, String> p) throws SQLException {
        StationCatalog catalog = new StationCatalog(StationService.list());
        List<Station> list = catalog.all();
        String q = p.getOrDefault("q", "").trim();
        String city = p.getOrDefault("city", "").trim();
        String type = p.getOrDefault("type", "").trim();
        if (!q.isEmpty()) list = new StationCatalog(list).search(q);
        if (!city.isEmpty()) list = new StationCatalog(list).filter(s -> s.getCity().equalsIgnoreCase(city));
        if (!type.isEmpty()) list = new StationCatalog(list).filter(s -> s.getType().equalsIgnoreCase(type));
        StationCatalog filtered = new StationCatalog(list);
        switch (p.getOrDefault("sort", "distance")) {
            case "furthest": list = filtered.furthestFirst(); break;
            case "name": list = filtered.sortedByName(); break;
            case "price": list = filtered.sortedBy(StationCatalog.BY_PRICE); break;
            case "power": list = filtered.sortedBy(StationCatalog.BY_POWER); break;
            case "rating": list = filtered.sortedBy(StationCatalog.BY_RATING); break;
            default: list = filtered.sortedByDistance();
        }
        return Json.obj().raw("cities", Json.list(Reports.cities(catalog.all()), Json::quote))
                .raw("stations", JsonView.list(list, JsonView::station)).toString();
    }

    @SuppressWarnings("unused")
    private static Map<String, String> unusedKeepImports() {
        return new LinkedHashMap<>();
    }
}
