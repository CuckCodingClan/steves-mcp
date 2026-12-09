package dev.ccc.stevesmcp.core.tool.refinedstorage;

import dev.ccc.stevesmcp.core.port.Capability;
import dev.ccc.stevesmcp.core.port.Page;
import dev.ccc.stevesmcp.core.port.refinedstorage.RsReader;
import dev.ccc.stevesmcp.core.text.UntrustedText;
import dev.ccc.stevesmcp.core.tool.Answers;
import dev.ccc.stevesmcp.core.tool.BlockPosition;
import dev.ccc.stevesmcp.core.tool.Paging;
import dev.ccc.stevesmcp.core.tool.Schemas;
import dev.ccc.stevesmcp.core.tool.ToolArgException;
import dev.ccc.stevesmcp.core.tool.ToolArgs;
import dev.ccc.stevesmcp.core.tool.ToolDescriptor;
import dev.ccc.stevesmcp.core.tool.ToolGroup;
import dev.ccc.stevesmcp.core.tool.ToolNotAvailableException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Refined Storage 2 tools. A network is addressed by the position of any block that belongs to it. Refined
 * Storage 2.0.9 has no crafting CPUs, no ETA and no missing-items list, so none of those are answered.
 */
public final class RsTools implements ToolGroup {

    /** Upper bound for the running tasks in one answer. */
    static final int MAX_JOBS = 100;
    private static final int MAX_NAME = 100;
    private static final List<String> KINDS = List.of("item", "fluid", "other");
    private static final List<String> SORTS = List.of("count", "name");

    private static final List<String> POS = Schemas.POSITION_REQUIRED;

    public static final ToolDescriptor NETWORK_INFO = new ToolDescriptor("rs_network_info",
            "Refined Storage 2 network at a block position (any block of the network): online, energy stored, "
                    + "capacity and usage (infinite with a creative controller), controllers, storage nodes, "
                    + "item and fluid storage used/total, resource types stored, patterns, running tasks.",
            ToolDescriptor.schema(Schemas.position(), POS), Capability.RS);

    public static final ToolDescriptor LIST_ITEMS = new ToolDescriptor("rs_list_items",
            "Resources stored in the network, biggest amount first. Optional search on the id, kind "
                    + "(item, fluid, other) and sort (count, name). Items with different data (damage, "
                    + "enchantments) are separate rows. Fluid amounts are in the units RS uses (1000 per bucket "
                    + "on NeoForge). Custom names are marked untrusted.",
            ToolDescriptor.schema(Schemas.merge(Schemas.position(), listArgs(), Schemas.paging()), POS),
            Capability.RS);

    public static final ToolDescriptor GET_ITEM = new ToolDescriptor("rs_get_item",
            "Stored amount of one resource id (item or fluid) in the network, summed over all variants, "
                    + "the number of variants, whether it is craftable and by how many patterns.",
            ToolDescriptor.schema(Schemas.merge(Schemas.position(),
                    Schemas.props("item", Schemas.resourceId("Item or fluid registry id, e.g. minecraft:stone."))),
                    List.of("x", "y", "z", "item")), Capability.RS);

    public static final ToolDescriptor LIST_CRAFTABLES = new ToolDescriptor("rs_list_craftables",
            "Everything the network has a pattern for (autocrafter patterns), with the number of patterns. "
                    + "Optional search on the id.",
            ToolDescriptor.schema(Schemas.merge(Schemas.position(),
                    Schemas.props("search", Schemas.string(64, "Text in the resource id.")),
                    Schemas.paging()), POS), Capability.RS);

    public static final ToolDescriptor CRAFTING_JOBS = new ToolDescriptor("rs_crafting_jobs",
            "Running autocrafting tasks: id, output, amount, state, progress (0 to 1), start time and how many "
                    + "task items are rejected, missing or locked. Refined Storage 2 has no crafting CPUs, no "
                    + "ETA and no missing-items list, so these are not answered. At most " + MAX_JOBS + " tasks.",
            ToolDescriptor.schema(Schemas.position(), POS), Capability.RS);

    private final RsReader reader;

    public RsTools(RsReader reader) {
        this.reader = Objects.requireNonNull(reader, "reader");
    }

    private static Map<String, Object> listArgs() {
        return Schemas.props(
                "search", Schemas.string(64, "Text in the resource id."),
                "kind", Schemas.enumOf(KINDS, "Only this kind of resource."),
                "sort", Schemas.enumOf(SORTS, "count (biggest first, default) or name."));
    }

    @Override
    public Capability capability() {
        return Capability.RS;
    }

    @Override
    public List<ToolDescriptor> tools() {
        return List.of(NETWORK_INFO, LIST_ITEMS, GET_ITEM, LIST_CRAFTABLES, CRAFTING_JOBS);
    }

    @Override
    public Map<String, Object> call(String toolName, ToolArgs args) {
        return switch (toolName) {
            case "rs_network_info" -> networkInfo(args);
            case "rs_list_items" -> listItems(args);
            case "rs_get_item" -> getItem(args);
            case "rs_list_craftables" -> listCraftables(args);
            case "rs_crafting_jobs" -> craftingJobs(args);
            default -> throw new IllegalStateException("no handler for tool " + toolName);
        };
    }

    private static ToolNotAvailableException noNetwork(BlockPosition pos) {
        return new ToolNotAvailableException("No Refined Storage network at " + pos.dimension() + " " + pos.x()
                + " " + pos.y() + " " + pos.z() + " (not an RS block, or the network is not initialised yet)");
    }

    private Map<String, Object> networkInfo(ToolArgs args) {
        BlockPosition pos = args.position();
        if (!reader.isLoaded(pos)) {
            return Answers.notLoaded(pos);
        }
        RsReader.NetworkInfo n = reader.networkInfo(pos).orElseThrow(() -> noNetwork(pos));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("online", n.online());
        Map<String, Object> energy = new LinkedHashMap<>();
        energy.put("infinite", n.energyInfinite());
        if (!n.energyInfinite()) {
            energy.put("stored", n.energyStored());
            energy.put("capacity", n.energyCapacity());
        }
        energy.put("usage_per_tick", n.energyUsage());
        out.put("energy", energy);
        out.put("controllers", n.controllers());
        out.put("storage_nodes", n.storageNodes());
        out.put("resource_types_stored", n.resourceCount());
        out.put("item_storage", usage(n.items()));
        out.put("fluid_storage", usage(n.fluids()));
        out.put("patterns", n.patterns());
        out.put("craftable_resources", n.craftableResources());
        out.put("running_tasks", n.runningTasks());
        return out;
    }

    private static Map<String, Object> usage(RsReader.Usage u) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("used", u.used());
        if (u.unlimited()) {
            m.put("total", null);
            m.put("unlimited", true);
        } else {
            m.put("total", u.total());
            m.put("unlimited", false);
        }
        return m;
    }

    private Map<String, Object> listItems(ToolArgs args) {
        BlockPosition pos = args.position();
        String search = args.optionalString("search", "", 64).strip().toLowerCase(Locale.ROOT);
        String kind = args.optionalString("kind", "", 16);
        if (!kind.isEmpty() && !KINDS.contains(kind)) {
            throw new ToolArgException("kind must be one of " + KINDS);
        }
        String sort = args.optionalString("sort", "count", 16);
        if (!SORTS.contains(sort)) {
            throw new ToolArgException("sort must be one of " + SORTS);
        }
        Paging paging = args.paging();
        if (!reader.isLoaded(pos)) {
            return Answers.notLoaded(pos);
        }
        List<RsReader.Stored> all = reader.stored(pos).orElseThrow(() -> noNetwork(pos));
        List<RsReader.Stored> rows = new ArrayList<>();
        for (RsReader.Stored s : all) {
            if (!kind.isEmpty() && !kind.equals(s.kind())) {
                continue;
            }
            if (!search.isEmpty() && !s.id().toLowerCase(Locale.ROOT).contains(search)) {
                continue;
            }
            rows.add(s);
        }
        Comparator<RsReader.Stored> byName = Comparator.comparing(RsReader.Stored::id);
        rows.sort("name".equals(sort) ? byName
                : Comparator.comparingLong(RsReader.Stored::amount).reversed().thenComparing(byName));
        Page<RsReader.Stored> page = Page.of(rows, paging.offset(), paging.limit());
        boolean untrusted = false;
        List<Map<String, Object>> items = new ArrayList<>();
        for (RsReader.Stored s : page.items()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("kind", s.kind());
            m.put("id", s.id());
            m.put("amount", s.amount());
            m.put("craftable", s.craftable());
            m.put("has_components", s.hasComponents());
            if (s.customName() != null) {
                m.put("name", UntrustedText.clean(s.customName(), MAX_NAME));
                untrusted = true;
            }
            items.add(m);
        }
        return Answers.page(items, page, untrusted);
    }

    private Map<String, Object> getItem(ToolArgs args) {
        BlockPosition pos = args.position();
        String id = args.requiredResourceId("item");
        if (!reader.isLoaded(pos)) {
            return Answers.notLoaded(pos);
        }
        List<RsReader.Stored> all = reader.stored(pos).orElseThrow(() -> noNetwork(pos));
        long amount = 0;
        int variants = 0;
        boolean craftable = false;
        String kind = null;
        for (RsReader.Stored s : all) {
            if (s.id().equals(id)) {
                amount += s.amount();
                variants++;
                craftable |= s.craftable();
                kind = s.kind();
            }
        }
        int patterns = 0;
        for (RsReader.Craftable c : reader.craftables(pos).orElseThrow(() -> noNetwork(pos))) {
            if (c.id().equals(id)) {
                patterns += c.patterns();
                craftable = true;
                if (kind == null) {
                    kind = c.kind();
                }
            }
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", id);
        out.put("kind", kind);
        out.put("amount", amount);
        out.put("variants", variants);
        out.put("craftable", craftable);
        out.put("patterns", patterns);
        return out;
    }

    private Map<String, Object> listCraftables(ToolArgs args) {
        BlockPosition pos = args.position();
        String search = args.optionalString("search", "", 64).strip().toLowerCase(Locale.ROOT);
        Paging paging = args.paging();
        if (!reader.isLoaded(pos)) {
            return Answers.notLoaded(pos);
        }
        List<RsReader.Craftable> rows = new ArrayList<>();
        for (RsReader.Craftable c : reader.craftables(pos).orElseThrow(() -> noNetwork(pos))) {
            if (search.isEmpty() || c.id().toLowerCase(Locale.ROOT).contains(search)) {
                rows.add(c);
            }
        }
        rows.sort(Comparator.comparing(RsReader.Craftable::id));
        Page<RsReader.Craftable> page = Page.of(rows, paging.offset(), paging.limit());
        List<Map<String, Object>> items = new ArrayList<>();
        for (RsReader.Craftable c : page.items()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("kind", c.kind());
            m.put("id", c.id());
            m.put("patterns", c.patterns());
            items.add(m);
        }
        return Answers.page(items, page, false);
    }

    private Map<String, Object> craftingJobs(ToolArgs args) {
        BlockPosition pos = args.position();
        if (!reader.isLoaded(pos)) {
            return Answers.notLoaded(pos);
        }
        List<RsReader.Task> tasks = reader.tasks(pos).orElseThrow(() -> noNetwork(pos));
        List<Map<String, Object>> jobs = new ArrayList<>();
        for (RsReader.Task t : tasks) {
            if (jobs.size() >= MAX_JOBS) {
                break;
            }
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", t.id());
            m.put("kind", t.kind());
            m.put("output", t.resource());
            m.put("amount", t.amount());
            m.put("state", t.state());
            m.put("progress", Math.max(0.0, Math.min(1.0, t.progress())));
            m.put("start_time_millis", t.startTimeMillis());
            m.put("rejected_items", t.rejected());
            m.put("missing_items", t.noneFound());
            m.put("locked_items", t.locked());
            jobs.add(m);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("jobs", jobs);
        out.put("total", tasks.size());
        out.put("has_more", tasks.size() > jobs.size());
        return out;
    }
}
