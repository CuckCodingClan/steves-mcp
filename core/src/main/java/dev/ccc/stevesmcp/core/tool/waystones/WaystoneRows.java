package dev.ccc.stevesmcp.core.tool.waystones;

import dev.ccc.stevesmcp.core.port.waystones.WaystoneReader.Waystone;
import dev.ccc.stevesmcp.core.text.UntrustedText;
import dev.ccc.stevesmcp.core.tool.BlockPosition;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** Turns waystones into answer rows: cleaned names, a short type, distance to a centre. */
final class WaystoneRows {
    static final int MAX_NAME = 64;
    static final int MAX_OWNER = 32;

    /** Name order: case-insensitive cleaned name, then id (stable). */
    static final Comparator<Waystone> BY_DIMENSION_NAME = Comparator.comparing(Waystone::dimension)
            .thenComparing(w -> cleanName(w).toLowerCase(Locale.ROOT))
            .thenComparing(Waystone::id);

    private WaystoneRows() {
    }

    static String cleanName(Waystone w) {
        return UntrustedText.clean(w.name(), MAX_NAME);
    }

    /**
     * {@code waystone}, {@code sharestone}, {@code warp_plate}, {@code warp_portal}, {@code fleeting_memorial}, or
     * the type id's path for anything else.
     */
    static String kind(String typeId) {
        String path = typeId.substring(typeId.indexOf(':') + 1);
        return path.endsWith("_sharestone") ? "sharestone" : path;
    }

    /** Straight-line distance in blocks; only meaningful in the same dimension. */
    static double distance(Waystone w, BlockPosition c) {
        double dx = w.x() - c.x();
        double dy = w.y() - c.y();
        double dz = w.z() - c.z();
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    static Comparator<Waystone> byDistance(BlockPosition c) {
        return Comparator.<Waystone>comparingDouble(w -> distance(w, c)).thenComparing(Waystone::id);
    }

    static boolean hasText(Waystone w) {
        return !w.name().isBlank() || w.owner() != null;
    }

    static Map<String, Object> row(Waystone w, BlockPosition centre) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", cleanName(w));
        m.put("type", kind(w.typeId()));
        m.put("type_id", w.typeId());
        m.put("dimension", w.dimension());
        m.put("x", w.x());
        m.put("y", w.y());
        m.put("z", w.z());
        m.put("global", w.global());
        if (w.owner() != null) {
            m.put("owner", UntrustedText.clean(w.owner(), MAX_OWNER));
        }
        if (centre != null) {
            m.put("distance", Math.round(distance(w, centre) * 10) / 10.0);
        }
        m.put("id", w.id());
        return m;
    }
}
