package dev.ccc.stevesmcp.core.tool.refinedstorage;

import dev.ccc.stevesmcp.core.port.Capability;
import dev.ccc.stevesmcp.core.port.Page;
import dev.ccc.stevesmcp.core.port.refinedstorage.RsReader;
import dev.ccc.stevesmcp.core.text.UntrustedText;
import dev.ccc.stevesmcp.core.tool.Answers;
import dev.ccc.stevesmcp.core.tool.BlockPosition;
import dev.ccc.stevesmcp.core.tool.Paging;
import dev.ccc.stevesmcp.core.tool.ae2.StoragePage;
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
    private static final List<String> KINDS = List.of("item", "fluid", "chemical", "other");
    private static final List<String> SORTS = List.of("count", "name");

    private static final List<String> POS = Schemas.POSITION_REQUIRED;

    public static final ToolDescriptor NETWORK_INFO = new ToolDescriptor("rs_network_info",
            "Health of a Refined Storage network: online, energy (FE and FE/tick), controllers, storage "
                    + "used/total (items and fluids in mB), resource types, patterns and running tasks. "
                    + "Give any member block position; find one with list_networks.",
            ToolDescriptor.schema(Schemas.position(), POS), Capability.RS);

    public static final ToolDescriptor LIST_ITEMS = new ToolDescriptor("rs_list_items",
            "Browse Refined Storage, largest first, paged. Fluids and chemicals are in mB. Filter by id text, "
                    + "kind or craftable. Component variants are separate rows. Give any member block position. "
                    + "For one resource use rs_get_item.",
            ToolDescriptor.schema(Schemas.merge(Schemas.position(), listArgs(), StoragePage.schema()), POS),
            Capability.RS);

    public static final ToolDescriptor GET_ITEM = new ToolDescriptor("rs_get_item",
            "How much of one registry id Refined Storage holds, summed over variants, and whether it can craft it. "
                    + "Fluids and chemicals are in mB. Specify kind to resolve shared ids. Give any member block "
                    + "position; use list_registry to find ids.",
            ToolDescriptor.schema(Schemas.merge(Schemas.position(),
                    Schemas.props("item", Schemas.resourceId("Resource registry id, e.g. minecraft:stone."),
                            "kind", Schemas.enumOf(KINDS, "Resource kind. Auto-detect by default."))),
                    List.of("x", "y", "z", "item")), Capability.RS);

    public static final ToolDescriptor LIST_CRAFTABLES = new ToolDescriptor("rs_list_craftables",
            "What Refined Storage can autocraft: ids and pattern counts, sorted by id and paged. "
                    + "Filter by id text. For one resource use rs_get_item. Give any member block position.",
            ToolDescriptor.schema(Schemas.merge(Schemas.position(),
                    Schemas.props("search", Schemas.string(64, "Text in the resource id.")),
                    StoragePage.schema()), POS), Capability.RS);

    public static final ToolDescriptor CRAFTING_JOBS = new ToolDescriptor("rs_crafting_jobs",
            "Running Refined Storage tasks (max 100): output id, count, state, progress_percent, start time, "
                    + "and how many task items are rejected, missing or locked (counts only). No ETA. "
                    + "Give any member position; see rs_list_craftables for outputs.",
            ToolDescriptor.schema(Schemas.position(), POS), Capability.RS);

    private final RsReader reader;

    public RsTools(RsReader reader) {
        this.reader = Objects.requireNonNull(reader, "reader");
    }

    private static Map<String, Object> listArgs() {
        return Schemas.props(
                "search", Schemas.string(64, "Text in the resource id."),
                "kind", Schemas.enumOf(KINDS, "Only this kind of resource."),
                "craftable", Schemas.bool("Only resources with an autocrafting pattern."),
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
        energy.put("stored_fe", n.energyInfinite() ? null : n.energyStored());
        energy.put("capacity_fe", n.energyInfinite() ? null : n.energyCapacity());
        energy.put("usage_fe_per_tick", n.energyUsage());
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
        Paging paging = StoragePage.paging(args);
        if (!reader.isLoaded(pos)) {
            return Answers.notLoaded(pos);
        }
        var byId = Comparator.comparing(RsReader.Stored::id).thenComparing(RsReader.Stored::kind);
        var byCount = Comparator.comparingLong(RsReader.Stored::amount).reversed();
        var selection = new StoragePage<>(paging, (sort.equals("name") ? byId.thenComparing(byCount)
                : byCount.thenComparing(byId)).thenComparingInt(RsReader.Stored::variant));
        for (RsReader.Stored s : reader.stored(pos).orElseThrow(() -> noNetwork(pos))) {
            if (!selection.visit()) break;
            if (s != null && (kind.isEmpty() || kind.equals(s.kind())) && s.id().contains(search)
                    && (!args.optionalBoolean("craftable", false) || s.craftable())) selection.add(s);
        }
        Page<RsReader.Stored> page = selection.page();
        boolean untrusted = false;
        List<Map<String, Object>> items = new ArrayList<>();
        for (RsReader.Stored s : page.items()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("kind", s.kind());
            m.put("item", s.id());
            m.put("count", s.amount());
            StoragePage.unit(m, s.kind());
            m.put("craftable", s.craftable());
            m.put("has_components", s.hasComponents());
            if (s.customName() != null) {
                m.put("name", UntrustedText.clean(s.customName(), MAX_NAME));
                untrusted = true;
            }
            items.add(m);
        }
        return selection.answer(items, page, untrusted);
    }

    private Map<String, Object> getItem(ToolArgs args) {
        BlockPosition pos = args.position();
        String id = args.requiredResourceId("item");
        if (!reader.isLoaded(pos)) {
            return Answers.notLoaded(pos);
        }
        Iterable<RsReader.Stored> all = reader.stored(pos).orElseThrow(() -> noNetwork(pos));
        String requested = args.optionalString("kind", "", 16);
        if (!requested.isEmpty() && !KINDS.contains(requested)) throw new ToolArgException("Invalid kind");
        var counts = new LinkedHashMap<String, Long>();
        var variants = new LinkedHashMap<String, Integer>();
        var patterns = new LinkedHashMap<String, Integer>();
        var budget = new StoragePage<>(new Paging(0, 1), Comparator.<String>naturalOrder());
        for (RsReader.Stored s : all) {
            if (!budget.visit()) break;
            if (s != null && id.equals(s.id())) {
                counts.merge(s.kind(), s.amount(), Long::sum);
                variants.merge(s.kind(), 1, Integer::sum);
            }
        }
        if (!budget.truncated()) {
            for (RsReader.Craftable c : reader.craftables(pos).orElseThrow(() -> noNetwork(pos))) {
                if (!budget.visit()) break;
                if (c != null && id.equals(c.id())) patterns.merge(c.kind(), c.patterns(), Integer::sum);
            }
        }
        String kind = requested.isEmpty() ? KINDS.stream()
                .filter(k -> counts.containsKey(k) || patterns.containsKey(k)).findFirst().orElse(null) : requested;
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("item", id);
        out.put("kind", kind);
        StoragePage.unit(out, kind);
        out.put("count", counts.getOrDefault(kind, 0L));
        out.put("variants", variants.getOrDefault(kind, 0));
        out.put("craftable", patterns.getOrDefault(kind, 0) > 0);
        out.put("patterns", patterns.getOrDefault(kind, 0));
        budget.markTruncated(out);
        return out;
    }

    private Map<String, Object> listCraftables(ToolArgs args) {
        BlockPosition pos = args.position();
        String search = args.optionalString("search", "", 64).strip().toLowerCase(Locale.ROOT);
        Paging paging = StoragePage.paging(args);
        if (!reader.isLoaded(pos)) {
            return Answers.notLoaded(pos);
        }
        var selection = new StoragePage<>(paging, Comparator.comparing(RsReader.Craftable::id)
                .thenComparing(RsReader.Craftable::kind).thenComparingInt(RsReader.Craftable::variant));
        for (RsReader.Craftable c : reader.craftables(pos).orElseThrow(() -> noNetwork(pos))) {
            if (!selection.visit()) break;
            if (c != null && c.id().contains(search)) selection.add(c);
        }
        Page<RsReader.Craftable> page = selection.page();
        List<Map<String, Object>> items = new ArrayList<>();
        for (RsReader.Craftable c : page.items()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("kind", c.kind());
            m.put("item", c.id());
            try {
                m.put("patterns", c.patterns());
                items.add(m);
            } catch (RuntimeException | LinkageError e) {
                dev.ccc.stevesmcp.core.port.Skipped.one(e);
            }
        }
        return selection.answer(items, page, false);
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
            m.put("item", t.resource());
            m.put("count", t.amount());
            StoragePage.unit(m, t.kind());
            m.put("state", t.state());
            m.put("progress_percent", 100 * Math.max(0.0, Math.min(1.0, t.progress())));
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
