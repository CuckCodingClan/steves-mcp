package dev.ccc.stevesmcp.core.tool;

import dev.ccc.stevesmcp.core.port.Page;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Builders for the answer shapes every tool group shares (see docs/tools.md, "Common result conventions"). */
public final class Answers {

    private Answers() {
    }

    /**
     * The page shape: {@code items, total, offset, has_more, untrusted}.
     *
     * @param untrusted true when any item contains player-written text
     */
    public static Map<String, Object> page(List<Map<String, Object>> items, Page<?> page, boolean untrusted) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("items", items);
        out.put("total", page.total());
        out.put("offset", page.offset());
        out.put("has_more", page.hasMore());
        out.put("untrusted", untrusted);
        return out;
    }

    /** An item stack: {@code {item, count}}. Counts are long: AE2 and Refined Storage hold more than an int. */
    public static Map<String, Object> stack(String itemId, long count) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("item", itemId);
        out.put("count", count);
        return out;
    }

    /** The answer for a position in an unloaded chunk: {@code {loaded: false, dimension, x, y, z}}. */
    public static Map<String, Object> notLoaded(BlockPosition pos) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("loaded", false);
        out.put("dimension", pos.dimension());
        out.put("x", pos.x());
        out.put("y", pos.y());
        out.put("z", pos.z());
        return out;
    }
}
