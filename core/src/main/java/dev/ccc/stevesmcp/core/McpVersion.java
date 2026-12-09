package dev.ccc.stevesmcp.core;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

/** The version of this build, written to {@code version.properties} next to this class by the Gradle build. */
public final class McpVersion {

    public static final String UNKNOWN = "dev";

    private McpVersion() {
    }

    public static String current() {
        return read(McpVersion.class.getResourceAsStream("version.properties"));
    }

    static String read(InputStream in) {
        if (in == null) {
            return UNKNOWN;
        }
        try (in) {
            Properties properties = new Properties();
            properties.load(in);
            String version = properties.getProperty("version", "").trim();
            return version.isEmpty() ? UNKNOWN : version;
        } catch (IOException e) {
            return UNKNOWN;
        }
    }
}
