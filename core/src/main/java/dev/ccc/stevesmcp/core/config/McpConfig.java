package dev.ccc.stevesmcp.core.config;

import java.time.Duration;
import java.util.List;
import java.util.Objects;

/** Validated configuration (config/stevesmcp/stevesmcp.json). See docs/architecture.md. */
public record McpConfig(
        String bind,
        int port,
        String path,
        List<String> allowedOrigins,
        int callTimeoutMs,
        int maxConcurrentCalls,
        List<String> disabledTools,
        List<String> allowedHosts,
        boolean enableInSingleplayer) {

    public McpConfig(String bind, int port, String path, List<String> allowedOrigins, int callTimeoutMs,
                     int maxConcurrentCalls, List<String> disabledTools) {
        this(bind, port, path, allowedOrigins, callTimeoutMs, maxConcurrentCalls, disabledTools, List.of(), false);
    }

    public boolean shouldStart(boolean dedicatedServer) {
        return dedicatedServer || enableInSingleplayer;
    }

    public static final String DEFAULT_BIND = "127.0.0.1";
    public static final int DEFAULT_PORT = 25599;
    public static final String DEFAULT_PATH = "/mcp";
    public static final int DEFAULT_CALL_TIMEOUT_MS = 2000;
    public static final int DEFAULT_MAX_CONCURRENT_CALLS = 8;

    public static final int MAX_CALL_TIMEOUT_MS = 60_000;
    public static final int MAX_CONCURRENT_CALLS = 64;

    public McpConfig {
        bind = requireText(bind, "bind");
        // 0 is allowed so tests can use an ephemeral port.
        if (port < 0 || port > 65535) {
            throw new ConfigException("port must be between 0 and 65535: " + port);
        }
        path = requireText(path, "path");
        if (!path.startsWith("/") || path.length() < 2 || path.endsWith("/") || path.contains("*")
                || path.chars().anyMatch(c -> c <= ' ' || c == '?' || c == '#')) {
            throw new ConfigException("path must start with / and name a single endpoint, for example /mcp: " + path);
        }
        allowedOrigins = copyStrings(allowedOrigins, "allowedOrigins");
        if (callTimeoutMs < 100 || callTimeoutMs > MAX_CALL_TIMEOUT_MS) {
            throw new ConfigException("callTimeoutMs must be between 100 and " + MAX_CALL_TIMEOUT_MS + ": " + callTimeoutMs);
        }
        if (maxConcurrentCalls < 1 || maxConcurrentCalls > MAX_CONCURRENT_CALLS) {
            throw new ConfigException("maxConcurrentCalls must be between 1 and " + MAX_CONCURRENT_CALLS
                    + ": " + maxConcurrentCalls);
        }
        disabledTools = copyStrings(disabledTools, "disabledTools");
        allowedHosts = copyStrings(allowedHosts, "allowedHosts");
    }

    public static McpConfig defaults() {
        return new McpConfig(DEFAULT_BIND, DEFAULT_PORT, DEFAULT_PATH, List.of(), DEFAULT_CALL_TIMEOUT_MS,
                DEFAULT_MAX_CONCURRENT_CALLS, List.of());
    }

    public Duration callTimeout() {
        return Duration.ofMillis(callTimeoutMs);
    }

    private static String requireText(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new ConfigException(name + " must not be empty");
        }
        return value.strip();
    }

    private static List<String> copyStrings(List<String> values, String name) {
        Objects.requireNonNull(values, name);
        for (String value : values) {
            if (value == null || value.isBlank()) {
                throw new ConfigException(name + " must contain only non-empty strings");
            }
        }
        return values.stream().map(String::strip).toList();
    }
}
