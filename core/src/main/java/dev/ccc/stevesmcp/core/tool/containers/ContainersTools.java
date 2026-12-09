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
            "Contents of the block at a position, read through item, fluid and energy capabilities: stacks with "
                    + "slot numbers and real counts (drawers and bins report more than 64), fluid tanks, energy. "
                    + "Optional side (default: no side, the unrestricted view). Stacks are paged. "
                    + "Custom item names appear only with detail=true and are marked untrusted.",
            ToolDescriptor.schema(Schemas.merge(Schemas.position(),
                    Schemas.props(
                            "side", Schemas.enumOf(SIDES, "Block face to read from. Default: no side."),
                            "detail", Schemas.bool("Include custom item names. Default false.")),
                    Schemas.paging()), Schemas.POSITION_REQUIRED), Capability.CONTAINERS);

    public static final ToolDescriptor FIND_CONTAINERS = new ToolDescriptor("find_containers",
            "Containers (blocks with an item handler) in loaded chunks around a point, nearest first: position, "
                    + "block id, slots used and total. Drawer controllers are left out (they repeat their drawers). "
                    + "Looks at most 2048 block entities; truncated says when that cut the answer.",
            ToolDescriptor.schema(Schemas.merge(Schemas.position(),
                    Schemas.props("radius", Schemas.integer(1, MAX_RADIUS, "Search radius in blocks, 1-32.")),
                    Schemas.paging()), List.of("x", "y", "z", "radius")), Capability.CONTAINERS);

    public static final ToolDescriptor FIND_ITEM = new ToolDescriptor("find_item",
            "Which containers in loaded chunks around a point hold an item (item id) or any item of a tag "
                    + "(tag id without '#'), nearest first, with counts per container and the total. "
                    + "Drawer controllers are left out so nothing is counted twice. Gives exactly one of item/tag.",
            ToolDescriptor.schema(Schemas.merge(Schemas.position(),
                    Schemas.props(
                            "item", Schemas.resourceId("Item id, e.g. minecraft:iron_ingot."),
                            "tag", Schemas.resourceId("Item tag id without '#', e.g. c:ingots/iron."),
                            "radius", Schemas.integer(1, MAX_RADIUS, "Search radius in blocks, 1-32.")),
                    Schemas.paging()), List.of("x", "y", "z", "radius")), Capability.CONTAINERS);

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
        Paging paging = args.paging();
        ContainerReader.Read read = reader.read(pos, side, detail);
        if (!read.loaded()) {
            return Answers.notLoaded(pos);
        }
        ContainerReader.View view = read.view();
        Page<ContainerReader.StackView> page = Page.of(view.stacks(), paging.offset(), paging.limit());
        boolean untrusted = false;
        List<Map<String, Object>> stacks = new ArrayList<>();
        for (ContainerReader.StackView s : page.items()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("slot", s.slot());
            m.putAll(Answers.stack(s.item(), s.count()));
            if (s.slotLimit() > 64) {
                m.put("slot_limit", s.slotLimit());
            }
            if (s.customName() != null) {
                m.put("name", UntrustedText.clean(s.customName(), MAX_NAME_LENGTH));
                untrusted = true;
            }
            stacks.add(m);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("loaded", true);
        out.put("dimension", pos.dimension());
        out.put("x", pos.x());
        out.put("y", pos.y());
        out.put("z", pos.z());
        out.put("block", view.blockId());
        out.put("side", view.side());
        out.put("aggregate", view.aggregate());
        out.put("slots", view.slotCount());
        if (view.slotsReadCut()) {
            out.put("slots_read_cut", true);
        }
        Map<String, Object> pageAnswer = Answers.page(stacks, page, untrusted);
        out.put("stacks", pageAnswer.get("items"));
        out.put("stacks_total", pageAnswer.get("total"));
        out.put("offset", pageAnswer.get("offset"));
        out.put("has_more", pageAnswer.get("has_more"));
        List<Map<String, Object>> tanks = new ArrayList<>();
        for (ContainerReader.TankView t : view.tanks()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("tank", t.tank());
            m.put("fluid", t.fluid());
            m.put("amount", t.amount());
            m.put("capacity", t.capacity());
            tanks.add(m);
        }
        out.put("tanks", tanks);
        if (view.energy() == null) {
            out.put("energy", null);
        } else {
            out.put("energy", Schemas.props("stored", view.energy().stored(), "capacity", view.energy().capacity()));
        }
        out.put("untrusted", untrusted);
        return out;
    }

    private Map<String, Object> findContainers(ToolArgs args) {
        BlockPosition pos = args.position();
        int radius = args.requiredInt("radius", 1, MAX_RADIUS);
        Paging paging = args.paging();
        ContainerReader.Scan scan = reader.scan(pos, radius, ContainerReader.ItemQuery.ANY);
        if (!scan.loaded()) {
            return Answers.notLoaded(pos);
        }
        return hits(scan, paging, false);
    }

    private Map<String, Object> findItem(ToolArgs args) {
        BlockPosition pos = args.position();
        String item = args.optionalResourceId("item", null);
        String tag = args.optionalResourceId("tag", null);
        if ((item == null) == (tag == null)) {
            throw new ToolArgException("give exactly one of item or tag");
        }
        int radius = args.requiredInt("radius", 1, MAX_RADIUS);
        Paging paging = args.paging();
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
            m.put("slots_used", h.slotsUsed());
            m.put("slots_total", h.slotsTotal());
            if (withCount) {
                m.put("count", h.count());
            }
            items.add(m);
        }
        Map<String, Object> out = new LinkedHashMap<>(Answers.page(items, page, false));
        out.put("loaded", true);
        out.put("scanned", scan.scanned());
        out.put("truncated", scan.truncated());
        return out;
    }
}
