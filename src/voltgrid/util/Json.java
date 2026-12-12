package voltgrid.util;

import java.util.List;
import java.util.function.Function;

/**
 * MEMBER 4 - a tiny JSON writer for the web layer, built with StringBuilder (no library needed).
 * Json.obj().put("name", "Demo").put("age", 20).toString()   ->   {"name":"Demo","age":20}
 */
public class Json {

    /** Builds one JSON object: {"key":value,...} */
    public static class Obj {
        private final StringBuilder sb = new StringBuilder("{");
        private boolean first = true;

        private Obj key(String key) {
            if (!first) sb.append(',');
            first = false;
            sb.append(quote(key)).append(':');
            return this;
        }

        public Obj put(String key, String value) {
            key(key);
            sb.append(value == null ? "null" : quote(value));
            return this;
        }

        public Obj put(String key, double value) {
            key(key);
            sb.append(Math.round(value * 1000.0) / 1000.0);       // 3 decimals is enough
            return this;
        }

        public Obj put(String key, int value) {
            key(key);
            sb.append(value);
            return this;
        }

        public Obj put(String key, boolean value) {
            key(key);
            sb.append(value);
            return this;
        }

        /** Adds something that is already JSON (an object or an array). */
        public Obj raw(String key, String json) {
            key(key);
            sb.append(json);
            return this;
        }

        @Override
        public String toString() {
            return sb + "}";
        }
    }

    public static Obj obj() {
        return new Obj();
    }

    /** Turns a list into a JSON array. The Function (a lambda) says how to turn one item into JSON. */
    public static <T> String list(List<T> items, Function<T, String> toJson) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(toJson.apply(items.get(i)));
        }
        return sb.append(']').toString();
    }

    /** Puts quotes around text and escapes the characters JSON does not allow inside a string. */
    public static String quote(String text) {
        StringBuilder sb = new StringBuilder("\"");
        for (char ch : text.toCharArray()) {
            switch (ch) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': break;
                case '\t': sb.append("\\t"); break;
                default: sb.append(ch);
            }
        }
        return sb.append('"').toString();
    }
}
