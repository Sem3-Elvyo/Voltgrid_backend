package voltgrid.service;

import voltgrid.model.Station;
import voltgrid.util.TextUtil;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.ListIterator;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Predicate;

/**
 * MEMBER 4 - COLLECTIONS FRAMEWORK. The same stations are stored in different collections,
 * because each collection is good at something different.
 *   ArrayList : ordered list, fast access by position
 *   HashMap   : very fast lookup by key (station id)
 *   TreeMap   : keys always kept SORTED (station name A-Z, city A-Z)
 *   HashSet   : no duplicates, no order      TreeSet : no duplicates, sorted
 *   LinkedHashSet : no duplicates, keeps the order in which items were added
 *   PriorityQueue : always gives the "smallest" item first (here: the cheapest station)
 */
public class StationCatalog {
    // COMPARATORS: ready-made ways to order stations (method references)
    public static final Comparator<Station> BY_PRICE = Comparator.comparingDouble(Station::getPricePerKwh);
    public static final Comparator<Station> BY_POWER = Comparator.comparingDouble(Station::getPowerKw).reversed();
    public static final Comparator<Station> BY_RATING = Comparator.comparingDouble(Station::getAvgRating).reversed();

    private final List<Station> all = new ArrayList<>();
    private final Map<Integer, Station> byId = new HashMap<>();          // int id is auto-boxed to Integer
    private final TreeMap<String, Station> byName = new TreeMap<>();
    private final TreeMap<String, List<Station>> byCity = new TreeMap<>();
    private final Set<String> typesHash = new HashSet<>();
    private final Set<String> typesSorted = new TreeSet<>();
    private final Set<String> citiesInOrder = new LinkedHashSet<>();

    public StationCatalog(List<Station> stations) {
        for (Station s : stations) {
            all.add(s);
            byId.put(s.getId(), s);
            byName.put(s.getName().toLowerCase(), s);
            byCity.computeIfAbsent(s.getCity(), k -> new ArrayList<>()).add(s);
            typesHash.add(s.getType());                                  // a Set ignores duplicates
            typesSorted.add(s.getType());
            citiesInOrder.add(s.getCity());
        }
    }

    public Station getById(int id) {
        return byId.get(id);
    }

    public List<Station> all() {
        return new ArrayList<>(all);
    }

    /** Nearest first. Station implements Comparable, so Collections.sort knows how to order it. */
    public List<Station> sortedByDistance() {
        List<Station> copy = new ArrayList<>(all);
        Collections.sort(copy);
        return copy;
    }

    /** Furthest first: walk the sorted list BACKWARDS with a ListIterator. */
    public List<Station> furthestFirst() {
        List<Station> sorted = sortedByDistance();
        List<Station> result = new ArrayList<>();
        ListIterator<Station> it = sorted.listIterator(sorted.size());   // start at the end
        while (it.hasPrevious()) {
            result.add(it.previous());
        }
        return result;
    }

    /** A-Z: a TreeMap keeps its keys sorted, so we only read the values. */
    public List<Station> sortedByName() {
        return new ArrayList<>(byName.values());
    }

    /** Any order you like: pass a Comparator (for example BY_PRICE). */
    public List<Station> sortedBy(Comparator<Station> order) {
        List<Station> copy = new ArrayList<>(all);
        copy.sort(order);
        return copy;
    }

    /** Case-insensitive search by name, city or type, using an ITERATOR. */
    public List<Station> search(String text) {
        List<Station> found = new ArrayList<>();
        Iterator<Station> it = all.iterator();
        while (it.hasNext()) {
            Station s = it.next();
            if (TextUtil.containsIgnoreCase(s.getName(), text) || TextUtil.containsIgnoreCase(s.getType(), text)
                    || TextUtil.containsIgnoreCase(s.getCity(), text)) {
                found.add(s);
            }
        }
        return found;
    }

    /** Keeps only the stations that pass the test. The test is a lambda: filter(s -> s.getPowerKw() >= 50). */
    public List<Station> filter(Predicate<Station> test) {
        List<Station> copy = new ArrayList<>(all);
        copy.removeIf(test.negate());
        return copy;
    }

    /** Removes unavailable stations from a copy with Iterator.remove() (the safe way to delete while looping). */
    public List<Station> availableOnly() {
        List<Station> copy = new ArrayList<>(all);
        Iterator<Station> it = copy.iterator();
        while (it.hasNext()) {
            if (!it.next().isAvailable()) it.remove();
        }
        return copy;
    }

    /** The 'n' cheapest stations. A PriorityQueue always hands out the cheapest one first with poll(). */
    public List<Station> cheapest(int n) {
        PriorityQueue<Station> queue = new PriorityQueue<>(BY_PRICE);
        queue.addAll(availableOnly());
        List<Station> result = new ArrayList<>();
        while (result.size() < n && !queue.isEmpty()) {
            result.add(queue.poll());
        }
        return result;
    }

    public Station nearest() {
        return Collections.min(all);                                     // smallest by compareTo = nearest
    }

    public Station farthest() {
        return Collections.max(all);
    }

    public Set<String> typesHash() { return typesHash; }
    public Set<String> typesSorted() { return typesSorted; }
    public Set<String> citiesInOrder() { return citiesInOrder; }
    public Map<String, List<Station>> byCity() { return byCity; }
}
