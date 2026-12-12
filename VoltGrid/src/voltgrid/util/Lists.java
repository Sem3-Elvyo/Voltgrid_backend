package voltgrid.util;

import java.util.List;
import java.util.stream.Collectors;

/**
 * MEMBER 4 - GENERIC METHODS: the <T> before the return type declares a type parameter for ONE method.
 */
public class Lists {

    /** BOUNDED type parameter: T must be Comparable, so we can compare two items with compareTo. */
    public static <T extends Comparable<T>> T maxOf(List<T> list) {
        T best = null;
        for (T item : list) {
            if (best == null || item.compareTo(best) > 0) best = item;
        }
        return best;                                   // null when the list is empty
    }

    /** WILDCARD "? extends Number": accepts List<Integer>, List<Double>, ... and sums them as doubles. */
    public static double sumOf(List<? extends Number> numbers) {
        double total = 0;
        for (Number n : numbers) total += n.doubleValue();
        return total;
    }

    /** Page number starts at 1. Uses skip() and limit() from the Stream API. */
    public static <T> List<T> pageOf(List<T> list, int page, int size) {
        return list.stream()
                .skip((long) Math.max(0, page - 1) * size)
                .limit(size)
                .collect(Collectors.toList());
    }

    /** UNBOUNDED wildcard "?": we only print the items, so we do not care about their type. */
    public static void printAll(String title, List<?> items) {
        System.out.println(title + " (" + items.size() + ")");
        for (int i = 0; i < items.size(); i++) {
            System.out.println("  " + (i + 1) + ". " + items.get(i));
        }
    }
}
