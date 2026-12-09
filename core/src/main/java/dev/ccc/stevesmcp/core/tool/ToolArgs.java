package dev.ccc.stevesmcp.core.tool;

import java.util.Map;
import java.util.regex.Pattern;

/**
 * The arguments of one tool call, checked against the tool's schema: unknown arguments and missing required ones
 * are rejected when the object is made, and every accessor checks the type and the bounds. Numbers must be exact
 * integers ({@code 1.5} is not one). Anything wrong is a {@link ToolArgException} naming the argument.
 */
public final class ToolArgs {

    private static final Pattern RESOURCE_ID = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");
    private static final int MAX_ID_LENGTH = 128;

    private final Map<String, Object> values;

    private ToolArgs(Map<String, Object> values) {
        this.values = values;
    }

    /** @param raw the arguments as sent (null means none) */
    public static ToolArgs of(Map<String, Object> raw, ToolDescriptor tool) {
        Map<String, Object> values = raw == null ? Map.of() : raw;
        Map<String, Object> allowed = tool.inputSchema().properties() == null ? Map.of() : tool.inputSchema().properties();
        for (String name : values.keySet()) {
            if (!allowed.containsKey(name)) {
                throw new ToolArgException("unknown argument: " + name);
            }
        }
        if (tool.inputSchema().required() != null) {
            for (String name : tool.inputSchema().required()) {
                if (values.get(name) == null) {
                    throw new ToolArgException("missing required argument: " + name);
                }
            }
        }
        return new ToolArgs(values);
    }

    public int requiredInt(String name, int min, int max) {
        if (values.get(name) == null) {
            throw new ToolArgException("missing required argument: " + name);
        }
        return optionalInt(name, min, min, max);
    }

    public int optionalInt(String name, int fallback, int min, int max) {
        Object value = values.get(name);
        if (value == null) {
            return fallback;
        }
        if (!(value instanceof Number number)) {
            throw new ToolArgException(name + " must be an integer");
        }
        double d = number.doubleValue();
        if (d != Math.rint(d)) {
            throw new ToolArgException(name + " must be an integer");
        }
        if (d < min || d > max) {
            throw new ToolArgException(name + " must be between " + min + " and " + max);
        }
        return number.intValue();
    }

    public String requiredString(String name, int maxLength) {
        if (values.get(name) == null) {
            throw new ToolArgException("missing required argument: " + name);
        }
        return optionalString(name, null, maxLength);
    }

    public String optionalString(String name, String fallback, int maxLength) {
        Object value = values.get(name);
        if (value == null) {
            return fallback;
        }
        if (!(value instanceof String text)) {
            throw new ToolArgException(name + " must be a string");
        }
        if (text.length() > maxLength) {
            throw new ToolArgException(name + " must be at most " + maxLength + " characters");
        }
        return text;
    }

    public boolean optionalBoolean(String name, boolean fallback) {
        Object value = values.get(name);
        if (value == null) {
            return fallback;
        }
        if (!(value instanceof Boolean flag)) {
            throw new ToolArgException(name + " must be true or false");
        }
        return flag;
    }

    /** A registry id such as {@code minecraft:stone}; a bare name means the {@code minecraft} namespace. */
    public String requiredResourceId(String name) {
        if (values.get(name) == null) {
            throw new ToolArgException("missing required argument: " + name);
        }
        return optionalResourceId(name, null);
    }

    public String optionalResourceId(String name, String fallback) {
        String raw = optionalString(name, null, MAX_ID_LENGTH);
        if (raw == null) {
            return fallback;
        }
        String id = raw.strip();
        String full = id.contains(":") ? id : "minecraft:" + id;
        if (!RESOURCE_ID.matcher(full).matches()) {
            throw new ToolArgException(name + " must be a resource id like minecraft:stone, got: "
                    + (raw.length() > 40 ? raw.substring(0, 40) + "..." : raw));
        }
        return full;
    }
}
