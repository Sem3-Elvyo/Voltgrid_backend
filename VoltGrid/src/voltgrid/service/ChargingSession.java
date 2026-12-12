package voltgrid.service;

import voltgrid.db.LogDao;
import voltgrid.db.SessionDao;
import voltgrid.db.WalletDao;
import voltgrid.exception.InsufficientBalanceException;
import voltgrid.exception.VoltGridException;
import voltgrid.model.SessionRecord;
import voltgrid.model.Station;
import voltgrid.model.User;
import voltgrid.model.Vehicle;
import voltgrid.pricing.CostCalculator;
import voltgrid.pricing.Tariff;
import voltgrid.db.PaymentDao;
import voltgrid.model.Payment;
import voltgrid.util.Config;
import voltgrid.util.Pair;
import voltgrid.util.TextUtil;

import java.io.IOException;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * MEMBER 3 - charging runs on its OWN THREAD, so the menu (or the web page) stays usable while the car charges.
 *  - Runnable              : the job the thread runs (run method)
 *  - volatile stopRequested: the stopping thread writes it, the charging thread must see the newest value
 *  - synchronized methods  : the charging thread updates the numbers, other threads read them
 *  - when the session ends it saves itself to the database (and the wallet pays), then writes a receipt file
 * Several drivers can charge at the same time (web), so running sessions are kept in a Map: user id -> session.
 */
public class ChargingSession implements Runnable {
    public static final double SPEED = Config.getDouble("sim.speed", 120);    // 1 real second = SPEED simulated seconds

    private static final Map<Integer, ChargingSession> RUNNING = new HashMap<>();
    private static final Map<Integer, String> LAST_MESSAGE = new HashMap<>(); // result text for the web page, per user

    private final User user;
    private final Vehicle vehicle;
    private final Station station;
    private final double pricePerKwh, targetSoc, startSoc;
    private final String promoCode;                              // "" = no promo code
    private final LocalDateTime startedAt = LocalDateTime.now();
    private final Thread thread;

    private double soc, energyKwh, cost;
    private volatile boolean stopRequested = false;
    private boolean saved = false;
    private int sessionId = 0;

    private ChargingSession(User user, Vehicle vehicle, Station station, double targetSoc, double pricePerKwh, String promoCode) {
        this.user = user;
        this.vehicle = vehicle;
        this.station = station;
        this.targetSoc = targetSoc;
        this.pricePerKwh = pricePerKwh;
        this.promoCode = promoCode;
        this.startSoc = vehicle.getSoc();
        this.soc = vehicle.getSoc();
        this.thread = new Thread(this, "charging-" + user.getId());
        this.thread.setDaemon(true);                             // daemon: does not keep the program alive
    }

    // ---------------- static helpers (who is charging?) ----------------

    /** Checks everything, then starts the background thread. */
    public static synchronized ChargingSession start(User u, Vehicle v, Station s, double target, Tariff plan, String promo)
            throws VoltGridException, SQLException {
        if (RUNNING.containsKey(u.getId())) {
            throw new IllegalStateException("You already have a charging session running.");     // unchecked
        }
        if (v.getUserId() != u.getId()) {
            throw new VoltGridException("That car does not belong to you.");                     // checked
        }
        if (!s.isAvailable()) {
            throw new VoltGridException(s.getName() + " is not available right now.");
        }
        if (target > 100 || target <= v.getSoc()) {
            throw new VoltGridException("Target must be above the current charge ("
                    + String.format("%.1f", v.getSoc()) + "%) and at most 100%.");
        }
        if (countAt(s.getId()) >= s.getPorts()) {
            throw new VoltGridException("All " + s.getPorts() + " port(s) at " + s.getName() + " are charging right now.");
        }
        String code = promo == null ? "" : promo.trim().toUpperCase();
        if (!code.isEmpty()) PromoService.checkCode(u.getId(), code);            // unknown or already used -> exception
        double price = plan.priceFor(s.getPricePerKwh(), LocalTime.now().getHour());   // POLYMORPHISM: any Tariff works
        double estimate = CostCalculator.energyKwh(v, v.getSoc(), target) * price;
        double balance = WalletDao.balance(u.getId());
        if (balance < estimate) {
            throw new InsufficientBalanceException(estimate, balance);                  // our own subclass of VoltGridException
        }
        ChargingSession session = new ChargingSession(u, v, s, target, price, code);
        RUNNING.put(u.getId(), session);
        LAST_MESSAGE.remove(u.getId());
        session.thread.start();                                  // start() creates the new thread, which calls run()
        return session;
    }

    /** The running session of this user, or null. */
    public static synchronized ChargingSession getFor(int userId) {
        return RUNNING.get(userId);
    }

    /** How many cars are charging at this station right now. */
    public static synchronized int countAt(int stationId) {
        int n = 0;
        for (ChargingSession s : RUNNING.values()) {
            if (s.station.getId() == stationId) n++;
        }
        return n;
    }

    /** Text about the session that just ended (shown once, then forgotten). Used by the web page. */
    public static synchronized String takeLastMessage(int userId) {
        return LAST_MESSAGE.remove(userId);
    }

    private static synchronized void clear(int userId, String message) {
        RUNNING.remove(userId);
        LAST_MESSAGE.put(userId, message);
    }

    /** Called when the program exits, so running sessions are saved instead of lost. */
    public static void stopAll() {
        List<ChargingSession> copy;
        synchronized (ChargingSession.class) {                   // SYNCHRONIZED BLOCK: lock only while we copy the list
            copy = new ArrayList<>(RUNNING.values());
        }
        for (ChargingSession s : copy) {                         // stop outside the lock (finish() needs it, so no deadlock)
            s.stopAndWait();
        }
    }

    // ---------------- the thread's job ----------------

    @Override
    public void run() {
        double limitKw = Math.min(station.getPowerKw(), vehicle.getMaxKw());   // the slower of car and charger wins
        boolean completed = false;
        try {
            while (!stopRequested) {
                completed = tick(limitKw);
                if (completed) break;
                Thread.sleep(1000);                              // wait one real second
            }
        } catch (InterruptedException e) {
            // somebody asked to stop: sleep() was interrupted, so we just fall through
        } finally {
            finish(completed ? "COMPLETED" : "STOPPED");         // finally: always saves, whatever happened
        }
    }

    /** One step = SPEED simulated seconds of charging. Returns true when the target is reached. */
    private synchronized boolean tick(double limitKw) {
        double wanted = limitKw * SPEED / 3600.0;                // energy (kWh) in this step
        double remaining = (targetSoc - soc) / 100.0 * vehicle.getBatteryKwh();
        double e = Math.min(wanted, remaining);                  // do not go past the target
        soc += e / vehicle.getBatteryKwh() * 100.0;
        energyKwh += e;
        cost += e * pricePerKwh;
        return soc >= targetSoc - 0.0001;
    }

    // ---------------- called by other threads (menu / web) ----------------

    public void stopAndWait() {
        stopRequested = true;
        thread.interrupt();                                      // wake the thread if it is sleeping
        try {
            thread.join(5000);                                   // wait (max 5 s) until it has finished and saved
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Waits until the charging thread is finished (used by the tests). */
    public void waitUntilDone(long millis) throws InterruptedException {
        thread.join(millis);
    }

    // synchronized getters: we never read half-updated numbers
    public synchronized double getSoc() { return soc; }
    public synchronized double getEnergyKwh() { return energyKwh; }
    public synchronized double getCost() { return cost; }
    public synchronized int getSessionId() { return sessionId; }
    public double getTargetSoc() { return targetSoc; }
    public double getPricePerKwh() { return pricePerKwh; }
    public Station getStation() { return station; }
    public Vehicle getVehicle() { return vehicle; }
    public Thread.State getThreadState() { return thread.getState(); }

    /** Live metrics as one line of text. */
    public synchronized String statusLine() {
        return String.format("%s %5.1f%% -> %.0f%% | %.2f kWh | Rs.%.2f | at %s",
                TextUtil.bar(soc, 20), soc, targetSoc, energyKwh, cost, station.getName());
    }

    /** Save the session, pay from the wallet, write the receipt. Runs once, when the session ends. */
    private synchronized void finish(String status) {
        if (saved) return;
        saved = true;
        if (energyKwh < 0.001) {
            clear(user.getId(), "Charging stopped before any energy was delivered. Nothing saved.");
            System.out.println("\n[INFO] Charging stopped before any energy was delivered. Nothing saved.");
            return;
        }
        double gross = Math.round(cost * 100.0) / 100.0;
        String message = "";
        try {
            try {
                Pair<String, Double> deal = PromoService.bestDiscount(user.getId(), promoCode, gross);   // promo or tier: the best one
                double off = deal.getSecond();
                double net = Math.round((gross - off) * 100.0) / 100.0;
                sessionId = SessionDao.saveAndPay(user.getId(), vehicle.getId(), station.getId(), station.getName(),
                        startedAt, startSoc, soc, energyKwh, net, off, deal.getFirst(), status);
                message = String.format("Session %s at %s: %.2f kWh, battery now %.1f%%, paid Rs.%.2f%s.",
                        status.toLowerCase(), station.getName(), energyKwh, soc, net,
                        off > 0 ? String.format(" (you saved Rs.%.2f with %s)", off, deal.getFirst()) : "");
            } catch (InsufficientBalanceException e) {          // subclass first, then the general case below
                sessionId = SessionDao.saveUnpaid(user.getId(), vehicle.getId(), station.getId(), startedAt,
                        startSoc, soc, energyKwh, gross);
                message = String.format("Session saved as UNPAID (Rs.%.2f): your wallet was too low. Pay it in Wallet & payments.", gross);
            }
            vehicle.setSoc(soc);
            LogDao.add(user.getId(), "CHARGE", String.format("%.2f kWh at %s, Rs.%.2f", energyKwh, station.getName(), gross));
            writeReceipts();
        } catch (SQLException e) {
            message = "Could not save the session: " + e.getMessage();
        } catch (IOException e) {
            message += " (receipt file could not be written)";
        }
        clear(user.getId(), message);
        System.out.println("\n[SAVED] " + message);
    }

    /** Text receipt for the session + CSV receipt for the payment (when it was paid). */
    private void writeReceipts() throws SQLException, IOException {
        SessionRecord record = SessionDao.getById(sessionId);
        if (record == null) return;
        FileService.writeReceipt(record);
        Payment payment = PaymentDao.findBySession(sessionId);
        if (payment != null) FileService.writePaymentReceiptCsv(payment, record);
    }
}
