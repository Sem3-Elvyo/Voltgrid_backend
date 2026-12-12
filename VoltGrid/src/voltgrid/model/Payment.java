package voltgrid.model;

import java.time.LocalDateTime;

/**
 * MEMBER 1 - one row of the payments table.
 * kind   : TOPUP (money added to the wallet), CHARGE (paying for a session), REFUND (money given back)
 * method : UPI, CARD or WALLET.   status: SUCCESS or FAILED.
 * amount is what was really paid; amount + discount = the price before the discount.
 */
public class Payment {
    private final int id, userId, sessionId;               // sessionId is 0 when the payment is not about a session
    private final String userName, kind, method, detail, promo, reference, status;
    private final double amount, discount;
    private final LocalDateTime time;

    public Payment(int id, int userId, String userName, int sessionId, String kind, String method, String detail,
                   double amount, double discount, String promo, String reference, String status, LocalDateTime time) {
        this.id = id;
        this.userId = userId;
        this.userName = userName;
        this.sessionId = sessionId;
        this.kind = kind;
        this.method = method;
        this.detail = detail;
        this.amount = amount;
        this.discount = discount;
        this.promo = promo == null ? "" : promo;
        this.reference = reference;
        this.status = status;
        this.time = time;
    }

    public int getId() { return id; }
    public int getUserId() { return userId; }
    public String getUserName() { return userName; }
    public int getSessionId() { return sessionId; }
    public String getKind() { return kind; }
    public String getMethod() { return method; }
    public String getDetail() { return detail; }
    public double getAmount() { return amount; }
    public double getDiscount() { return discount; }
    public String getPromo() { return promo; }
    public String getReference() { return reference; }
    public String getStatus() { return status; }
    public LocalDateTime getTime() { return time; }
}
