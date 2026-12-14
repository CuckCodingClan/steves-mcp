package dev.ccc.stevesmcp.core.tool.world;

import dev.ccc.stevesmcp.core.port.Page;
import dev.ccc.stevesmcp.core.port.world.WorldReader;
import dev.ccc.stevesmcp.core.text.UntrustedText;
import dev.ccc.stevesmcp.core.tool.Answers;
import dev.ccc.stevesmcp.core.tool.BlockPosition;
import dev.ccc.stevesmcp.core.tool.Paging;
import dev.ccc.stevesmcp.core.tool.ToolArgException;
import dev.ccc.stevesmcp.core.tool.ToolArgs;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** {@code resolve_item}, the {@code name_search} of list_registry and {@code who_owns_here}. */
final class WorldLookups {

    static final int DEFAULT_RESOLVE_LIMIT = 5;
    static final int MAX_RESOLVE_LIMIT = 25;

    private WorldLookups() {
    }

    static Map<String, Object> resolveItem(WorldReader reader, ToolArgs args) {
        String text = args.requiredString("text", 64).strip();
        String kind = args.optionalString("kind", null, 8);
        if (text.isEmpty()) {
            throw new ToolArgException("text must not be empty; give an item name such as 'Diamond' or part of an id");
        }
        if (kind != null && !ItemNames.KINDS.contains(kind)) {
            throw new ToolArgException("kind must be one of item, block, fluid");
        }
        int limit = args.optionalInt("limit", DEFAULT_RESOLVE_LIMIT, 1, MAX_RESOLVE_LIMIT);
        List<WorldReader.NamedEntry> ranked = ItemNames.rank(
                reader.namedEntries(kind == null ? ItemNames.KINDS : List.of(kind)), text);
        List<Map<String, Object>> matches = new ArrayList<>();
        for (WorldReader.NamedEntry e : ranked.subList(0, Math.min(limit, ranked.size()))) {
            matches.add(entry(e));
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("matches", matches);
        out.put("total", ranked.size());
        out.put("has_more", ranked.size() > limit);
        if (ranked.size() > limit) {
            out.put("truncated_reason", "limit " + limit + "; raise limit (max " + MAX_RESOLVE_LIMIT + ") or be more specific");
        }
        if (matches.isEmpty()) {
            out.put("hint", "no match; try fewer words, or list_registry with search for ids");
        }
        out.put("untrusted", true); // names of modded content are not ours
        return out;
    }

    private static Map<String, Object> entry(WorldReader.NamedEntry e) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", e.id());
        m.put("name", e.name() == null ? null : UntrustedText.clean(e.name(), WorldAnswers.MAX_NAME));
        m.put("kind", e.kind());
        m.put("mod", e.mod());
        return m;
    }

    /** list_registry with {@code name_search}: ids whose English display name or id matches, ranked. */
    static Map<String, Object> registryByName(WorldReader reader, String registry, String text, Paging paging) {
        String kind = switch (registry) {
            case "minecraft:item" -> "item";
            case "minecraft:block" -> "block";
            case "minecraft:fluid" -> "fluid";
            default -> throw new ToolArgException("name_search works on minecraft:item, minecraft:block and "
                    + "minecraft:fluid only; for other registries use search on the id");
        };
        List<WorldReader.NamedEntry> ranked = ItemNames.rank(reader.namedEntries(List.of(kind)), text);
        Page<WorldReader.NamedEntry> page = Page.of(ranked, paging.offset(), paging.limit());
        List<Map<String, Object>> items = new ArrayList<>();
        for (WorldReader.NamedEntry e : page.items()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", e.id());
            m.put("name", e.name() == null ? null : UntrustedText.clean(e.name(), WorldAnswers.MAX_NAME));
            items.add(m);
        }
        return Answers.page(items, page, true);
    }

    static Map<String, Object> whoOwnsHere(WorldReader reader, ToolArgs args) {
        BlockPosition pos = WorldArea.entityCenter(reader, args);
        WorldReader.Ownership o = reader.ownership(pos);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("dimension", pos.dimension());
        out.put("x", pos.x());
        out.put("y", pos.y());
        out.put("z", pos.z());
        out.put("chunk_loaded", o.loaded());
        out.put("claim", cleaned(o.owners().get("claim")));
        out.put("colony", cleaned(o.owners().get("colony")));
        boolean owned = out.get("claim") != null || out.get("colony") != null;
        if (!owned) {
            out.put("hint", o.loaded() ? "unclaimed: no FTB claim and no colony here"
                    : "chunk not loaded: colony ownership unknown; ftb_claim_at still answers for claims");
        }
        out.put("untrusted", owned);
        return out;
    }

    /** Copies an owner map, cleaning every string value. */
    @SuppressWarnings("unchecked")
    static Map<String, Object> cleaned(Object owner) {
        if (!(owner instanceof Map<?, ?> raw)) {
            return null;
        }
        Map<String, Object> out = new LinkedHashMap<>();
        ((Map<String, Object>) raw).forEach((k, v) -> out.put(k,
                v instanceof String s ? UntrustedText.clean(s, WorldAnswers.MAX_NAME) : v));
        return out;
    }
}
