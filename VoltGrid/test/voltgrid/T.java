package voltgrid;

/** A very small test helper (no JUnit jar needed). Every check prints PASS or FAIL; the runner exits 1 if any failed. */
public class T {
    public static int passed = 0, failed = 0;

    public static void check(String name, boolean condition) {
        if (condition) passed++;
        else failed++;
        System.out.println((condition ? "PASS  " : "FAIL  ") + name);
    }

    public static void eq(String name, Object expected, Object actual) {
        boolean same = expected == null ? actual == null : expected.equals(actual);
        check(name + (same ? "" : "   (expected " + expected + " but got " + actual + ")"), same);
    }

    public static void near(String name, double expected, double actual) {
        check(name + (Math.abs(expected - actual) < 0.005 ? "" : "   (expected " + expected + " but got " + actual + ")"), Math.abs(expected - actual) < 0.005);
    }

    /** Code that must throw an exception whose message contains 'part'. */
    public static void throwsMsg(String name, String part, ThrowingRunnable code) {
        try {
            code.run();
            check(name + "   (no exception was thrown)", false);
        } catch (Exception e) {
            String m = String.valueOf(e.getMessage());
            check(name + (m.contains(part) ? "" : "   (message was: " + m + ")"), m.contains(part));
        }
    }

    public interface ThrowingRunnable {
        void run() throws Exception;
    }

    public static int finish() {
        System.out.println("\n" + passed + " passed, " + failed + " failed");
        return failed == 0 ? 0 : 1;
    }
}
