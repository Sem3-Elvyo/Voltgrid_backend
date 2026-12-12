package voltgrid.model;

/**
 * MEMBER 1 - one row of the stations table. Comparable: natural order = nearest first.
 * A station has several PORTS (cars that can charge at the same time).
 * The last four numbers are "live" values that the database query fills in (rating, bookings).
 */
public class Station implements Comparable<Station> {
    private final int id, ports;
    private final String name, city, type;                       // type is "AC" or "DC"
    private final double powerKw, pricePerKwh, distanceKm;
    private final boolean available;
    // live values
    private final double avgRating;
    private final int reviewCount, bookedNow, comingSoon;
    private int chargingNow;                                     // set by StationService (cars charging right now)

    // Constructor 1: full row with live values
    public Station(int id, String name, String city, String type, int ports, double powerKw, double pricePerKwh,
                   double distanceKm, boolean available, double avgRating, int reviewCount, int bookedNow, int comingSoon) {
        this.id = id;
        this.name = name;
        this.city = city;
        this.type = type;
        this.ports = ports;
        this.powerKw = powerKw;
        this.pricePerKwh = pricePerKwh;
        this.distanceKm = distanceKm;
        this.available = available;
        this.avgRating = avgRating;
        this.reviewCount = reviewCount;
        this.bookedNow = bookedNow;
        this.comingSoon = comingSoon;
    }

    // Constructor 2 (CONSTRUCTOR OVERLOADING): a plain station without live values
    public Station(int id, String name, String city, String type, int ports, double powerKw, double pricePerKwh,
                   double distanceKm, boolean available) {
        this(id, name, city, type, ports, powerKw, pricePerKwh, distanceKm, available, 0, 0, 0, 0);
    }

    public int getId() { return id; }
    public String getName() { return name; }
    public String getCity() { return city; }
    public String getType() { return type; }
    public int getPorts() { return ports; }
    public double getPowerKw() { return powerKw; }
    public double getPricePerKwh() { return pricePerKwh; }
    public double getDistanceKm() { return distanceKm; }
    public boolean isAvailable() { return available; }
    public double getAvgRating() { return avgRating; }
    public int getReviewCount() { return reviewCount; }
    public int getBookedNow() { return bookedNow; }
    public int getComingSoon() { return comingSoon; }
    public int getChargingNow() { return chargingNow; }
    public void setChargingNow(int chargingNow) { this.chargingNow = chargingNow; }

    /** Ports that are not reserved right now and not charging right now. */
    public int getFreePorts() {
        if (!available) return 0;
        return Math.max(0, ports - bookedNow - chargingNow);
    }

    /** Used by Collections.sort(), Collections.min() and TreeSet. */
    @Override
    public int compareTo(Station other) {
        return Double.compare(this.distanceKm, other.distanceKm);
    }

    @Override
    public String toString() {
        return "#" + id + " " + name;
    }
}
