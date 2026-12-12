package voltgrid;

import voltgrid.exception.VoltGridException;
import voltgrid.model.Payment;
import voltgrid.pricing.CostCalculator;
import voltgrid.pricing.FlatTariff;
import voltgrid.pricing.PeakTariff;
import voltgrid.service.PayInfo;
import voltgrid.service.PaymentService;
import voltgrid.service.PromoService;
import voltgrid.service.FileService;
import voltgrid.model.Vehicle;
import voltgrid.util.CsvUtil;
import voltgrid.util.Json;
import voltgrid.util.Lists;
import voltgrid.util.TextUtil;
import voltgrid.web.JsonView;

import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

/** Tests that need NO database. Run with run-tests.sh. */
public class UnitTests {
    public static void main(String[] args) throws Exception {
        paymentRules();
        cardDetailsAreNeverReturned();
        promoAndTiers();
        pricing();
        helpers();
        json();
        receiptCsv();
        System.exit(T.finish());
    }

    static void paymentRules() {
        System.out.println("== payment rules");
        T.check("UPI ravi@upi is valid", PaymentService.isValidUpi("ravi@upi"));
        T.check("UPI without @ is invalid", !PaymentService.isValidUpi("raviupi"));
        T.check("UPI with empty bank is invalid", !PaymentService.isValidUpi("ravi@"));
        T.check("UPI null is invalid", !PaymentService.isValidUpi(null));
        T.check("Luhn: 4242424242424242 passes", PaymentService.luhn("4242424242424242"));
        T.check("Luhn: 4000000000000002 passes (demo decline card is a real-looking number)", PaymentService.luhn("4000000000000002"));
        T.check("Luhn: 1234123412341234 fails", !PaymentService.luhn("1234123412341234"));
        int y = LocalDate.now().getYear() % 100;
        T.check("expiry next year is valid", PaymentService.isValidExpiry("12/" + String.format("%02d", y + 1)));
        T.check("expiry last year is invalid", !PaymentService.isValidExpiry("01/" + String.format("%02d", y - 1)));
        T.check("expiry month 13 is invalid", !PaymentService.isValidExpiry("13/30"));
        T.check("expiry without slash is invalid", !PaymentService.isValidExpiry("0830"));
        String ok = "12/" + String.format("%02d", y + 2);
        T.throwsMsg("top-up with WALLET is refused", "wallet", () -> PaymentService.check(PayInfo.wallet(), false));
        T.throwsMsg("bad UPI is refused", "UPI id", () -> PaymentService.check(PayInfo.upi("nope"), false));
        T.throwsMsg("bad card number is refused", "Card number", () -> PaymentService.check(PayInfo.card("1234 1234 1234 1234", ok, "123"), false));
        T.throwsMsg("short card number is refused", "Card number", () -> PaymentService.check(PayInfo.card("4242", ok, "123"), false));
        T.throwsMsg("expired card is refused", "expiry", () -> PaymentService.check(PayInfo.card("4242 4242 4242 4242", "01/20", "123"), false));
        T.throwsMsg("2-digit CVV is refused", "CVV", () -> PaymentService.check(PayInfo.card("4242 4242 4242 4242", ok, "12"), false));
        T.throwsMsg("unknown method is refused", "Choose a payment method", () -> PaymentService.check(PayInfo.of("CASH", null, null, null, null), false));
        T.throwsMsg("top-up below minimum is refused", "Top-up must be", () -> PaymentService.topUp(null, 5, PayInfo.upi("a@upi")));
        T.throwsMsg("top-up above maximum is refused", "Top-up must be", () -> PaymentService.topUp(null, 10001, PayInfo.upi("a@upi")));
        T.throwsMsg("top-up NaN is refused", "Top-up must be", () -> PaymentService.topUp(null, Double.NaN, PayInfo.upi("a@upi")));
    }

    static void cardDetailsAreNeverReturned() throws VoltGridException {
        System.out.println("== card privacy");
        int y = LocalDate.now().getYear() % 100 + 2;
        String stored = PaymentService.check(PayInfo.card("4242-4242 4242-4242", "12/" + y, "999"), false);
        T.eq("stored text is only the last 4 digits", "Card ****4242", stored);
        T.check("stored text has no CVV", !stored.contains("999"));
        T.eq("UPI id is stored lower case", "ravi@upi", PaymentService.check(PayInfo.upi(" Ravi@UPI "), false));
        T.eq("wallet payment is stored as 'wallet'", "wallet", PaymentService.check(PayInfo.wallet(), true));
    }

    static void promoAndTiers() {
        System.out.println("== promo codes and tiers");
        T.eq("Bronze below 2000", "Bronze", PromoService.tierOf(1999.99));
        T.eq("Silver at 2000", "Silver", PromoService.tierOf(2000));
        T.eq("Gold at 5000", "Gold", PromoService.tierOf(5000));
        T.near("Bronze 0%", 0, PromoService.tierPercent("Bronze"));
        T.near("Silver 2%", 0.02, PromoService.tierPercent("Silver"));
        T.near("Gold 5%", 0.05, PromoService.tierPercent("Gold"));
        T.check("the three promo codes exist", PromoService.codes().containsAll(Arrays.asList("WELCOME10", "FLAT50", "GREEN5")));
    }

    static void pricing() {
        System.out.println("== pricing");
        T.near("flat tariff never changes the price", 20, new FlatTariff().priceFor(20, 19));
        T.near("peak tariff 19:00 is x1.25", 25, new PeakTariff().priceFor(20, 19));
        T.near("peak tariff 23:00 is x0.80", 16, new PeakTariff().priceFor(20, 23));
        T.near("peak tariff 12:00 is the base price", 20, new PeakTariff().priceFor(20, 12));
        Vehicle v = new Vehicle(1, 1, "Test", "MH12AB1234", 40, 50, 20);
        T.near("energy from 20% to 80% of a 40 kWh battery = 24 kWh", 24, CostCalculator.energyKwh(v, 20, 80));
        T.near("going down gives 0 kWh", 0, CostCalculator.energyKwh(v, 80, 20));
        T.check("plan 1 is flat, plan 2 is peak", CostCalculator.planFor(1) instanceof FlatTariff && CostCalculator.planFor(2) instanceof PeakTariff);
    }

    static void helpers() {
        System.out.println("== helpers");
        List<Integer> nums = Arrays.asList(1, 2, 3, 4, 5, 6, 7);
        T.eq("page 2 of size 3", Arrays.asList(4, 5, 6), Lists.pageOf(nums, 2, 3));
        T.eq("page past the end is empty", Arrays.asList(), Lists.pageOf(nums, 9, 3));
        T.eq("CSV text() blocks formula injection", "'=SUM(A1)", CsvUtil.text("=SUM(A1)"));
        T.eq("CSV line quotes a comma", "a,\"b,c\",1", CsvUtil.line("a", "b,c", 1));
        T.check("email check accepts a normal email", TextUtil.isValidEmail("demo@voltgrid.com"));
        T.check("email check rejects text without @", !TextUtil.isValidEmail("demo.voltgrid.com"));
    }

    static void json() throws Exception {
        System.out.println("== JSON for the web page");
        T.eq("Json escapes quotes", "\"a\\\"b\"", Json.quote("a\"b"));
        Payment p = new Payment(1, 2, "Priya \"Q\"", 7, "CHARGE", "CARD", "Card ****4242", 90, 10, "WELCOME10", "VG1", "SUCCESS", LocalDateTime.of(2026, 12, 12, 15, 30, 45));
        String s = JsonView.payment(p);
        T.check("payment JSON has reference, status and amount", s.contains("\"reference\":\"VG1\"") && s.contains("\"status\":\"SUCCESS\"") && s.contains("\"amount\":90.0"));
        T.check("payment JSON time is yyyy-MM-ddTHH:mm", s.contains("\"time\":\"2026-12-12T15:30\""));
        T.check("payment JSON escapes the customer name", s.contains("Priya \\\"Q\\\""));
        T.check("payment JSON never contains a card number field", !s.contains("cardNumber") && !s.contains("cvv"));
        Payment noPromo = new Payment(2, 2, "A", 0, "TOPUP", "UPI", "a@upi", 100, 0, null, "VG2", "FAILED", LocalDateTime.now());
        T.check("null promo becomes empty text", JsonView.payment(noPromo).contains("\"promo\":\"\""));
    }

    static void receiptCsv() throws Exception {
        System.out.println("== CSV receipt file");
        Payment p = new Payment(1, 2, "=cmd|' /C calc'!A0", 0, "TOPUP", "CARD", "Card ****4242", 500, 0, null, "VGTEST000001", "SUCCESS", LocalDateTime.of(2026, 12, 12, 15, 30));
        String path = FileService.writePaymentReceiptCsv(p, null);
        List<String> lines = Files.readAllLines(Paths.get(path));
        T.eq("first line is the header", "Field,Value", lines.get(0));
        T.check("file name uses the receipt number", path.endsWith("payment_VGTEST000001.csv"));
        T.check("receipt shows the amount 500.00", lines.contains("Amount (Rs),500.00"));
        T.check("receipt shows only the masked card", lines.contains("Paid with,Card ****4242"));
        T.check("customer name starting with = is neutralised", lines.stream().anyMatch(l -> l.startsWith("Customer,") && l.contains("'=")));
        T.eq("receipt has 15 lines", 15, lines.size());
        Files.deleteIfExists(Paths.get(path));
    }
}
