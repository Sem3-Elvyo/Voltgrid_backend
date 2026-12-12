package voltgrid.util;

import java.io.FileReader;
import java.io.IOException;
import java.util.Properties;

/**
 * MEMBER 3 - reads settings from config.properties (FILE HANDLING with a character stream: FileReader).
 * A -Dkey=value option given to Java wins over the file (the tests use this to pick a test database).
 * If the file is missing, the default values are used.
 */
public class Config {
    private static final Properties FILE = new Properties();

    static {
        try (FileReader reader = new FileReader("config.properties")) {
            FILE.load(reader);
        } catch (IOException e) {
            // no file: we simply use the defaults given in get(...)
        }
    }

    public static String get(String key, String defaultValue) {
        return System.getProperty(key, FILE.getProperty(key, defaultValue)).trim();
    }

    public static int getInt(String key, int defaultValue) {
        try {
            return Integer.parseInt(get(key, String.valueOf(defaultValue)));
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    public static double getDouble(String key, double defaultValue) {
        try {
            return Double.parseDouble(get(key, String.valueOf(defaultValue)));
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }
}
