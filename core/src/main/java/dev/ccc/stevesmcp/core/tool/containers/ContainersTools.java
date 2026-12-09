package dev.ccc.stevesmcp.core.tool.containers;

import dev.ccc.stevesmcp.core.port.Capability;
import dev.ccc.stevesmcp.core.port.Page;
import dev.ccc.stevesmcp.core.port.containers.ContainerReader;
import dev.ccc.stevesmcp.core.text.UntrustedText;
import dev.ccc.stevesmcp.core.tool.Answers;
import dev.ccc.stevesmcp.core.tool.BlockPosition;
import dev.ccc.stevesmcp.core.tool.Paging;
import dev.ccc.stevesmcp.core.tool.Schemas;
import dev.ccc.stevesmcp.core.tool.ToolArgException;
import dev.ccc.stevesmcp.core.tool.ToolArgs;
import dev.ccc.stevesmcp.core.tool.ToolDescriptor;
import dev.ccc.stevesmcp.core.tool.ToolGroup;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** {@code read_container}, {@code find_containers}, {@code find_item}. Always on. */
public final class ContainersTools implements ToolGroup {

    public static final List<String> SIDES = List.of("down", "up", "north", "south", "west", "east");
    static final int MAX_NAME_LENGTH = 100;
    static final int MAX_RADIUS = 32;

    public static final ToolDescriptor READ_CONTAINER = new ToolDescriptor("read_container",
            "Contents of one block (chest, drawer, machine, tank, battery): paged item slots with real counts, "
                    + "fluid tanks in mB and energy in FE. Get the position from find_containers, find_item or get_block. "
                    + "Normally omit side. aggregate=true means a controller showing other blocks' items. "
                    + "detail=true adds custom names. Unloaded chunks return loaded:false.",
            ToolDescriptor.schema(Schemas.merge(Schemas.position(),
                    Schemas.props(
                            "side", Schemas.enumOf(SIDES, "Block face to read from. Default: no side."),
                            "detail", Schemas.bool("Include custom item names. Default false.")),
                    ContainerInputs.pagingSchema()), Schemas.POSITION_REQUIRED), Capability.CONTAINERS);

    private static final Map<String, Object> SEARCH_CENTER = Schemas.props(
            "radius", Schemas.integer(1, MAX_RADIUS, "Spherical search radius in blocks, 1-32."),
            "player", Schemas.string(16, "Online player name (see list_players) instead of x, y, z and dimension."));

    public static final ToolDescriptor FIND_CONTAINERS = new ToolDescriptor("find_containers",
            "Lists storage blocks (chests, barrels, drawers, machines with inventories) in loaded chunks within "
                    + "a radius of 1-32 blocks, nearest first, with position, block id and slots used/total. "
                    + "Centre on an online player or give x/y/z and optional dimension. Then use read_container. "
                    + "No AE2/RS/QIO contents. If truncated at the block-entity cap, use a smaller radius.",
            ToolDescriptor.schema(Schemas.merge(Schemas.position(), SEARCH_CENTER,
                    ContainerInputs.pagingSchema()), List.of("radius")), Capability.CONTAINERS);

    public static final ToolDescriptor FIND_ITEM = new ToolDescriptor("find_item",
            "Searches only nearby plain containers in loaded chunks, nearest first, with per-container and total counts. "
                    + "Give item (registry id) OR tag (no '#'), and radius 1-32 around an online player or x/y/z. "
                    + "AE2/RS/QIO: use ae2_get_item/rs_get_item/mek_qio_items. For carried items use get_player_inventory "
                    + "or read_backpack.",
            ToolDescriptor.schema(Schemas.merge(Schemas.position(), SEARCH_CENTER,
                    Schemas.props(
                            "item", Schemas.resourceId("Item id, e.g. minecraft:iron_ingot; use list_registry."),
                            "tag", Schemas.resourceId("Item tag id without '#', e.g. c:ingots/iron.")),
                    ContainerInputs.pagingSchema()), List.of("radius")), Capability.CONTAINERS);

    private final ContainerReader reader;

    public ContainersTools(ContainerReader reader) {
        this.reader = Objects.requireNonNull(reader, "reader");
    }

    @Override
    public Capability capability() {
        return Capability.CONTAINERS;
    }

    @Override
    public List<ToolDescriptor> tools() {
        return List.of(READ_CONTAINER, FIND_CONTAINERS, FIND_ITEM);
    }

    @Override
    public Map<String, Object> call(String toolName, ToolArgs args) {
        return switch (toolName) {
            case "read_container" -> readContainer(args);
            case "find_containers" -> findContainers(args);
            case "find_item" -> findItem(args);
            default -> throw new IllegalStateException("no handler for tool " + toolName);
        };
    }

    private Map<String, Object> readContainer(ToolArgs args) {
        BlockPosition pos = args.position();
        String side = args.optionalString("side", null, 5);
        if (side != null && !SIDES.contains(side)) {
            throw new ToolArgException("side must be one of " + SIDES);
        }
        boolean detail = args.optionalBoolean("detail", false);
        Paging paging = ContainerInputs.paging(args);
        ContainerReader.Read read = reader.read(pos, side, detail);
        if (!read.loaded()) {
            return Answers.notLoaded(pos);
        }
        Map<String, Object> out = new LinkedHashMap<>(Answers.notLoaded(pos));
        out.put("loaded", true);
        out.put("block", read.blockId());
        if (read.unread() != null) {
            out.put(read.unread().field(), true);
            return out;
        }
        ContainerReader.View view = read.view();
        Page<ContainerReader.StackView> page = Page.of(view.stacks(), paging.offset(), paging.limit());
        boolean untrusted = false;
        List<Map<String, Object>> stacks = new ArrayList<>();
        for (ContainerReader.StackView s : page.items()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("slot", s.slot());
            m.putAll(Answers.stack(s.item(), s.count()));
            m.put("kind", "item");
            if (s.slotLimit() > 64) {
                m.put("slot_limit", s.slotLimit());
            }
            if (s.customName() != null) {
                m.put("name", UntrustedText.clean(s.customName(), MAX_NAME_LENGTH));
                untrusted = true;
            }
            stacks.add(m);
        }
        out.put("side", view.side());
        out.put("aggregate", view.aggregate());
        out.put("slots", view.slotCount());
        if (view.slotsReadCut()) {
            out.put("slots_read_cut", true);
            out.put("truncated", true);
            out.put("truncated_reason", "slot_cap");
        }
        out.put("stacks", stacks);
        out.put("total", page.total());
        out.put("offset", page.offset());
        out.put("has_more", page.hasMore());
        List<Map<String, Object>> tanks = new ArrayList<>();
        for (ContainerReader.TankView t : view.tanks()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("tank", t.tank());
            m.put("item", t.fluid());
            m.put("count", t.amount());
            m.put("kind", "fluid");
            m.put("unit", "mB");
            m.put("capacity", t.capacity());
            tanks.add(m);
        }
        out.put("tanks", tanks);
        if (view.energy() == null) {
            out.put("energy", null);
        } else {
            out.put("energy", Schemas.props("stored_fe", view.energy().stored(), "capacity_fe", view.energy().capacity()));
        }
        out.put("untrusted", untrusted);
        return out;
    }

    private Map<String, Object> findContainers(ToolArgs args) {
        int radius = args.requiredInt("radius", 1, MAX_RADIUS);
        Paging paging = ContainerInputs.paging(args);
        BlockPosition pos = ContainerInputs.center(args, reader);
        ContainerReader.Scan scan = reader.scan(pos, radius, ContainerReader.ItemQuery.ANY);
        if (!scan.loaded()) {
            return Answers.notLoaded(pos);
        }
        return hits(scan, paging, false);
    }

    private Map<String, Object> findItem(ToolArgs args) {
        String item = args.optionalResourceId("item", null);
        String tag = args.optionalResourceId("tag", null);
        if ((item == null) == (tag == null)) {
            throw new ToolArgException("give exactly one of item or tag");
        }
        int radius = args.requiredInt("radius", 1, MAX_RADIUS);
        Paging paging = ContainerInputs.paging(args);
        BlockPosition pos = ContainerInputs.center(args, reader);
        ContainerReader.Scan scan = reader.scan(pos, radius, new ContainerReader.ItemQuery(item, tag));
        if (!scan.loaded()) {
            return Answers.notLoaded(pos);
        }
        Map<String, Object> out = hits(scan, paging, true);
        long total = 0;
        for (ContainerReader.Hit h : scan.hits()) {
            total += h.count();
        }
        out.put("total_count", total);
        out.put(item != null ? "item" : "tag", item != null ? item : tag);
        return out;
    }

    private static Map<String, Object> hits(ContainerReader.Scan scan, Paging paging, boolean withCount) {
        Page<ContainerReader.Hit> page = Page.of(scan.hits(), paging.offset(), paging.limit());
        List<Map<String, Object>> items = new ArrayList<>();
        for (ContainerReader.Hit h : page.items()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("x", h.x());
            m.put("y", h.y());
            m.put("z", h.z());
            m.put("block", h.blockId());
            m.put("distance", Math.round(h.distance() * 10.0) / 10.0);
            if (withCount) {
                m.put("count", h.count());
            } else {
                m.put("slots_used", h.slotsUsed());
                m.put("slots_total", h.slotsTotal());
            }
            if (h.slotsReadCut()) {
                m.put("slots_read_cut", true);
            }
            items.add(m);
        }
        Map<String, Object> out = new LinkedHashMap<>(Answers.page(items, page, false));
        out.put("loaded", true);
        out.put("scanned", scan.scanned());
        scan.unread().forEach((reason, count) -> out.put(reason.field(), count));
        boolean slotCap = scan.slotsReadCut() > 0;
        out.put("truncated", scan.truncated() || slotCap);
        if (scan.truncated() || slotCap) {
            out.put("truncated_reason", scan.truncated()
                    ? (slotCap ? "block_entity_and_slot_caps" : "block_entity_cap") : "slot_cap");
        }
        if (slotCap) {
            out.put("slots_read_cut", scan.slotsReadCut());
        }
        return out;
    }
}
