package com.desktopdoctor.app;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

/**
 * The app's own version, read from version.properties (populated at build
 * time from the Maven project version via resource filtering -- see
 * pom.xml). Falls back to "dev" when running from an IDE/unbuilt classpath
 * where filtering hasn't run.
 */
public final class AppVersion {

    public static final String CURRENT = load();

    private AppVersion() {
    }

    private static String load() {
        try (InputStream in = AppVersion.class.getResourceAsStream("/version.properties")) {
            if (in == null) {
                return "dev";
            }
            Properties props = new Properties();
            props.load(in);
            String version = props.getProperty("version", "dev");
            return version.startsWith("${") ? "dev" : version;
        } catch (IOException e) {
            return "dev";
        }
    }

    /**
     * Compares two "vMAJOR.MINOR.PATCH"-ish version strings numerically,
     * component by component (a leading "v" is ignored on either side).
     * Returns true if {@code candidate} is strictly newer than {@code current}.
     * Non-numeric/malformed components compare as 0, so pre-release
     * suffixes like "-SNAPSHOT" or "-rc1" don't break the comparison.
     */
    public static boolean isNewer(String candidate, String current) {
        int[] a = parse(candidate);
        int[] b = parse(current);
        for (int i = 0; i < Math.max(a.length, b.length); i++) {
            int x = i < a.length ? a[i] : 0;
            int y = i < b.length ? b[i] : 0;
            if (x != y) {
                return x > y;
            }
        }
        return false;
    }

    private static int[] parse(String version) {
        String cleaned = version.trim();
        if (cleaned.startsWith("v") || cleaned.startsWith("V")) {
            cleaned = cleaned.substring(1);
        }
        int dashIndex = cleaned.indexOf('-');
        if (dashIndex >= 0) {
            cleaned = cleaned.substring(0, dashIndex);
        }
        String[] parts = cleaned.split("\\.");
        int[] result = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            try {
                result[i] = Integer.parseInt(parts[i].trim());
            } catch (NumberFormatException e) {
                result[i] = 0;
            }
        }
        return result;
    }
}
