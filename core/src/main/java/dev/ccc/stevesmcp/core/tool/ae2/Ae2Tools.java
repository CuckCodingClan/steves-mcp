package dev.ccc.stevesmcp.core.tool.ae2;

import dev.ccc.stevesmcp.core.port.Capability;
import dev.ccc.stevesmcp.core.port.Page;
import dev.ccc.stevesmcp.core.port.Skipped;
import dev.ccc.stevesmcp.core.port.ae2.Ae2Reader;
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
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Applied Energistics 2 tools. Amounts are long and in the unit AE2 stores: item count for items, millibuckets (mB)
 * for fluids, the raw AE2 amount for other key types (the {@code unit} field says which).
 */
public final class Ae2Tools implements ToolGroup {

    private static final List<String> KINDS = List.of("item", "fluid", "chemical", "other");
    private static final int MAX_NAME = 100;
    private static final int MAX_CPUS = 200;

    public static final ToolDescriptor NETWORK_INFO = new ToolDescriptor("ae2_network_info",
            "State of the ME network that contains the block at the position (any controller, drive, cable, "
                    + "terminal or interface): online, powered, booting, channels used, energy (AE and FE), "
                    + "number of drives and cells, item and fluid storage bytes used/total. Energy per tick values "
                    + "are AE per tick. used_bytes is null when the cell internals cannot be read.",
            ToolDescriptor.schema(Schemas.position(), Schemas.POSITION_REQUIRED), Capability.AE2);

    public static final ToolDescriptor LIST_ITEMS = new ToolDescriptor("ae2_list_items",
            "Stacks stored in the ME network at the position. Amounts are long: item count, fluids in mB. "
                    + "Optional case-insensitive search on the registry id (not on display names), kind filter, "
                    + "sort by count (default, highest first) or name (id order). Stacks with different "
                    + "components (NBT) are separate entries and flagged has_components.",
            ToolDescriptor.schema(Schemas.merge(Schemas.position(),
                    Schemas.props(
                            "search", Schemas.string(64, "Text in the registry id, e.g. iron or mekanism:."),
                            "kind", Schemas.enumOf(KINDS, "Only this kind of key. Default all."),
                            "sort", Schemas.enumOf(List.of("count", "name"), "Default count."),
                            "craftable", Schemas.bool("Only keys the network can craft. Default false (all).")),
                    Schemas.paging()), Schemas.POSITION_REQUIRED), Capability.AE2);

    public static final ToolDescriptor GET_ITEM = new ToolDescriptor("ae2_get_item",
            "Stored amount of one registry id in the ME network, summed over all variants (components), whether it "
                    + "is craftable and how many patterns produce it. Fluids in mB.",
            ToolDescriptor.schema(Schemas.merge(Schemas.position(),
                    Schemas.props(
                            "item", Schemas.resourceId("Registry id, e.g. minecraft:iron_ingot."),
                            "kind", Schemas.enumOf(KINDS, "Key kind. Default item."))),
                    List.of("x", "y", "z", "item")), Capability.AE2);

    public static final ToolDescriptor LIST_CRAFTABLES = new ToolDescriptor("ae2_list_craftables",
            "Everything the ME network has a pattern for, with the number of patterns. Optional case-insensitive "
                    + "search on the registry id; sorted by id.",
            ToolDescriptor.schema(Schemas.merge(Schemas.position(),
                    Schemas.props("search", Schemas.string(64, "Text in the registry id."),
                            "kind", Schemas.enumOf(KINDS, "Only this kind of key. Default all.")),
                    Schemas.paging()), Schemas.POSITION_REQUIRED), Capability.AE2);

    public static final ToolDescriptor CRAFTING_JOBS = new ToolDescriptor("ae2_crafting_jobs",
            "Crafting CPUs of the ME network and the jobs running on them: output, amount, progress (items done of "
                    + "total), elapsed seconds. CPU names are player-written and marked untrusted. CPUs that are "
                    + "unpowered are not listed by AE2.",
            ToolDescriptor.schema(Schemas.position(), Schemas.POSITION_REQUIRED), Capability.AE2);

    private final Ae2Reader reader;

    public Ae2Tools(Ae2Reader reader) {
        this.reader = Objects.requireNonNull(reader, "reader");
    }

    @Override
    public Capability capability() {
        return Capability.AE2;
    }

    @Override
    public List<ToolDescriptor> tools() {
        return List.of(NETWORK_INFO, LIST_ITEMS, GET_ITEM, LIST_CRAFTABLES, CRAFTING_JOBS);
    }

    @Override
    public Map<String, Object> call(String toolName, ToolArgs args) {
        BlockPosition pos = args.position();
        if (!reader.isLoaded(pos)) {
            return Answers.notLoaded(pos);
        }
        return switch (toolName) {
            case "ae2_network_info" -> networkInfo(pos);
            case "ae2_list_items" -> listItems(pos, args);
            case "ae2_get_item" -> getItem(pos, args);
            case "ae2_list_craftables" -> listCraftables(pos, args);
            case "ae2_crafting_jobs" -> craftingJobs(pos);
            default -> throw new IllegalStateException("no handler for tool " + toolName);
        };
    }

    // ---- ae2_network_info ----

    private Map<String, Object> networkInfo(BlockPosition pos) {
        Ae2Reader.NetworkInfo n = reader.networkInfo(pos);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("online", n.online());
        out.put("powered", n.powered());
        out.put("booting", n.booting());
        out.put("controller_state", n.controllerState());
        out.put("channel_mode", n.channelMode());
        out.put("channels_used", n.channelsUsed());
        Map<String, Object> energy = new LinkedHashMap<>();
        energy.put("stored_ae", round(n.storedPowerAe()));
        energy.put("max_ae", round(n.maxStoredPowerAe()));
        energy.put("stored_fe", round(n.storedPowerFe()));
        energy.put("max_fe", round(n.maxStoredPowerFe()));
        energy.put("idle_usage_ae_per_tick", round(n.idleUsageAePerTick()));
        energy.put("average_usage_ae_per_tick", round(n.averageUsageAePerTick()));
        energy.put("average_injection_ae_per_tick", round(n.averageInjectionAePerTick()));
        out.put("energy", energy);
        out.put("drives", n.drives());
        out.put("cells", n.cells());
        out.put("stored_key_types", n.storedKeyTypes());
        out.put("item_storage", bytes(n.itemBytes()));
        out.put("fluid_storage", bytes(n.fluidBytes()));
        out.put("other_storage", bytes(n.otherBytes()));
        return out;
    }

    private static Map<String, Object> bytes(Ae2Reader.ByteTotals b) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("cells", b.cells());
        out.put("total_bytes", b.totalBytes());
        out.put("used_bytes", b.usedBytes());
        out.put("cells_without_byte_info", b.unmeasuredCells());
        return out;
    }

    // ---- ae2_list_items ----

    private Map<String, Object> listItems(BlockPosition pos, ToolArgs args) {
        String search = args.optionalString("search", "", 64).strip().toLowerCase(Locale.ROOT);
        String kind = args.optionalString("kind", "", 16);
        checkKind(kind);
        String sort = args.optionalString("sort", "count", 16);
        if (!sort.equals("count") && !sort.equals("name")) {
            throw new ToolArgException("sort must be count or name");
        }
        boolean onlyCraftable = args.optionalBoolean("craftable", false);
        Paging paging = args.paging();

        List<Ae2Reader.StoredKey> keys = new ArrayList<>();
        for (Ae2Reader.StoredKey key : reader.storedKeys(pos)) {
            if ((kind.isEmpty() || kind.equals(key.kind()))
                    && (search.isEmpty() || key.id().toLowerCase(Locale.ROOT).contains(search))) {
                keys.add(key);
            }
        }
        // craftable=true needs the per-key lookup for every candidate; only then is it paid for all of them.
        if (onlyCraftable) {
            keys.removeIf(k -> !craftable(k));
        }
        Comparator<Ae2Reader.StoredKey> byId = Comparator.comparing(Ae2Reader.StoredKey::id);
        keys.sort(sort.equals("name")
                ? byId.thenComparing(Comparator.comparingLong(Ae2Reader.StoredKey::amount).reversed())
                : Comparator.comparingLong(Ae2Reader.StoredKey::amount).reversed().thenComparing(byId));

        Page<Ae2Reader.StoredKey> page = Page.of(keys, paging.offset(), paging.limit());
        List<Map<String, Object>> items = new ArrayList<>();
        boolean untrusted = false;
        for (Ae2Reader.StoredKey key : page.items()) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("kind", key.kind());
            item.put("key_type", key.keyType());
            item.put("item", key.id());
            item.put("count", key.amount());
            item.put("unit", unit(key.kind()));
            try {
                // The name and craftable lookups run mod code: a key that fails them is skipped, not the list.
                item.put("name", UntrustedText.clean(key.displayName().get(), MAX_NAME));
                item.put("has_components", key.hasComponents());
                item.put("craftable", key.craftable().getAsBoolean());
            } catch (RuntimeException | LinkageError e) {
                Skipped.one(e);
                continue;
            }
            items.add(item);
            // A renamed item carries a player-written display name.
            untrusted |= key.hasComponents();
        }
        return Answers.page(items, page, untrusted);
    }

    // ---- ae2_get_item ----

    private Map<String, Object> getItem(BlockPosition pos, ToolArgs args) {
        String id = args.requiredResourceId("item");
        String kind = args.optionalString("kind", "item", 16);
        checkKind(kind);
        Ae2Reader.KeyInfo info = reader.keyInfo(pos, kind, id);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("kind", info.kind());
        out.put("item", info.id());
        out.put("count", info.amount());
        out.put("unit", unit(info.kind()));
        out.put("variants", info.variants());
        out.put("has_components", info.hasComponents());
        out.put("craftable", info.craftable());
        out.put("patterns", info.patternCount());
        out.put("name", UntrustedText.clean(info.displayName(), MAX_NAME));
        out.put("untrusted", info.hasComponents());
        return out;
    }

    // ---- ae2_list_craftables ----

    private Map<String, Object> listCraftables(BlockPosition pos, ToolArgs args) {
        String search = args.optionalString("search", "", 64).strip().toLowerCase(Locale.ROOT);
        String kind = args.optionalString("kind", "", 16);
        checkKind(kind);
        Paging paging = args.paging();
        List<Ae2Reader.CraftableKey> keys = new ArrayList<>();
        for (Ae2Reader.CraftableKey key : reader.craftables(pos)) {
            if ((kind.isEmpty() || kind.equals(key.kind()))
                    && (search.isEmpty() || key.id().toLowerCase(Locale.ROOT).contains(search))) {
                keys.add(key);
            }
        }
        keys.sort(Comparator.comparing(Ae2Reader.CraftableKey::id));
        Page<Ae2Reader.CraftableKey> page = Page.of(keys, paging.offset(), paging.limit());
        List<Map<String, Object>> items = new ArrayList<>();
        for (Ae2Reader.CraftableKey key : page.items()) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("kind", key.kind());
            item.put("key_type", key.keyType());
            item.put("item", key.id());
            try {
                item.put("name", UntrustedText.clean(key.displayName().get(), MAX_NAME));
                item.put("patterns", key.patternCount().getAsInt());
            } catch (RuntimeException | LinkageError e) {
                Skipped.one(e);
                continue;
            }
            items.add(item);
        }
        // Craftable keys are default (unrenamed) keys, so their names come from the game, not from players.
        return Answers.page(items, page, false);
    }

    // ---- ae2_crafting_jobs ----

    private Map<String, Object> craftingJobs(BlockPosition pos) {
        Ae2Reader.CraftingOverview overview = reader.crafting(pos);
        List<Map<String, Object>> cpus = new ArrayList<>();
        List<Map<String, Object>> jobs = new ArrayList<>();
        boolean untrusted = false;
        int index = 0;
        for (Ae2Reader.Cpu cpu : overview.cpus()) {
            if (cpus.size() >= MAX_CPUS) {
                break;
            }
            index++;
            String name = cpu.name() == null ? null : UntrustedText.clean(cpu.name(), MAX_NAME);
            untrusted |= name != null;
            Map<String, Object> c = new LinkedHashMap<>();
            c.put("index", index);
            c.put("name", name);
            c.put("busy", cpu.busy());
            c.put("storage_bytes", cpu.storageBytes());
            c.put("co_processors", cpu.coProcessors());
            c.put("selection_mode", cpu.selectionMode());
            c.put("has_job", cpu.job() != null);
            cpus.add(c);
            if (cpu.job() != null) {
                try {
                    jobs.add(job(cpu.job(), index, name));
                } catch (RuntimeException | LinkageError e) {
                    Skipped.one(e);
                }
            }
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("cpus", cpus);
        out.put("jobs", jobs);
        out.put("cpu_count", overview.cpus().size());
        out.put("truncated", overview.cpus().size() > MAX_CPUS);
        out.put("untrusted", untrusted);
        return out;
    }

    private static Map<String, Object> job(Ae2Reader.Job job, int cpuIndex, String cpuName) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("cpu_index", cpuIndex);
        out.put("cpu", cpuName);
        out.put("kind", job.kind());
        out.put("key_type", job.keyType());
        out.put("item", job.id());
        out.put("name", UntrustedText.clean(job.displayName().get(), MAX_NAME));
        out.put("amount", job.amount());
        out.put("unit", unit(job.kind()));
        out.put("total_items", job.totalItems());
        out.put("progress_items", job.progress());
        out.put("progress_percent", job.totalItems() <= 0 ? 0.0
                : Math.round(1000.0 * Math.min(job.progress(), job.totalItems()) / job.totalItems()) / 10.0);
        out.put("elapsed_seconds", Math.round(job.elapsedNanos() / 1.0e9 * 10.0) / 10.0);
        return out;
    }

    // ---- helpers ----

    /** Whether the key is craftable; a key whose lookup fails counts as skipped and not craftable. */
    private static boolean craftable(Ae2Reader.StoredKey key) {
        try {
            return key.craftable().getAsBoolean();
        } catch (RuntimeException | LinkageError e) {
            Skipped.one(e);
            return false;
        }
    }

    private static void checkKind(String kind) {
        if (!kind.isEmpty() && !KINDS.contains(kind)) {
            throw new ToolArgException("kind must be one of " + KINDS);
        }
    }

    private static String unit(String kind) {
        return switch (kind) {
            case "item" -> "items";
            case "fluid" -> "mB";
            default -> "raw";
        };
    }

    private static double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
