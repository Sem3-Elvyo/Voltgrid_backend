package voltgrid.service;

import voltgrid.model.Station;
import voltgrid.model.Vehicle;
import voltgrid.util.Pair;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * MEMBER 4 - "Best charger for my car". Every rule is a LAMBDA (a Scorer) with a weight.
 * The final score = sum of (weight x score) and the stations are ranked with the STREAM API.
 * Weights: speed 30%, distance 20%, availability 20%, price 15%, rating 10%, queue 5%.
 */
public class Recommender {

    /** One rule: a name, how important it is, and the lambda that scores a station. */
    public static class Criterion {
        public final String name;
        public final double weight;
        public final Scorer scorer;

        public Criterion(String name, double weight, Scorer scorer) {
            this.name = name;
            this.weight = weight;
            this.scorer = scorer;
        }
    }

    /** The six rules. maxDistance and maxPrice come from the list, so every score stays between 0 and 1. */
    private static List<Criterion> rules(List<Station> stations) {
        double maxDistance = stations.stream().mapToDouble(Station::getDistanceKm).max().orElse(1);
        double maxPrice = stations.stream().mapToDouble(Station::getPricePerKwh).max().orElse(1);
        List<Criterion> rules = new ArrayList<>();
        // the car can only use as much power as its own limit, so a 150 kW charger is not better than 50 kW for a 50 kW car
        rules.add(new Criterion("Speed", 0.30, (s, car) -> Math.min(s.getPowerKw(), car.getMaxKw()) / car.getMaxKw()));
        rules.add(new Criterion("Distance", 0.20, (s, car) -> 1 - s.getDistanceKm() / Math.max(1, maxDistance)));
        rules.add(new Criterion("Availability", 0.20, (s, car) -> s.getFreePorts() / (double) s.getPorts()));
        rules.add(new Criterion("Price", 0.15, (s, car) -> 1 - s.getPricePerKwh() / Math.max(1, maxPrice)));
        rules.add(new Criterion("Rating", 0.10, (s, car) -> s.getAvgRating() / 5.0));
        rules.add(new Criterion("Queue", 0.05, (s, car) -> 1.0 / (1 + s.getComingSoon())));   // fewer bookings soon = better
        return rules;
    }

    /** Score from 0 to 100 for one station. */
    public static double score(Station station, Vehicle car, List<Station> all) {
        return rules(all).stream()
                .mapToDouble(r -> r.weight * r.scorer.score(station, car))
                .sum() * 100.0;
    }

    /** How many points each rule gave (for "why this station?"). Keeps the rule order. */
    public static Map<String, Double> breakdown(Station station, Vehicle car, List<Station> all) {
        Map<String, Double> points = new LinkedHashMap<>();
        for (Criterion r : rules(all)) {
            points.put(r.name, r.weight * r.scorer.score(station, car) * 100.0);
        }
        return points;
    }

    /** The best 'top' stations: filter -> map -> sorted -> limit -> collect. Unavailable stations are skipped. */
    public static List<Pair<Station, Double>> best(List<Station> stations, Vehicle car, int top) {
        return stations.stream()
                .filter(Station::isAvailable)
                .map(s -> new Pair<>(s, score(s, car, stations)))                       // diamond operator <>
                .sorted(Comparator.comparing((Pair<Station, Double> p) -> p.getSecond()).reversed())
                .limit(top)
                .collect(Collectors.toList());
    }
}
