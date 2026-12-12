package voltgrid.model;

import java.time.LocalDateTime;

/** MEMBER 1 - one wallet movement. type = TOPUP (money in) or CHARGE (money out, amount is negative). */
public class WalletTxn {
    private final int id;
    private final String type, note;
    private final double amount, balanceAfter;
    private final LocalDateTime time;

    public WalletTxn(int id, String type, double amount, double balanceAfter, String note, LocalDateTime time) {
        this.id = id;
        this.type = type;
        this.amount = amount;
        this.balanceAfter = balanceAfter;
        this.note = note;
        this.time = time;
    }

    public int getId() { return id; }
    public String getType() { return type; }
    public double getAmount() { return amount; }
    public double getBalanceAfter() { return balanceAfter; }
    public String getNote() { return note; }
    public LocalDateTime getTime() { return time; }
}
