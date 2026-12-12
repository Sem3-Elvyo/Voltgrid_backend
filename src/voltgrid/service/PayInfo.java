package voltgrid.service;

/**
 * MEMBER 2 - how the driver wants to pay. One small object instead of five loose parameters.
 * The card number and CVV only live in memory for the moment of the payment: they are NEVER saved.
 */
public class PayInfo {
    public final String method, upiId, cardNumber, expiry, cvv;

    private PayInfo(String method, String upiId, String cardNumber, String expiry, String cvv) {
        this.method = method;
        this.upiId = upiId == null ? "" : upiId;
        this.cardNumber = cardNumber == null ? "" : cardNumber;
        this.expiry = expiry == null ? "" : expiry;
        this.cvv = cvv == null ? "" : cvv;
    }

    public static PayInfo wallet() {
        return new PayInfo("WALLET", null, null, null, null);
    }

    public static PayInfo upi(String upiId) {
        return new PayInfo("UPI", upiId, null, null, null);
    }

    public static PayInfo card(String number, String expiry, String cvv) {
        return new PayInfo("CARD", null, number, expiry, cvv);
    }

    /** Builds the right PayInfo from a method name (used by the web layer). */
    public static PayInfo of(String method, String upiId, String cardNumber, String expiry, String cvv) {
        String m = method == null ? "" : method.trim().toUpperCase();
        return new PayInfo(m, upiId, cardNumber, expiry, cvv);
    }
}
