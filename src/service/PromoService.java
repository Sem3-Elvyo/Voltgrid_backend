package voltgrid.service;

import voltgrid.db.PaymentDao;
import voltgrid.exception.VoltGridException;
import voltgrid.util.Pair;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * MEMBER 4 - promo codes and membership tiers. Both give a Discount (a lambda); the BEST one wins (no stacking).
 *   promo codes: WELCOME10 (10% off, max Rs.100), FLAT50 (Rs.50 off when the bill is Rs.200+), GREEN5 (5% off)
 *   tiers by lifetime spend: Bronze 0%, Silver (Rs.2000+) 2%, Gold (Rs.5000+) 5%
 * A promo code can be used once per driver.
 */
public class PromoService {
    private static final Map<String, Discount> CODES = new LinkedHashMap<>();

    static {
        CODES.put("WELCOME10", amount -> Math.min(100, amount * 0.10));
        CODES.put("FLAT50", amount -> amount >= 200 ? 50 : 0);
        CODES.put("GREEN5", amount -> amount * 0.05);
    }

    public static java.util.Set<String> codes() {
        return CODES.keySet();
    }

    public static String tierOf(double lifetimeSpend) {
        if (lifetimeSpend >= 5000) return "Gold";
        if (lifetimeSpend >= 2000) return "Silver";
        return "Bronze";
    }

    public static double tierPercent(String tier) {
        switch (tier) {
            case "Gold": return 0.05;
            case "Silver": return 0.02;
            default: return 0;
        }
    }

    /** Throws a clear message when the code does not exist or this driver already used it. */
    public static void checkCode(int userId, String code) throws VoltGridException, SQLException {
        if (!CODES.containsKey(code)) throw new VoltGridException("Unknown promo code. Valid codes: " + CODES.keySet());
        if (PaymentDao.promoUsed(userId, code)) throw new VoltGridException("You have already used " + code + ".");
    }

    /** The best discount for this bill: (label, rupees off). Label is the promo code or e.g. GOLD-TIER. ("" , 0) = no discount. */
    public static Pair<String, Double> bestDiscount(int userId, String code, double amount) throws SQLException {
        List<Pair<String, Double>> options = new ArrayList<>();
        String tier = tierOf(PaymentDao.lifetimeSpend(userId));
        if (tierPercent(tier) > 0) options.add(new Pair<>(tier.toUpperCase() + "-TIER", amount * tierPercent(tier)));
        if (code != null && CODES.containsKey(code)) options.add(new Pair<>(code, CODES.get(code).off(amount)));
        return options.stream()
                .filter(o -> o.getSecond() > 0)
                .max(Comparator.comparingDouble((Pair<String, Double> o) -> o.getSecond()))
                .map(o -> new Pair<>(o.getFirst(), Math.round(o.getSecond() * 100.0) / 100.0))
                .orElse(new Pair<>("", 0.0));
    }
}
