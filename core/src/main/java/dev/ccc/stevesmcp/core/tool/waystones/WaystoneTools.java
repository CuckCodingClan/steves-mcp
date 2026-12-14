package dev.ccc.stevesmcp.core.tool.waystones;

import dev.ccc.stevesmcp.core.port.Capability;
import dev.ccc.stevesmcp.core.port.Page;
import dev.ccc.stevesmcp.core.port.waystones.WaystoneReader;
import dev.ccc.stevesmcp.core.port.waystones.WaystoneReader.Waystone;
import dev.ccc.stevesmcp.core.tool.*;
import java.util.*;

/** {@code list_waystones} and {@code nearest_waystone}: where the server's waystones are (Waystones mod). */
public final class WaystoneTools implements ToolGroup {
    private static final Map<String, Object> PLAYER = Schemas.props("player",
            Schemas.string(16, "Online player; alternative to x/y/z/dimension."));

    public static final ToolDescriptor LIST = new ToolDescriptor("list_waystones",
            "Waystones, sharestones, warp plates and portals the server knows: name, type, dimension, x/y/z, global "
                    + "or not, owner (global ones only). Optional search on the name. With a player or x/y/z the list "
                    + "is that dimension only, nearest first, with distance in blocks and an optional radius; "
                    + "otherwise sorted by dimension and name, optional dimension filter. Names are player-written. "
                    + "For the closest few use nearest_waystone.",
            ToolDescriptor.schema(Schemas.merge(Schemas.position(), PLAYER, Schemas.props(
                    "search", Schemas.string(64, "Text in the waystone name (case-insensitive)."),
                    "radius", Schemas.integer(1, Schemas.COORDINATE_LIMIT,
                            "Only waystones within this many blocks of the player or x/y/z.")),
                    Schemas.paging()), List.of()),
            Capability.WAYSTONES);

    public static final ToolDescriptor NEAREST = new ToolDescriptor("nearest_waystone",
            "The waystones closest to a player or x/y/z/dimension, in the same dimension, nearest first, with "
                    + "distance in blocks, name, type, x/y/z, global or not and owner (global ones only). Names are "
                    + "player-written. To find one by name or list all, use list_waystones.",
            ToolDescriptor.schema(Schemas.merge(Schemas.position(), PLAYER, Schemas.props(
                    "count", Schemas.integer(1, 10, "How many; default 3."))), List.of()),
            Capability.WAYSTONES);

    private final WaystoneReader reader;

    public WaystoneTools(WaystoneReader reader) {
        this.reader = Objects.requireNonNull(reader, "reader");
    }

    @Override public Capability capability() { return Capability.WAYSTONES; }

    @Override public List<ToolDescriptor> tools() { return List.of(LIST, NEAREST); }

    @Override
    public Map<String, Object> call(String name, ToolArgs args) {
        if (LIST.name().equals(name)) return list(args);
        if (NEAREST.name().equals(name)) return nearest(args);
        throw new IllegalStateException("No handler: " + name);
    }

    private Map<String, Object> list(ToolArgs args) {
        String search = args.optionalString("search", null, 64);
        String needle = search == null || search.isBlank() ? null : search.strip().toLowerCase(Locale.ROOT);
        int radius = args.optionalInt("radius", 0, 1, Schemas.COORDINATE_LIMIT);
        Paging paging = args.paging();
        BlockPosition centre = WaystoneCentre.of(args, reader);
        if (centre == null && radius != 0) {
            throw new ToolArgException("radius needs a player or x/y/z");
        }
        String dimension = centre != null ? centre.dimension() : args.optionalResourceId("dimension", null);
        var snapshot = reader.waystones();
        List<Waystone> matches = new ArrayList<>();
        for (Waystone w : snapshot.waystones()) {
            if (dimension != null && !dimension.equals(w.dimension())) continue;
            if (needle != null && !WaystoneRows.cleanName(w).toLowerCase(Locale.ROOT).contains(needle)) continue;
            if (radius != 0 && WaystoneRows.distance(w, centre) > radius) continue;
            matches.add(w);
        }
        matches.sort(centre == null ? WaystoneRows.BY_DIMENSION_NAME : WaystoneRows.byDistance(centre));
        Page<Waystone> page = Page.of(matches, paging.offset(), paging.limit());
        List<Map<String, Object>> rows = new ArrayList<>();
        boolean untrusted = false;
        for (Waystone w : page.items()) {
            rows.add(WaystoneRows.row(w, centre));
            untrusted |= WaystoneRows.hasText(w);
        }
        Map<String, Object> out = Answers.page(rows, page, untrusted);
        if (centre != null) out.put("center", centre(centre, args));
        if (radius != 0) out.put("radius", radius);
        if (snapshot.truncated()) {
            out.put("truncated", true);
            out.put("truncated_reason", "cap");
        }
        return out;
    }

    private Map<String, Object> nearest(ToolArgs args) {
        int count = args.optionalInt("count", 3, 1, 10);
        BlockPosition centre = WaystoneCentre.of(args, reader);
        if (centre == null) {
            throw new ToolArgException("Give a player or x/y/z (+ dimension)");
        }
        var snapshot = reader.waystones();
        List<Waystone> same = new ArrayList<>();
        for (Waystone w : snapshot.waystones()) {
            if (centre.dimension().equals(w.dimension())) same.add(w);
        }
        same.sort(WaystoneRows.byDistance(centre));
        List<Map<String, Object>> rows = new ArrayList<>();
        boolean untrusted = false;
        for (Waystone w : same.subList(0, Math.min(count, same.size()))) {
            rows.add(WaystoneRows.row(w, centre));
            untrusted |= WaystoneRows.hasText(w);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("center", centre(centre, args));
        out.put("waystones", rows);
        out.put("in_dimension", same.size());
        if (same.isEmpty()) {
            out.put("note", "No waystone in " + centre.dimension() + "; list_waystones shows the other dimensions.");
        }
        if (snapshot.truncated()) {
            out.put("truncated", true);
            out.put("truncated_reason", "cap");
        }
        out.put("untrusted", untrusted);
        return out;
    }

    private static Map<String, Object> centre(BlockPosition c, ToolArgs args) {
        Map<String, Object> m = new LinkedHashMap<>();
        String player = args.optionalString("player", null, 16);
        if (player != null) m.put("player", player);
        m.put("dimension", c.dimension());
        m.put("x", c.x());
        m.put("y", c.y());
        m.put("z", c.z());
        return m;
    }
}
