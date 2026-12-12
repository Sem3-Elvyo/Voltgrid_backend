package voltgrid.util;

import java.util.ArrayList;
import java.util.List;

/**
 * MEMBER 3 - helpers for CSV text (comma separated values). A value that contains a comma or a quote is wrapped
 * in double quotes, and a quote inside it is written twice:   Mall, Mohali   ->   "Mall, Mohali"
 */
public class CsvUtil {

    public static String escape(String value) {
        if (value == null) return "";
        if (value.contains(",") || value.contains("\"") || value.contains("\n")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }

    /**
     * CSV INJECTION guard: Excel runs a cell that starts with = + - or @ as a formula. Text typed by users
     * (names, comments, station names) gets a ' in front, so it is shown as plain text.
     */
    public static String text(String value) {
        if (value == null) return "";
        if (!value.isEmpty() && "=+-@".indexOf(value.charAt(0)) >= 0) return "'" + value;
        return value;
    }

    /** Joins values into one CSV line. */
    public static String line(Object... values) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < values.length; i++) {
            if (i > 0) sb.append(',');
            sb.append(escape(String.valueOf(values[i])));
        }
        return sb.toString();
    }

    /** Splits one CSV line into values, understanding quotes. */
    public static List<String> split(String line) {
        List<String> parts = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (inQuotes) {
                if (ch == '"' && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    current.append('"');                // two quotes = one quote character
                    i++;
                } else if (ch == '"') {
                    inQuotes = false;
                } else {
                    current.append(ch);
                }
            } else if (ch == '"') {
                inQuotes = true;
            } else if (ch == ',') {
                parts.add(current.toString().trim());
                current.setLength(0);                   // empty the StringBuilder
            } else {
                current.append(ch);
            }
        }
        parts.add(current.toString().trim());
        return parts;
    }
}
