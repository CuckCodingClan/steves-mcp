// Adapted from aomarai/minecraft-mcp (MIT), core/.../ConfigLoader.java
package dev.ccc.stevesmcp.core.config;

import io.modelcontextprotocol.json.McpJsonDefaults;
import io.modelcontextprotocol.json.McpJsonMapper;
import io.modelcontextprotocol.json.TypeRef;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Loads {@link McpConfig} from {@code <dir>/stevesmcp.json} and the bearer token from {@code <dir>/token}.
 * A missing config file is created with the defaults; a missing token file is created with a random token,
 * owner-only. Unknown keys, wrong types and out-of-range values are a {@link ConfigException}: the mod then does
 * not start the server rather than guess.
 */
public final class ConfigLoader {

    public static final String CONFIG_FILE = "stevesmcp.json";
    public static final String TOKEN_FILE = "token";
    public static final int MIN_TOKEN_LENGTH = 32;

    private static final int GENERATED_TOKEN_BYTES = 32;
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final TypeRef<Map<String, Object>> OBJECT = new TypeRef<>() {
    };
    private static final Set<String> KEYS = Set.of("bind", "port", "path", "allowedOrigins", "callTimeoutMs",
            "maxConcurrentCalls", "disabledTools", "allowedHosts", "enableInSingleplayer");

    private ConfigLoader() {
    }

    /** The token is a secret: it is left out of {@link #toString()}. */
    public record Loaded(McpConfig config, String token) {
        @Override
        public String toString() {
            return "Loaded[config=" + config + ", token=<redacted>]";
        }
    }

    public static Loaded load(Path configDir) throws IOException {
        return new Loaded(loadConfig(configDir.resolve(CONFIG_FILE)), loadToken(configDir.resolve(TOKEN_FILE)));
    }

    public static McpConfig loadConfig(Path file) throws IOException {
        McpJsonMapper mapper = McpJsonDefaults.getMapper();
        if (!Files.exists(file)) {
            Files.createDirectories(file.toAbsolutePath().getParent());
            Files.writeString(file, render(mapper, McpConfig.defaults()), StandardCharsets.UTF_8);
            return McpConfig.defaults();
        }
        Map<String, Object> parsed;
        try {
            parsed = mapper.readValue(Files.readString(file, StandardCharsets.UTF_8), OBJECT);
        } catch (IOException | RuntimeException e) {
            throw new ConfigException("config file is not a valid JSON object: " + file, e);
        }
        if (parsed == null) {
            throw new ConfigException("config file is not a valid JSON object: " + file);
        }
        for (String key : parsed.keySet()) {
            if (!KEYS.contains(key)) {
                throw new ConfigException("unknown config key: " + key);
            }
        }
        McpConfig d = McpConfig.defaults();
        return new McpConfig(
                string(parsed, "bind", d.bind()),
                integer(parsed, "port", d.port()),
                string(parsed, "path", d.path()),
                strings(parsed, "allowedOrigins", d.allowedOrigins()),
                integer(parsed, "callTimeoutMs", d.callTimeoutMs()),
                integer(parsed, "maxConcurrentCalls", d.maxConcurrentCalls()),
                strings(parsed, "disabledTools", d.disabledTools()),
                strings(parsed, "allowedHosts", d.allowedHosts()),
                bool(parsed, "enableInSingleplayer", d.enableInSingleplayer()));
    }

    /** Reads the token file, or creates it with a fresh random token. The token is never logged. */
    public static String loadToken(Path file) throws IOException {
        if (Files.exists(file)) {
            OwnerOnlyFile.restrict(file);
            String token = Files.readString(file, StandardCharsets.UTF_8).strip();
            if (token.startsWith("\uFEFF")) {
                token = token.substring(1).strip();
            }
            if (token.codePointCount(0, token.length()) < MIN_TOKEN_LENGTH) {
                throw new ConfigException("token in " + file + " is shorter than " + MIN_TOKEN_LENGTH
                        + " characters; delete the file to get a new one");
            }
            return token;
        }
        String token = generateToken();
        // Owner-only before the secret is written.
        OwnerOnlyFile.prepare(file);
        Files.writeString(file, token + "\n", StandardCharsets.UTF_8);
        return token;
    }

    public static String generateToken() {
        byte[] bytes = new byte[GENERATED_TOKEN_BYTES];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String render(McpJsonMapper mapper, McpConfig c) throws IOException {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("bind", c.bind());
        values.put("port", c.port());
        values.put("path", c.path());
        values.put("allowedOrigins", c.allowedOrigins());
        values.put("allowedHosts", c.allowedHosts());
        values.put("enableInSingleplayer", c.enableInSingleplayer());
        values.put("callTimeoutMs", c.callTimeoutMs());
        values.put("maxConcurrentCalls", c.maxConcurrentCalls());
        values.put("disabledTools", c.disabledTools());
        StringBuilder out = new StringBuilder("{\n");
        int i = 0;
        for (Map.Entry<String, Object> entry : values.entrySet()) {
            out.append("  ").append(mapper.writeValueAsString(entry.getKey())).append(": ")
                    .append(mapper.writeValueAsString(entry.getValue()))
                    .append(++i < values.size() ? ",\n" : "\n");
        }
        return out.append("}\n").toString();
    }

    private static boolean bool(Map<String, Object> map, String key, boolean fallback) {
        if (!map.containsKey(key)) {
            return fallback;
        }
        if (!(map.get(key) instanceof Boolean value)) {
            throw new ConfigException(key + " must be a boolean");
        }
        return value;
    }

    private static String string(Map<String, Object> map, String key, String fallback) {
        Object value = map.get(key);
        if (value == null) {
            return fallback;
        }
        if (!(value instanceof String text)) {
            throw new ConfigException(key + " must be a string");
        }
        return text;
    }

    private static int integer(Map<String, Object> map, String key, int fallback) {
        Object value = map.get(key);
        if (value == null) {
            return fallback;
        }
        if (!(value instanceof Number number) || number.doubleValue() != number.longValue()
                || number.longValue() < Integer.MIN_VALUE || number.longValue() > Integer.MAX_VALUE) {
            throw new ConfigException(key + " must be an integer");
        }
        return number.intValue();
    }

    private static List<String> strings(Map<String, Object> map, String key, List<String> fallback) {
        Object value = map.get(key);
        if (value == null) {
            return fallback;
        }
        if (!(value instanceof List<?> list)) {
            throw new ConfigException(key + " must be a list of strings");
        }
        for (Object item : list) {
            if (!(item instanceof String)) {
                throw new ConfigException(key + " must be a list of strings");
            }
        }
        return list.stream().map(String.class::cast).toList();
    }
}
