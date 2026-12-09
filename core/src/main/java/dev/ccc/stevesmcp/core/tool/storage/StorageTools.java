package dev.ccc.stevesmcp.core.tool.storage;

import dev.ccc.stevesmcp.core.port.Capability;
import dev.ccc.stevesmcp.core.port.storage.StorageSearchReader;
import dev.ccc.stevesmcp.core.port.storage.StorageSearchReader.*;
import dev.ccc.stevesmcp.core.text.UntrustedText;
import dev.ccc.stevesmcp.core.tool.*;
import java.util.*;

public final class StorageTools implements ToolGroup {
    private static final List<String> KINDS = List.of("ae2", "rs", "qio", "controller");
    private static final Map<String, Object> CENTER = Schemas.merge(Schemas.position(), Schemas.props(
            "player", Schemas.string(16, "Online player; alternative to x/y/z/dimension."),
            "radius", Schemas.integer(1, 64, "Radius in blocks; default 32.")));
    public static final ToolDescriptor LIST = new ToolDescriptor("list_networks",
            "Find AE2, RS, QIO and drawer storage systems near a position or player. Returns the nearest "
                    + "member of each, for follow-up with ae2_network_info, rs_network_info, mek_qio_info or read_container.",
            ToolDescriptor.schema(Schemas.merge(CENTER, Schemas.props(
                    "kind", Schemas.enumOf(KINDS, "Only this system kind."),
                    "limit", Schemas.integer(1, 100, "Default 50."))), List.of()), Capability.STORAGE);
    public static final ToolDescriptor FIND = new ToolDescriptor("find_item_everywhere",
            "Count an item or tag across chests, drawers, AE2, Refined Storage and QIO near a position or player. "
                    + "Counts cover entire discovered networks. Linked containers are shown without double counting. "
                    + "Use list_networks for member positions and read_container for individual containers.",
            ToolDescriptor.schema(Schemas.merge(CENTER, Schemas.props(
                    "item", Schemas.resourceId("Item registry id."), "tag", Schemas.resourceId("Item tag, no #."),
                    "sort", Schemas.enumOf(List.of("count", "distance"), "Location order; default count."),
                    "limit", Schemas.integer(1, 100, "Locations listed; default 20."))), List.of()), Capability.STORAGE);
    private final StorageSearchReader reader;

    public StorageTools(StorageSearchReader reader) { this.reader = reader; }
    public Capability capability() { return Capability.STORAGE; }
    public List<ToolDescriptor> tools() { return List.of(LIST, FIND); }

    public Map<String, Object> call(String name, ToolArgs args) {
        boolean list = LIST.name().equals(name);
        if (!list && !FIND.name().equals(name)) throw new IllegalStateException("No handler: " + name);
        String player = args.optionalString("player", null, 16);
        if (player != null) {
            if (!player.matches("[A-Za-z0-9_]{1,16}")) throw new ToolArgException("Invalid player name");
            if (args.optionalInt("x", Integer.MIN_VALUE, -Schemas.COORDINATE_LIMIT, Schemas.COORDINATE_LIMIT) != Integer.MIN_VALUE
                    || args.optionalInt("y", Integer.MIN_VALUE, Schemas.MIN_Y, Schemas.MAX_Y) != Integer.MIN_VALUE
                    || args.optionalInt("z", Integer.MIN_VALUE, -Schemas.COORDINATE_LIMIT, Schemas.COORDINATE_LIMIT) != Integer.MIN_VALUE
                    || args.optionalResourceId("dimension", null) != null) {
                throw new ToolArgException("Give either player or x/y/z/dimension, not both");
            }
        }
        int radius = args.optionalInt("radius", 32, 1, 64);
        int limit = args.optionalInt("limit", list ? 50 : 20, 1, 100);
        String kind = list ? args.optionalString("kind", null, 16) : null;
        if (kind != null && !KINDS.contains(kind)) throw new ToolArgException("Unknown storage kind");
        Query query = null;
        String sort = "count";
        if (!list) {
            String item = args.optionalResourceId("item", null), tag = args.optionalResourceId("tag", null);
            if ((item == null) == (tag == null)) throw new ToolArgException("Give exactly one of item or tag");
            query = new Query(item, tag);
            sort = args.optionalString("sort", "count", 16);
            if (!sort.equals("count") && !sort.equals("distance")) throw new ToolArgException("Invalid sort");
        }
        BlockPosition center = player == null ? args.position() : reader.playerPosition(player);
        Scan scan = reader.scan(center, radius, query, kind);
        if (!scan.loaded()) return Answers.notLoaded(center);
        Map<String, Object> out = new LinkedHashMap<>();
        Map<String, Object> at = StorageAnswers.pos(center);
        if (player != null) at.put("player", player);
        out.put("center", at);
        out.put("radius", radius);
        out.put("sources_unavailable", scan.unavailable());
        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("chunks", scan.chunks());
        stats.put("chunks_unloaded", scan.unloaded());
        stats.put("block_entities", scan.blockEntities());
        stats.put("truncated", scan.cut() != null);
        stats.put("truncated_reason", scan.cut());
        stats.put("elapsed_ms", scan.elapsedMillis());
        out.put("scan", stats);
        var merged = StorageMerge.merge(scan);
        if (list) StorageAnswers.networks(out, scan, merged, limit);
        else StorageAnswers.search(out, scan, merged, query, sort, limit);
        return out;
    }
}
