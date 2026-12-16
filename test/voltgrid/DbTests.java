package voltgrid;

import voltgrid.db.Db;
import voltgrid.db.PaymentDao;
import voltgrid.db.SessionDao;
import voltgrid.db.StationDao;
import voltgrid.db.UserDao;
import voltgrid.db.WalletDao;
import voltgrid.exception.InsufficientBalanceException;
import voltgrid.model.Payment;
import voltgrid.model.Role;
import voltgrid.model.SessionRecord;
import voltgrid.model.User;
import voltgrid.service.AuthService;
import voltgrid.service.PayInfo;
import voltgrid.service.PaymentService;
import voltgrid.service.PromoService;
import voltgrid.service.StationService;
import voltgrid.service.VehicleService;
import voltgrid.util.Config;
import voltgrid.util.Pair;

import java.io.File;
import java.sql.Connection;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Payment tests against a REAL MySQL, in the separate database "voltgrid_test" (wiped at the start).
 * If MySQL cannot be reached the tests are SKIPPED and say so; a skip is not a pass.
 */
public class DbTests {
    static User admin, ana, ben;
    static int stationId, carId;

    public static void main(String[] args) throws Exception {
        if (Config.get("db.name", "voltgrid").equals("voltgrid")) {
            System.out.println("Refusing to run: it would wipe the real database. Use run-tests.sh (it sets -Ddb.name=voltgrid_test).");
            System.exit(2);
        }
        try {
            Db.ensureDatabase();
            try (Connection c = Db.get()) { /* reachable */ }
        } catch (Exception e) {
            System.out.println("SKIPPED: MySQL is not reachable (" + e.getClass().getSimpleName() + ": " + e.getMessage() + ")");
            System.out.println("0 database tests were run. Start MySQL, put the connector jar in lib/ and run again.");
            return;
        }
        Db.dropAll();
        Db.createTables();
        setUp();
        topUp();
        declines();
        payLater();
        walletShortfall();
        refunds();
        promoOncePerDriver();
        System.exit(T.finish());
    }

    static int unpaid(User u, double cost) throws Exception {
        return SessionDao.saveUnpaid(u.getId(), carId, stationId, LocalDateTime.now(), 20, 80, cost / 12, cost);
    }

    static String status(int sessionId) throws Exception {
        return SessionDao.getById(sessionId).getStatus();
    }

    static String upiOk() { return "ravi@upi"; }

    static void setUp() throws Exception {
        int adminId = UserDao.create("Admin", "admin@test.com", "x".repeat(64), Role.ADMIN, "Pune");
        admin = UserDao.findById(adminId);
        ana = AuthService.register("Ana", "ana@test.com", "Passw0rd!", "Pune");
        ben = AuthService.register("Ben", "ben@test.com", "Passw0rd!", "Pune");
        stationId = StationService.add(admin.getId(), "Test Hub", "Pune", "DC", 2, 60, 18, 3);
        carId = VehicleService.add(ana, "Nexon", "MH12AB1234", 40, 50, 20);
    }

    static void topUp() throws Exception {
        System.out.println("== top-up");
        Payment p = PaymentService.topUp(ana, 500, PayInfo.upi(upiOk()));
        T.eq("status SUCCESS", "SUCCESS", p.getStatus());
        T.near("wallet is 500", 500, WalletDao.balance(ana.getId()));
        T.near("user object updated too", 500, ana.getWalletBalance());
        T.check("receipt number looks like VG + digits", p.getReference().matches("VG\\d{16}"));
        T.check("CSV receipt file was written", new File("receipts/payment_" + p.getReference() + ".csv").exists());
        T.check("wallet transaction row was written", WalletDao.transactions(ana.getId()).stream().anyMatch(t -> t.getType().equals("TOPUP") && t.getAmount() == 500));
        Payment card = PaymentService.topUp(ana, 250, PayInfo.card("4242 4242 4242 4242", "12/" + (LocalDate.now().getYear() % 100 + 2), "123"));
        T.eq("card detail is masked in the database", "Card ****4242", card.getDetail());
        T.near("wallet is 750", 750, WalletDao.balance(ana.getId()));
    }

    static void declines() throws Exception {
        System.out.println("== declined payments");
        double before = WalletDao.balance(ana.getId());
        int rowsBefore = PaymentDao.byUser(ana.getId()).size();
        T.throwsMsg("demo decline card 4000 0000 0000 0002", "declined", () -> PaymentService.topUp(ana, 100,
                PayInfo.card("4000 0000 0000 0002", "12/" + (LocalDate.now().getYear() % 100 + 2), "123")));
        T.throwsMsg("UPI id starting with fail", "declined", () -> PaymentService.topUp(ana, 100, PayInfo.upi("fail@upi")));
        T.near("wallet unchanged after declines", before, WalletDao.balance(ana.getId()));
        List<Payment> rows = PaymentDao.byUser(ana.getId());
        T.eq("two FAILED rows were saved", 2L, rows.stream().filter(r -> r.getStatus().equals("FAILED")).count());
        T.eq("payment rows grew by 2", rowsBefore + 2, rows.size());
        T.throwsMsg("invalid card is rejected before the bank (no row)", "Card number", () -> PaymentService.topUp(ana, 100, PayInfo.card("1234 1234 1234 1234", "12/40", "123")));
        T.eq("still only 2 new rows", rowsBefore + 2, PaymentDao.byUser(ana.getId()).size());
    }

    static void payLater() throws Exception {
        System.out.println("== pay later");
        int s1 = unpaid(ana, 288);
        T.eq("session starts UNPAID", "UNPAID", status(s1));
        T.eq("unpaid count is 1", 1, PaymentDao.unpaidCount(ana.getId()));
        double before = WalletDao.balance(ana.getId());
        Payment p = PaymentService.payUnpaid(ana, s1, PayInfo.upi(upiOk()));
        T.eq("session is COMPLETED after UPI payment", "COMPLETED", status(s1));
        T.near("UPI payment does not touch the wallet", before, WalletDao.balance(ana.getId()));
        T.eq("payment kind CHARGE", "CHARGE", p.getKind());
        T.eq("payment is linked to the session", s1, p.getSessionId());
        T.throwsMsg("paying the same session twice", "not waiting for payment", () -> PaymentService.payUnpaid(ana, s1, PayInfo.upi(upiOk())));
        int s2 = unpaid(ana, 100);
        PaymentService.payUnpaid(ana, s2, PayInfo.wallet());
        T.near("wallet payment takes 100 from the wallet", before - 100, WalletDao.balance(ana.getId()));
        int s3 = unpaid(ana, 80);
        T.throwsMsg("someone else's session", "not one of your sessions", () -> PaymentService.payUnpaid(ben, s3, PayInfo.wallet()));
        T.eq("that session is still UNPAID", "UNPAID", status(s3));
        T.eq("declined pay-later leaves session UNPAID", "UNPAID", tryDecline(s3));
    }

    static String tryDecline(int sessionId) throws Exception {
        try { PaymentService.payUnpaid(ana, sessionId, PayInfo.upi("fail@upi")); } catch (Exception e) { /* expected */ }
        return status(sessionId);
    }

    static void walletShortfall() throws Exception {
        System.out.println("== wallet too low (transaction rollback)");
        int big = unpaid(ana, 99999);
        double before = WalletDao.balance(ana.getId());
        int txBefore = WalletDao.transactions(ana.getId()).size();
        int paymentsBefore = PaymentDao.byUser(ana.getId()).size();
        try {
            PaymentService.payUnpaid(ana, big, PayInfo.wallet());
            T.check("InsufficientBalanceException expected", false);
        } catch (InsufficientBalanceException e) {
            T.check("InsufficientBalanceException thrown", true);
        }
        T.eq("session still UNPAID", "UNPAID", status(big));
        T.near("wallet unchanged", before, WalletDao.balance(ana.getId()));
        T.eq("no wallet transaction was left behind", txBefore, WalletDao.transactions(ana.getId()).size());
        T.eq("no payment row was left behind", paymentsBefore, PaymentDao.byUser(ana.getId()).size());
    }

    static void refunds() throws Exception {
        System.out.println("== refunds");
        int paid = unpaid(ana, 200);
        PaymentService.payUnpaid(ana, paid, PayInfo.upi(upiOk()));
        double before = WalletDao.balance(ana.getId());
        T.throwsMsg("a driver cannot refund", "Only an admin", () -> PaymentService.refund(ana, paid));
        Payment r = PaymentService.refund(admin, paid);
        T.eq("refund payment kind", "REFUND", r.getKind());
        T.near("refund amount is the session cost", 200, r.getAmount());
        T.near("money went back to the wallet", before + 200, WalletDao.balance(ana.getId()));
        T.eq("session is REFUNDED", "REFUNDED", status(paid));
        T.throwsMsg("second refund is refused", "already refunded", () -> PaymentService.refund(admin, paid));
        int never = unpaid(ana, 50);
        T.throwsMsg("UNPAID session cannot be refunded", "never paid", () -> PaymentService.refund(admin, never));
        T.throwsMsg("missing session", "does not exist", () -> PaymentService.refund(admin, 999999));
    }

    static void promoOncePerDriver() throws Exception {
        System.out.println("== promo codes and tiers");
        PromoService.checkCode(ana.getId(), "WELCOME10");
        T.check("unused code passes the check", true);
        T.throwsMsg("unknown code", "Unknown promo code", () -> PromoService.checkCode(ana.getId(), "NOPE"));
        Pair<String, Double> d = PromoService.bestDiscount(ana.getId(), "WELCOME10", 288);
        T.eq("WELCOME10 wins for a new driver", "WELCOME10", d.getFirst());
        T.near("10% of 288", 28.8, d.getSecond());
        Pair<String, Double> flat = PromoService.bestDiscount(ana.getId(), "FLAT50", 288);
        T.eq("FLAT50 beats WELCOME10-size discount on 288 (50 > 28.8)", 50.0, flat.getSecond());
        Pair<String, Double> none = PromoService.bestDiscount(ana.getId(), "", 288);
        T.near("no code, Bronze tier: no discount", 0, none.getSecond());
        SessionDao.saveAndPay(ana.getId(), carId, stationId, "Test Hub", LocalDateTime.now(), 20, 80, 24, 259.2, 28.8, "WELCOME10", "COMPLETED");
        T.check("promo is now marked used", PaymentDao.promoUsed(ana.getId(), "WELCOME10"));
        T.throwsMsg("same driver cannot reuse it", "already used", () -> PromoService.checkCode(ana.getId(), "WELCOME10"));
        PromoService.checkCode(ben.getId(), "WELCOME10");
        T.check("another driver can still use it", true);
        T.near("lifetime spend counts charges minus refunds", 288 + 100 + 259.2, PaymentDao.lifetimeSpend(ana.getId()));
    }
}
