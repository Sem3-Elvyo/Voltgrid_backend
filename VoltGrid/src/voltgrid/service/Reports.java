package voltgrid.service;

import voltgrid.model.Payment;
import voltgrid.model.SessionRecord;
import voltgrid.model.Station;
import voltgrid.util.Lists;
import voltgrid.util.Pair;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * MEMBER 4 - STREAM-BASED REPORTING. Every method takes a plain List and returns a result,
 * so the same code works for the menu, the web page and the tests.
 *   source -> intermediate operations (filter, map, sorted, distinct, limit, skip) -> terminal operation (sum, collect...)
 * Streams are LAZY: nothing runs until the terminal operation is called.
 */
public class Reports {

    /** Sessions that were really paid (UNPAID and REFUNDED ones are not revenue). */
    private static List<SessionRecord> paid(List<SessionRecord> list) {
        return list.stream().filter(r -> !r.getStatus().equals("UNPAID") && !r.getStatus().equals("REFUNDED")).collect(Collectors.toList());
    }

    public static double totalRevenue(List<SessionRecord> list) {
        return paid(list).stream().mapToDouble(SessionRecord::getCost).sum();       // method reference
    }

    public static double totalEnergy(List<SessionRecord> list) {
        return Lists.sumOf(list.stream().map(SessionRecord::getEnergyKwh).collect(Collectors.toList()));
    }

    /** Money per station, biggest first. groupingBy collects the sessions into groups, summingDouble adds each group. */
    public static List<Pair<String, Double>> revenueByStation(List<SessionRecord> list) {
        return toSortedPairs(paid(list).stream()
                .collect(Collectors.groupingBy(SessionRecord::getStationName, Collectors.summingDouble(SessionRecord::getCost))));
    }

    public static List<Pair<String, Double>> energyByStation(List<SessionRecord> list) {
        return toSortedPairs(list.stream()
                .collect(Collectors.groupingBy(SessionRecord::getStationName, Collectors.summingDouble(SessionRecord::getEnergyKwh))));
    }

    /** Successful payments grouped by method (UPI / CARD / WALLET), biggest first. Refunds are not counted. */
    public static List<Pair<String, Double>> amountByMethod(List<Payment> payments) {
        return toSortedPairs(payments.stream()
                .filter(p -> p.getStatus().equals("SUCCESS") && !p.getKind().equals("REFUND"))
                .collect(Collectors.groupingBy(Payment::getMethod, Collectors.summingDouble(Payment::getAmount))));
    }

    public static long failedPayments(List<Payment> payments) {
        return payments.stream().filter(p -> p.getStatus().equals("FAILED")).count();
    }

    public static double refundTotal(List<Payment> payments) {
        return payments.stream().filter(p -> p.getKind().equals("REFUND")).mapToDouble(Payment::getAmount).sum();
    }

    /** Rupees given as discounts (promo codes and tiers). */
    public static double discountTotal(List<Payment> payments) {
        return payments.stream().filter(p -> p.getStatus().equals("SUCCESS")).mapToDouble(Payment::getDiscount).sum();
    }

    /** The 'n' drivers who spent the most. */
    public static List<Pair<String, Double>> topSpenders(List<SessionRecord> list, int n) {
        return toSortedPairs(paid(list).stream()
                .collect(Collectors.groupingBy(SessionRecord::getUserName, Collectors.summingDouble(SessionRecord::getCost))))
                .stream().limit(n).collect(Collectors.toList());
    }

    private static List<Pair<String, Double>> toSortedPairs(Map<String, Double> map) {
        return map.entrySet().stream()
                .map(e -> new Pair<>(e.getKey(), e.getValue()))
                .sorted((a, b) -> Double.compare(b.getSecond(), a.getSecond()))      // lambda comparator: biggest first
                .collect(Collectors.toList());
    }

    /** Number of sessions that started in each hour of the day: a 24-slot array. */
    public static int[] sessionsByHour(List<SessionRecord> list) {
        int[] hours = new int[24];
        list.stream().forEach(r -> hours[r.getDate().getHour()]++);
        return hours;
    }

    /** Status -> how many sessions (TreeMap keeps the keys sorted). */
    public static Map<String, Long> statusCounts(List<SessionRecord> list) {
        return list.stream().collect(Collectors.groupingBy(SessionRecord::getStatus, TreeMap::new, Collectors.counting()));
    }

    /** The newest 'n' sessions first. */
    public static List<SessionRecord> latest(List<SessionRecord> list, int n) {
        return list.stream()
                .sorted(Comparator.comparing(SessionRecord::getDate).reversed())
                .limit(n)
                .collect(Collectors.toList());
    }

    /** Page of the history, newest first (page 1 = newest). Uses skip() and limit() through Lists.pageOf. */
    public static List<SessionRecord> historyPage(List<SessionRecord> list, int page, int size) {
        List<SessionRecord> newestFirst = list.stream()
                .sorted(Comparator.comparing(SessionRecord::getDate).reversed())
                .collect(Collectors.toList());
        return Lists.pageOf(newestFirst, page, size);
    }

    /** Cities that have stations: map -> distinct -> sorted. */
    public static List<String> cities(List<Station> stations) {
        return stations.stream().map(Station::getCity).distinct().sorted().collect(Collectors.toList());
    }

    /** Best rated stations that have at least 'minReviews' reviews. */
    public static List<Station> topRated(List<Station> stations, int minReviews, int n) {
        return stations.stream()
                .filter(s -> s.getReviewCount() >= minReviews)
                .sorted(Comparator.comparingDouble(Station::getAvgRating).reversed().thenComparing(Comparator.comparingInt(Station::getReviewCount).reversed()))
                .limit(n)
                .collect(Collectors.toList());
    }

    /** Highest single average rating (uses our generic method with a bounded type). */
    public static Double bestAverageRating(List<Station> stations) {
        List<Double> ratings = stations.stream().filter(s -> s.getReviewCount() > 0).map(Station::getAvgRating).collect(Collectors.toList());
        return Lists.maxOf(ratings);
    }

    // ---------------------------------------------------------------- one driver's numbers

    /** Small result object with the numbers of one driver. */
    public static class UserStats {
        public int sessions;
        public double totalKwh, totalCost, costPerKwh;
        public String favouriteStation = "-";
    }

    public static UserStats statsOf(List<SessionRecord> mine) {
        UserStats st = new UserStats();
        st.sessions = mine.size();
        st.totalKwh = Lists.sumOf(mine.stream().map(SessionRecord::getEnergyKwh).collect(Collectors.toList()));    // generic wildcard method
        st.totalCost = mine.stream().mapToDouble(SessionRecord::getCost).sum();
        st.costPerKwh = st.totalKwh > 0 ? st.totalCost / st.totalKwh : 0;
        Map<String, Long> visits = mine.stream().collect(Collectors.groupingBy(SessionRecord::getStationName, Collectors.counting()));
        st.favouriteStation = visits.entrySet().stream()
                .max(Map.Entry.comparingByValue())                                 // the station with the most visits
                .map(Map.Entry::getKey).orElse("-");
        return st;
    }
}
