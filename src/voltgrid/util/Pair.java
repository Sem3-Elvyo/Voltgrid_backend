package voltgrid.util;

/**
 * MEMBER 4 - GENERIC CLASS. "A" and "B" are type parameters: a Pair can hold any two things,
 * and the compiler checks the types (TYPE SAFETY). Examples: Pair<Station, Double>, Pair<String, Integer>.
 * Written once, used for results like (station, score) or (name, total).
 */
public class Pair<A, B> {
    private final A first;
    private final B second;

    public Pair(A first, B second) {
        this.first = first;
        this.second = second;
    }

    public A getFirst() { return first; }
    public B getSecond() { return second; }

    @Override
    public String toString() {
        return "(" + first + ", " + second + ")";
    }
}
