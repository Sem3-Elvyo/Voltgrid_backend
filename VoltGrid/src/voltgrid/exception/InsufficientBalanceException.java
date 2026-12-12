package voltgrid.exception;

/**
 * MEMBER 1 - a more specific exception (INHERITANCE of exceptions).
 * Because it extends VoltGridException, "catch (VoltGridException e)" also catches it,
 * but a catch for this class placed FIRST can handle the wallet problem differently.
 */
public class InsufficientBalanceException extends VoltGridException {
    private static final long serialVersionUID = 1L;

    private final double needed, available;

    public InsufficientBalanceException(double needed, double available) {
        super(String.format("Wallet balance is too low: Rs.%.2f needed, Rs.%.2f available. Top up your wallet first.", needed, available));
        this.needed = needed;
        this.available = available;
    }

    public double getNeeded() { return needed; }
    public double getAvailable() { return available; }
}
