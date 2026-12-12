package voltgrid.demo;

/** MEMBER 4 - String immutability, the string pool, StringBuilder and StringBuffer. */
public class StringLab {

    public static void run() {
        System.out.println("A) Strings are IMMUTABLE: toUpperCase() gives a NEW string, the old one is unchanged");
        String station = "volt grid";
        String upper = station.toUpperCase();
        System.out.println("   station = \"" + station + "\"   upper = \"" + upper + "\"");

        System.out.println("B) The STRING POOL: equal literals share one object");
        String a = "charger";
        String b = "charger";                              // same literal -> same pooled object
        String c = new String("charger");                  // new String(...) always makes a NEW object on the heap
        System.out.println("   a == b          : " + (a == b) + "   (same object in the pool)");
        System.out.println("   a == c          : " + (a == c) + "  (c is a separate object)");
        System.out.println("   a.equals(c)     : " + a.equals(c) + "   (equals compares the TEXT: always use this)");
        System.out.println("   c.intern() == a : " + (c.intern() == a) + "   (intern() returns the pooled copy)");

        System.out.println("C) Building text in a loop: String + is slow, StringBuilder is fast");
        int rounds = 20000;
        long t1 = System.nanoTime();
        String slow = "";
        for (int i = 0; i < rounds; i++) slow += "x";      // creates a new String every time
        long t2 = System.nanoTime();
        StringBuilder fast = new StringBuilder();
        for (int i = 0; i < rounds; i++) fast.append("x"); // changes the same object
        long t3 = System.nanoTime();
        System.out.println("   String +=      : " + (t2 - t1) / 1_000_000 + " ms  (length " + slow.length() + ")");
        System.out.println("   StringBuilder  : " + (t3 - t2) / 1_000_000 + " ms  (length " + fast.length() + ")");

        System.out.println("D) StringBuilder methods (it CHANGES itself)");
        StringBuilder sb = new StringBuilder("VoltGrid");
        sb.insert(0, "[").append("]");
        System.out.println("   insert + append : " + sb);
        sb.reverse();
        System.out.println("   reverse         : " + sb);
        sb.reverse().deleteCharAt(0).deleteCharAt(sb.length() - 1).replace(0, 4, "Amp");
        System.out.println("   delete + replace: " + sb);

        System.out.println("E) StringBuffer = StringBuilder + synchronized methods (safe when many threads share it)");
        StringBuffer buffer = new StringBuffer("log:");
        buffer.append(" charging started");
        System.out.println("   " + buffer + "   (use StringBuilder when only one thread uses it)");
    }
}
