package dev.ccc.stevesmcp.core.tool.ae2;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.ccc.stevesmcp.core.port.Skipped;
import dev.ccc.stevesmcp.core.port.ae2.Ae2Reader;
import dev.ccc.stevesmcp.core.port.ae2.Ae2Reader.StoredKey;
import dev.ccc.stevesmcp.core.tool.BlockPosition;
import dev.ccc.stevesmcp.core.tool.ToolArgException;
import dev.ccc.stevesmcp.core.tool.ToolArgs;
import dev.ccc.stevesmcp.core.tool.ToolDescriptor;
import dev.ccc.stevesmcp.core.tool.ToolNotAvailableException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class Ae2ToolsTest {

    private static final Ae2Reader.ByteTotals NO_BYTES = new Ae2Reader.ByteTotals(0, 0, 0L, 0);

    /** Reader with settable state; "missing" simulates no network. */
    private static final class FakeReader implements Ae2Reader {
        boolean loaded = true;
        boolean missing = false;
        List<StoredKey> keys = new ArrayList<>();
        List<CraftableKey> craftables = new ArrayList<>();
        List<Cpu> cpus = new ArrayList<>();
        NetworkInfo info = new NetworkInfo(true, true, false, "NO_CONTROLLER", "DEFAULT", 3,
                100.5, 200, 402, 800, 1.234, 0.5, 0.25, 2, 3, 7,
                new ByteTotals(2, 131072, 4096L, 0), new ByteTotals(1, 65536, null, 0), NO_BYTES);

        private void check() {
            if (missing) {
                throw new ToolNotAvailableException("no AE2 network at this position");
            }
        }

        @Override
        public boolean isLoaded(BlockPosition pos) {
            return loaded;
        }

        @Override
        public NetworkInfo networkInfo(BlockPosition pos) {
            check();
            return info;
        }

        @Override
        public List<StoredKey> storedKeys(BlockPosition pos) {
            check();
            return keys;
        }

        @Override
        public KeyInfo keyInfo(BlockPosition pos, String kind, String id) {
            check();
            long sum = 0;
            int variants = 0;
            for (StoredKey k : keys) {
                if ((kind.isEmpty() || k.kind().equals(kind)) && k.id().equals(id)) {
                    sum += k.amount();
                    variants++;
                }
            }
            return new KeyInfo(kind.isEmpty() ? "item" : kind, id, sum, variants, true, 2, "Name", variants > 1);
        }

        @Override
        public List<CraftableKey> craftables(BlockPosition pos) {
            check();
            return craftables;
        }

        @Override
        public CraftingOverview crafting(BlockPosition pos) {
            check();
            return new CraftingOverview(cpus);
        }
    }

    private static StoredKey key(String kind, String id, long amount, boolean components, boolean craftable) {
        return new Ae2Reader.StoredKey(kind, "ae2:" + kind.charAt(0), id, amount, components,
                () -> "Name of " + id, () -> craftable);
    }

    private final FakeReader reader = new FakeReader();
    private final Ae2Tools tools = new Ae2Tools(reader);

    private Map<String, Object> call(ToolDescriptor tool, Map<String, Object> extra) {
        Map<String, Object> raw = new HashMap<>(Map.of("x", 1, "y", 2, "z", 3));
        raw.putAll(extra);
        return tools.call(tool.name(), ToolArgs.of(raw, tool));
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> items(Map<String, Object> answer) {
        return (List<Map<String, Object>>) answer.get("items");
    }

    @Test
    void descriptorsAreFiveAndUnique() {
        assertEquals(List.of("ae2_network_info", "ae2_list_items", "ae2_get_item", "ae2_list_craftables",
                "ae2_crafting_jobs"), tools.tools().stream().map(ToolDescriptor::name).toList());
    }

    @Test
    @SuppressWarnings("unchecked")
    void networkInfoShape() {
        Map<String, Object> a = call(Ae2Tools.NETWORK_INFO, Map.of());
        assertEquals(true, a.get("online"));
        assertEquals(true, a.get("powered"));
        assertEquals(3, a.get("channels_used"));
        assertEquals(2, a.get("drives"));
        Map<String, Object> energy = (Map<String, Object>) a.get("energy");
        assertEquals(100.5, energy.get("stored_ae"));
        assertEquals(402.0, energy.get("stored_fe"));
        assertEquals(1.23, energy.get("idle_usage_ae_per_tick"));
        Map<String, Object> itemStorage = (Map<String, Object>) a.get("item_storage");
        assertEquals(131072L, itemStorage.get("total_bytes"));
        assertEquals(4096L, itemStorage.get("used_bytes"));
        Map<String, Object> fluidStorage = (Map<String, Object>) a.get("fluid_storage");
        assertNull(fluidStorage.get("used_bytes"));
    }

    @Test
    void notLoadedAnswersWithoutReading() {
        reader.loaded = false;
        Map<String, Object> a = call(Ae2Tools.NETWORK_INFO, Map.of());
        assertEquals(false, a.get("loaded"));
        assertEquals(1, a.get("x"));
    }

    @Test
    void noNetworkIsNotAvailable() {
        reader.missing = true;
        for (ToolDescriptor t : tools.tools()) {
            Map<String, Object> extra = t == Ae2Tools.GET_ITEM ? Map.of("item", "minecraft:stone") : Map.of();
            assertThrows(ToolNotAvailableException.class, () -> call(t, extra), t.name());
        }
    }

    @Test
    void listItemsSortsByCountThenPagesAndKeepsLongs() {
        reader.keys.add(key("item", "minecraft:stone", 5_000_000_000L, false, false));
        reader.keys.add(key("item", "minecraft:dirt", 10, false, true));
        reader.keys.add(key("fluid", "minecraft:water", 8000, false, false));
        Map<String, Object> a = call(Ae2Tools.LIST_ITEMS, Map.of("limit", 2));
        assertEquals(3, a.get("total"));
        assertEquals(true, a.get("has_more"));
        assertEquals(false, a.get("untrusted"));
        List<Map<String, Object>> items = items(a);
        assertEquals(2, items.size());
        assertEquals("minecraft:stone", items.get(0).get("item"));
        assertEquals(5_000_000_000L, items.get(0).get("count"));
        assertEquals("mB", items.get(1).get("unit"));
        Map<String, Object> page2 = call(Ae2Tools.LIST_ITEMS, Map.of("limit", 2, "offset", 2));
        assertEquals("minecraft:dirt", items(page2).get(0).get("item"));
        assertEquals(true, items(page2).get(0).get("craftable"));
        assertFalse((Boolean) page2.get("has_more"));
    }

    @Test
    void listItemsFiltersAndSortsByName() {
        reader.keys.add(key("item", "minecraft:stone", 5, false, false));
        reader.keys.add(key("item", "mekanism:steel_ingot", 9, false, false));
        reader.keys.add(key("fluid", "minecraft:water", 8000, false, false));
        assertEquals(1, items(call(Ae2Tools.LIST_ITEMS, Map.of("search", "MEKA"))).size());
        assertEquals("minecraft:water", items(call(Ae2Tools.LIST_ITEMS, Map.of("kind", "fluid"))).get(0).get("item"));
        List<Map<String, Object>> byName = items(call(Ae2Tools.LIST_ITEMS, Map.of("sort", "name", "kind", "item")));
        assertEquals("mekanism:steel_ingot", byName.get(0).get("item"));
        assertEquals(0, items(call(Ae2Tools.LIST_ITEMS, Map.of("craftable", true))).size());
    }

    @Test
    void listItemsMarksComponentsUntrusted() {
        reader.keys.add(key("item", "minecraft:stick", 1, true, false));
        Map<String, Object> a = call(Ae2Tools.LIST_ITEMS, Map.of());
        assertEquals(true, a.get("untrusted"));
    }

    @Test
    void listItemsRejectsBadArguments() {
        assertThrows(ToolArgException.class, () -> call(Ae2Tools.LIST_ITEMS, Map.of("kind", "gas")));
        assertThrows(ToolArgException.class, () -> call(Ae2Tools.LIST_ITEMS, Map.of("sort", "size")));
        assertThrows(ToolArgException.class, () -> call(Ae2Tools.LIST_ITEMS, Map.of("bogus", 1)));
    }

    @Test
    void getItemSumsVariants() {
        reader.keys.add(key("item", "minecraft:stick", 3, false, false));
        reader.keys.add(key("item", "minecraft:stick", 4, true, false));
        Map<String, Object> a = call(Ae2Tools.GET_ITEM, Map.of("item", "minecraft:stick"));
        assertEquals(7L, a.get("count"));
        assertEquals(2, a.get("variants"));
        assertEquals(2, a.get("patterns"));
        assertEquals(true, a.get("craftable"));
        assertEquals(true, a.get("untrusted"));
        assertThrows(ToolArgException.class, () -> call(Ae2Tools.GET_ITEM, Map.of()));
    }

    @Test
    void listCraftablesFiltersSortsAndPages() {
        for (String id : List.of("minecraft:b", "minecraft:a", "mekanism:c")) {
            reader.craftables.add(new Ae2Reader.CraftableKey("item", "ae2:i", id, () -> id, () -> 3));
        }
        Map<String, Object> a = call(Ae2Tools.LIST_CRAFTABLES, Map.of("limit", 2));
        assertEquals(3, a.get("total"));
        assertEquals(true, a.get("untrusted"));
        assertEquals("mekanism:c", items(a).get(0).get("item"));
        assertEquals(3, items(a).get(0).get("patterns"));
        assertEquals(1, items(call(Ae2Tools.LIST_CRAFTABLES, Map.of("search", "minecraft:a"))).size());
    }

    @Test
    void aKeyWhoseNameLookupThrowsIsSkippedNotTheList() {
        Skipped.take();
        reader.keys.add(key("item", "minecraft:stone", 10, false, false));
        reader.keys.add(new StoredKey("item", "ae2:i", "oddmod:broken", 5, false,
                () -> {
                    throw new IllegalStateException("not registered");
                }, () -> false));
        Map<String, Object> a = call(Ae2Tools.LIST_ITEMS, Map.of());
        assertEquals(List.of("minecraft:stone"), items(a).stream().map(m -> m.get("item")).toList());
        assertEquals(1, Skipped.take());
    }

    @Test
    @SuppressWarnings("unchecked")
    void craftingJobsListsCpusAndJobs() {
        reader.cpus.add(new Ae2Reader.Cpu("Main\nCPU", true, 65536, 2, "ANY",
                new Ae2Reader.Job("item", "ae2:i", "minecraft:stick", () -> "Stick", 64, 200, 50, 12_500_000_000L)));
        reader.cpus.add(new Ae2Reader.Cpu(null, false, 1024, 0, "ANY", null));
        Map<String, Object> a = call(Ae2Tools.CRAFTING_JOBS, Map.of());
        List<Map<String, Object>> cpus = (List<Map<String, Object>>) a.get("cpus");
        List<Map<String, Object>> jobs = (List<Map<String, Object>>) a.get("jobs");
        assertEquals(2, cpus.size());
        assertEquals("Main CPU", cpus.get(0).get("name"));
        assertNull(cpus.get(1).get("name"));
        assertEquals(1, jobs.size());
        assertEquals("minecraft:stick", jobs.get(0).get("item"));
        assertEquals(25.0, jobs.get(0).get("progress_percent"));
        assertEquals(12.5, jobs.get(0).get("elapsed_seconds"));
        assertEquals(64L, jobs.get(0).get("count"));
        assertFalse(jobs.get(0).containsKey("total_items"));
        assertFalse(jobs.get(0).containsKey("progress_items"));
        assertEquals(true, a.get("untrusted"));
    }

    @Test
    void craftingJobsWithoutNamesIsTrusted() {
        reader.cpus.add(new Ae2Reader.Cpu(null, false, 1024, 0, "ANY", null));
        Map<String, Object> a = call(Ae2Tools.CRAFTING_JOBS, Map.of());
        assertEquals(false, a.get("untrusted"));
        assertTrue(((List<?>) a.get("jobs")).isEmpty());
    }

    @Test
    void aCraftableWhosePatternLookupThrowsIsSkipped() {
        Skipped.take();
        reader.craftables.add(new Ae2Reader.CraftableKey("item", "ae2:i", "minecraft:a", () -> "A", () -> 1));
        reader.craftables.add(new Ae2Reader.CraftableKey("item", "ae2:i", "oddmod:b", () -> "B", () -> {
            throw new NoClassDefFoundError("oddmod/Thing");
        }));
        Map<String, Object> a = call(Ae2Tools.LIST_CRAFTABLES, Map.of());
        assertEquals(List.of("minecraft:a"), items(a).stream().map(m -> m.get("item")).toList());
        assertEquals(1, Skipped.take());
    }

    @Test
    void craftableFilterTreatsAFailingLookupAsNotCraftableAndCountsIt() {
        Skipped.take();
        reader.keys.add(key("item", "minecraft:stone", 10, false, true));
        reader.keys.add(new StoredKey("item", "ae2:i", "oddmod:broken", 5, false, () -> "Broken", () -> {
            throw new IllegalStateException("not registered");
        }));
        Map<String, Object> a = call(Ae2Tools.LIST_ITEMS, Map.of("craftable", true));
        assertEquals(List.of("minecraft:stone"), items(a).stream().map(m -> m.get("item")).toList());
        assertEquals(1, Skipped.take());
    }

    @Test
    @SuppressWarnings("unchecked")
    void aJobWhoseNameThrowsIsSkippedButItsCpuIsListed() {
        Skipped.take();
        reader.cpus.add(new Ae2Reader.Cpu(null, true, 1024, 0, "ANY", new Ae2Reader.Job("item", "ae2:i",
                "oddmod:x", () -> {
                    throw new IllegalStateException("no name");
                }, 1, 1, 0, 0)));
        Map<String, Object> a = call(Ae2Tools.CRAFTING_JOBS, Map.of());
        assertEquals(1, ((List<Map<String, Object>>) a.get("cpus")).size());
        assertTrue(((List<?>) a.get("jobs")).isEmpty());
        assertEquals(1, Skipped.take());
    }
}
