package dev.ccc.stevesmcp.core.tool;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Builders for the JSON-schema property maps of tool inputs. Combine them with {@link #props} and
 * {@link #merge}, then pass the result to {@link ToolDescriptor#schema}. The checks in {@link ToolArgs} use the
 * same bounds, so what the schema promises is what the dispatcher enforces.
 */
public final class Schemas {

    public static final int COORDINATE_LIMIT = 30_000_000;
    public static final int MIN_Y = -2048;
    public static final int MAX_Y = 2048;
    public static final String DEFAULT_DIMENSION = "minecraft:overworld";
    /** Pattern for {@code namespace:path}; a bare name means the {@code minecraft} namespace, so it is optional. */
    public static final String RESOURCE_ID_PATTERN = "^([a-z0-9_.-]+:)?[a-z0-9_./-]+$";
    public static final int MAX_ID_LENGTH = 128;

    /** The {@code required} list of a tool that takes a {@link #position()}. */
    public static final List<String> POSITION_REQUIRED = List.of("x", "y", "z");

    private Schemas() {
    }

    public static Map<String, Object> string(int maxLength, String description) {
        return props("type", "string", "maxLength", maxLength, "description", description);
    }

    public static Map<String, Object> integer(long min, long max, String description) {
        return props("type", "integer", "minimum", min, "maximum", max, "description", description);
    }

    public static Map<String, Object> bool(String description) {
        return props("type", "boolean", "description", description);
    }

    /** A registry id such as {@code minecraft:stone}. */
    public static Map<String, Object> resourceId(String description) {
        return props("type", "string", "maxLength", MAX_ID_LENGTH, "pattern", RESOURCE_ID_PATTERN,
                "description", description);
    }

    public static Map<String, Object> enumOf(List<String> values, String description) {
        return props("type", "string", "enum", List.copyOf(values), "description", description);
    }

    /** {@code x, y, z} and an optional {@code dimension}. Read with {@link ToolArgs#position()}; x, y, z are required. */
    public static Map<String, Object> position() {
        return props(
                "x", integer(-COORDINATE_LIMIT, COORDINATE_LIMIT, "Block X."),
                "y", integer(MIN_Y, MAX_Y, "Block Y."),
                "z", integer(-COORDINATE_LIMIT, COORDINATE_LIMIT, "Block Z."),
                "dimension", resourceId("Dimension id. Default " + DEFAULT_DIMENSION + "."));
    }

    /** {@code offset} and {@code limit}. Read with {@link ToolArgs#paging()}. */
    public static Map<String, Object> paging() {
        return props(
                "offset", integer(0, Integer.MAX_VALUE, "Items to skip. Default 0."),
                "limit", integer(1, Paging.MAX_LIMIT,
                        "Maximum rows. Default " + Paging.DEFAULT_LIMIT + ", max " + Paging.MAX_LIMIT
                                + ". Use offset to page when has_more is true."));
    }

    /** Builds an insertion-ordered map from alternating keys and values. */
    public static Map<String, Object> props(Object... keyValues) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            map.put((String) keyValues[i], keyValues[i + 1]);
        }
        return map;
    }

    /** Joins property maps in order, e.g. {@code merge(position(), props("radius", ...), paging())}. */
    @SafeVarargs
    public static Map<String, Object> merge(Map<String, Object>... parts) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (Map<String, Object> part : parts) {
            map.putAll(part);
        }
        return map;
    }
}
