package voltgrid.service;

/**
 * MEMBER 4 - FUNCTIONAL INTERFACE for money off. Each promo code is a LAMBDA:
 *     amount -> amount * 0.10      (10 percent off)
 */
@FunctionalInterface
public interface Discount {
    /** How many rupees to take off an amount. */
    double off(double amount);
}
