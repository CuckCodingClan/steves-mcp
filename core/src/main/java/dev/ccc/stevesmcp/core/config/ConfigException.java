package dev.ccc.stevesmcp.core.config;

/** The configuration file is unreadable or has an invalid value. */
public final class ConfigException extends RuntimeException {

    public ConfigException(String message) {
        super(message);
    }

    public ConfigException(String message, Throwable cause) {
        super(message, cause);
    }
}
