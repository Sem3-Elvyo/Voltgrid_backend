package voltgrid.service;

import voltgrid.db.LogDao;
import voltgrid.db.PaymentDao;
import voltgrid.db.SessionDao;
import voltgrid.db.UserDao;
import voltgrid.exception.VoltGridException;
import voltgrid.model.Payment;
import voltgrid.model.SessionRecord;
import voltgrid.model.User;

import java.io.IOException;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.YearMonth;

/**
 * MEMBER 2 - PAYMENTS. Checks the payment details, asks the (demo) gateway, saves the payment in one transaction
 * and writes a CSV receipt. NO REAL MONEY MOVES: this is a classroom simulation.
 * Demo gateway rules: a card number ending in 0002 is declined, and a UPI id starting with "fail" is declined.
 */
public class PaymentService {
    public static final double MIN_TOPUP = 10, MAX_TOPUP = 10000;

    // ---------------------------------------------------------------- checks (Strings, loops, regular expression)

    /** UPI id looks like name@bank. */
    public static boolean isValidUpi(String id) {
        return id != null && id.trim().matches("[a-zA-Z0-9._-]{2,}@[a-zA-Z]{2,}");
    }

    /** LUHN algorithm: the check every real card number passes. Double every second digit from the right. */
    public static boolean luhn(String digits) {
        int sum = 0;
        boolean doubleIt = false;
        for (int i = digits.length() - 1; i >= 0; i--) {
            int d = digits.charAt(i) - '0';
            if (doubleIt) {
                d *= 2;
                if (d > 9) d -= 9;
            }
            sum += d;
            doubleIt = !doubleIt;
        }
        return sum % 10 == 0;
    }

    /** Expiry like 08/29. The card is valid until the END of that month. */
    public static boolean isValidExpiry(String mmyy) {
        if (mmyy == null || !mmyy.trim().matches("(0[1-9]|1[0-2])/\\d{2}")) return false;
        int month = Integer.parseInt(mmyy.trim().substring(0, 2));
        int year = 2000 + Integer.parseInt(mmyy.trim().substring(3));
        return !YearMonth.of(year, month).atEndOfMonth().isBefore(LocalDate.now());
    }

    /** Validates the details and returns the text we may store ("Card ****4242", the UPI id or "wallet"). */
    public static String check(PayInfo p, boolean walletAllowed) throws VoltGridException {
        switch (p.method) {
            case "WALLET":
                if (!walletAllowed) throw new VoltGridException("You cannot top up the wallet from the wallet.");
                return "wallet";
            case "UPI":
                if (!isValidUpi(p.upiId)) throw new VoltGridException("UPI id must look like name@bank.");
                return p.upiId.trim().toLowerCase();
            case "CARD":
                String digits = p.cardNumber.replace(" ", "").replace("-", "");
                if (!digits.matches("\\d{16}") || !luhn(digits)) throw new VoltGridException("Card number is not valid (16 digits).");
                if (!isValidExpiry(p.expiry)) throw new VoltGridException("Card expiry must look like MM/YY and not be in the past.");
                if (!p.cvv.matches("\\d{3}")) throw new VoltGridException("CVV must have 3 digits.");
                return "Card ****" + digits.substring(12);
            default:
                throw new VoltGridException("Choose a payment method: UPI, CARD or WALLET.");
        }
    }

    /** The demo bank. Throws when the payment is declined (and writes a FAILED row). */
    private static void gateway(User user, String kind, PayInfo p, String detail, double amount) throws VoltGridException, SQLException {
        boolean declined = (p.method.equals("CARD") && p.cardNumber.replace(" ", "").endsWith("0002"))
                || (p.method.equals("UPI") && p.upiId.toLowerCase().startsWith("fail"));
        if (declined) {
            PaymentDao.recordFailed(user.getId(), kind, p.method, detail, amount);
            LogDao.add(user.getId(), "PAYMENT_FAILED", p.method + " payment of Rs." + amount + " was declined");
            throw new VoltGridException("Payment declined by the bank (demo). Please try another method.");
        }
    }

    // ---------------------------------------------------------------- the three payment actions

    /** Adds money to the wallet by UPI or card. Returns the payment (its reference is the receipt number). */
    public static Payment topUp(User user, double amount, PayInfo info) throws VoltGridException, SQLException {
        if (Double.isNaN(amount) || amount < MIN_TOPUP || amount > MAX_TOPUP) {
            throw new VoltGridException("Top-up must be from Rs." + (int) MIN_TOPUP + " to Rs." + (int) MAX_TOPUP + ".");
        }
        String detail = check(info, false);
        gateway(user, "TOPUP", info, detail, amount);
        Payment p = PaymentDao.topUp(user.getId(), amount, info.method, detail);
        user.setWalletBalance(UserDao.findById(user.getId()).getWalletBalance());
        LogDao.add(user.getId(), "TOPUP", String.format("Added Rs.%.2f by %s (%s)", amount, info.method, p.getReference()));
        saveReceipt(p, null);
        return p;
    }

    /** Pays a session that ended UNPAID. */
    public static Payment payUnpaid(User user, int sessionId, PayInfo info) throws VoltGridException, SQLException {
        String detail = check(info, true);
        SessionRecord session = SessionDao.getById(sessionId);
        if (session == null || session.getUserId() != user.getId()) throw new VoltGridException("That is not one of your sessions.");
        gateway(user, "CHARGE", info, detail, session.getCost());
        Payment p = PaymentDao.settleUnpaid(user.getId(), sessionId, info.method, detail);
        user.setWalletBalance(UserDao.findById(user.getId()).getWalletBalance());
        LogDao.add(user.getId(), "PAY_LATER", String.format("Paid session #%d by %s (%s)", sessionId, info.method, p.getReference()));
        saveReceipt(p, SessionDao.getById(sessionId));
        return p;
    }

    /** Admin only: money goes back to the driver's wallet. */
    public static Payment refund(User admin, int sessionId) throws VoltGridException, SQLException {
        if (!admin.isAdmin()) throw new VoltGridException("Only an admin can refund.");
        Payment p = PaymentDao.refund(sessionId);
        LogDao.add(admin.getId(), "REFUND", String.format("Refunded Rs.%.2f for session #%d (%s)", p.getAmount(), sessionId, p.getReference()));
        saveReceipt(p, SessionDao.getById(sessionId));
        return p;
    }

    /** The CSV receipt is a bonus: if the file cannot be written, the payment is still valid. */
    private static void saveReceipt(Payment p, SessionRecord session) {
        try {
            FileService.writePaymentReceiptCsv(p, session);
        } catch (IOException e) {
            System.out.println("[WARN] Payment saved, but the receipt file could not be written: " + e.getMessage());
        }
    }
}
