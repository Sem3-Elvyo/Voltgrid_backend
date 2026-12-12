package voltgrid.demo;

import voltgrid.util.Lists;
import voltgrid.util.Pair;

import java.util.ArrayList;
import java.util.List;

/** MEMBER 4 - generic classes, generic methods, bounded types and wildcards in a few lines. */
public class GenericsDemo {

    public static void run() {
        System.out.println("A) Generic class Pair<A,B> with the DIAMOND operator <>");
        Pair<String, Integer> p = new Pair<>("Ports", 4);              // the compiler infers <String, Integer>
        Pair<String, Double> q = new Pair<>("Price per kWh", 18.5);
        System.out.println("   " + p + "   " + q);
        // p.getSecond() is an Integer, so no cast is needed: that is TYPE SAFETY
        int doubled = p.getSecond() * 2;
        System.out.println("   p.getSecond() * 2 = " + doubled);

        System.out.println("B) Generic method with a BOUNDED type: <T extends Comparable<T>> T maxOf(List<T>)");
        List<Integer> kw = new ArrayList<>(List.of(7, 22, 50, 150, 60));
        List<String> names = new ArrayList<>(List.of("Mall", "Airport", "Campus"));
        System.out.println("   maxOf(kW list)   = " + Lists.maxOf(kw));
        System.out.println("   maxOf(name list) = " + Lists.maxOf(names) + "  (alphabetical order)");

        System.out.println("C) WILDCARD: sumOf(List<? extends Number>) accepts Integer lists AND Double lists");
        List<Double> prices = List.of(18.0, 24.0, 12.0);
        System.out.println("   sumOf(kW list)    = " + Lists.sumOf(kw));
        System.out.println("   sumOf(price list) = " + Lists.sumOf(prices));

        System.out.println("D) Unbounded wildcard: printAll(String, List<?>) prints a list of anything");
        Lists.printAll("   names", names);
    }
}
