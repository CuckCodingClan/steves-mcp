package dev.ccc.stevesmcp.core.tool;

import dev.ccc.stevesmcp.core.text.UntrustedText;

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
                throw new ToolArgException("unknown argument: " + UntrustedText.clean(name, 40));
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

    /**
     * The standard position arguments (see {@link Schemas#position()}): required {@code x}, {@code y}, {@code z}
     * (x and z within +-30,000,000, y within -2048..2048) and an optional {@code dimension} resource id, default
     * {@code minecraft:overworld}.
     */
    public BlockPosition position() {
        int x = requiredInt("x", -Schemas.COORDINATE_LIMIT, Schemas.COORDINATE_LIMIT);
        int y = requiredInt("y", Schemas.MIN_Y, Schemas.MAX_Y);
        int z = requiredInt("z", -Schemas.COORDINATE_LIMIT, Schemas.COORDINATE_LIMIT);
        String dimension = optionalResourceId("dimension", Schemas.DEFAULT_DIMENSION);
        return new BlockPosition(dimension, x, y, z);
    }

    /** The standard paging arguments (see {@link Schemas#paging()}): {@code offset} default 0, {@code limit} default 50, max 200. */
    public Paging paging() {
        int offset = optionalInt("offset", 0, 0, Integer.MAX_VALUE);
        int limit = optionalInt("limit", Paging.DEFAULT_LIMIT, 1, Paging.MAX_LIMIT);
        return new Paging(offset, limit);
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
                    + UntrustedText.clean(raw, 40));
        }
        return full;
    }
}
