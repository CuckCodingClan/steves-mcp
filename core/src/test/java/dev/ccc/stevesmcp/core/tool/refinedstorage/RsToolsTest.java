package dev.ccc.stevesmcp.core.tool.refinedstorage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.ccc.stevesmcp.core.port.Capability;
import dev.ccc.stevesmcp.core.port.refinedstorage.RsReader;
import dev.ccc.stevesmcp.core.port.refinedstorage.RsReader.Craftable;
import dev.ccc.stevesmcp.core.port.refinedstorage.RsReader.Stored;
import dev.ccc.stevesmcp.core.tool.BlockPosition;
import dev.ccc.stevesmcp.core.tool.ToolArgException;
import dev.ccc.stevesmcp.core.tool.ToolArgs;
import dev.ccc.stevesmcp.core.tool.ToolDescriptor;
import dev.ccc.stevesmcp.core.tool.ToolNotAvailableException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class RsToolsTest {

    private static final class Fake implements RsReader {
        boolean loaded = true;
        boolean network = true;
        boolean infinite = false;
        List<Stored> stored = new ArrayList<>();
        List<Craftable> craftables = new ArrayList<>();
        List<Task> tasks = new ArrayList<>();

        @Override
        public boolean isLoaded(BlockPosition pos) {
            return loaded;
        }

        private <T> Optional<T> net(T value) {
            return network ? Optional.of(value) : Optional.empty();
        }

        @Override
        public Optional<NetworkInfo> networkInfo(BlockPosition pos) {
            return net(new NetworkInfo(true, infinite, 500, 1000, 7, 1, 2, stored.size(),
                    new Usage(10, 1000, false), new Usage(5, 0, true), 3, craftables.size(), tasks.size()));
        }

        @Override
        public Optional<List<Stored>> stored(BlockPosition pos) {
            return net(stored);
        }

        @Override
        public Optional<List<Craftable>> craftables(BlockPosition pos) {
            return net(craftables);
        }

        @Override
        public Optional<List<Task>> tasks(BlockPosition pos) {
            return net(tasks);
        }
    }

    private static Stored item(String id, long amount) {
        return new Stored("item", id, amount, false, null, false);
    }

    private static Map<String, Object> call(Fake fake, ToolDescriptor tool, Object... kv) {
        Map<String, Object> raw = new HashMap<>();
        raw.put("x", 1);
        raw.put("y", 2);
        raw.put("z", 3);
        for (int i = 0; i < kv.length; i += 2) {
            raw.put((String) kv[i], kv[i + 1]);
        }
        return new RsTools(fake).call(tool.name(), ToolArgs.of(raw, tool));
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> items(Map<String, Object> answer) {
        return (List<Map<String, Object>>) answer.get("items");
    }

    @Test
    void groupDeclaresFiveToolsForTheRsCapability() {
        RsTools tools = new RsTools(new Fake());
        assertEquals(Capability.RS, tools.capability());
        assertEquals(List.of("rs_network_info", "rs_list_items", "rs_get_item", "rs_list_craftables",
                "rs_crafting_jobs"), tools.tools().stream().map(ToolDescriptor::name).toList());
        tools.tools().forEach(t -> assertEquals(Capability.RS, t.capability()));
    }

    @Test
    @SuppressWarnings("unchecked")
    void networkInfoShape() {
        Fake f = new Fake();
        Map<String, Object> out = call(f, RsTools.NETWORK_INFO);
        assertEquals(true, out.get("online"));
        Map<String, Object> energy = (Map<String, Object>) out.get("energy");
        assertEquals(false, energy.get("infinite"));
        assertEquals(500L, energy.get("stored_fe"));
        assertEquals(1000L, energy.get("capacity_fe"));
        assertEquals(7L, energy.get("usage_fe_per_tick"));
        Map<String, Object> fluids = (Map<String, Object>) out.get("fluid_storage");
        assertEquals(true, fluids.get("unlimited"));
        assertNull(fluids.get("total"));
        Map<String, Object> itemStorage = (Map<String, Object>) out.get("item_storage");
        assertEquals(1000L, itemStorage.get("total"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void creativeEnergyIsReportedAsInfinite() {
        Fake f = new Fake();
        f.infinite = true;
        Map<String, Object> energy = (Map<String, Object>) call(f, RsTools.NETWORK_INFO).get("energy");
        assertEquals(true, energy.get("infinite"));
        assertTrue(energy.containsKey("stored_fe"));
        assertNull(energy.get("stored_fe"));
    }

    @Test
    void noNetworkIsNotAvailableOnEveryTool() {
        Fake f = new Fake();
        f.network = false;
        for (ToolDescriptor t : new RsTools(f).tools()) {
            if (t == RsTools.GET_ITEM) {
                assertThrows(ToolNotAvailableException.class, () -> call(f, t, "item", "minecraft:stone"));
            } else {
                assertThrows(ToolNotAvailableException.class, () -> call(f, t), t.name());
            }
        }
    }

    @Test
    void unloadedChunkAnswersLoadedFalse() {
        Fake f = new Fake();
        f.loaded = false;
        for (ToolDescriptor t : new RsTools(f).tools()) {
            Map<String, Object> out = t == RsTools.GET_ITEM ? call(f, t, "item", "minecraft:stone") : call(f, t);
            assertEquals(false, out.get("loaded"), t.name());
        }
    }

    @Test
    void listItemsSortsByCountDescAndPages() {
        Fake f = new Fake();
        f.stored.add(item("minecraft:dirt", 12));
        f.stored.add(item("minecraft:stone", 5_000_000_000L));
        f.stored.add(new Stored("fluid", "minecraft:water", 8000, false, null, false));
        Map<String, Object> out = call(f, RsTools.LIST_ITEMS, "limit", 2);
        assertEquals(3, out.get("total"));
        assertEquals(true, out.get("has_more"));
        assertEquals("minecraft:stone", items(out).get(0).get("item"));
        assertEquals(5_000_000_000L, items(out).get(0).get("count"));
        assertEquals("fluid", items(out).get(1).get("kind"));
        Map<String, Object> second = call(f, RsTools.LIST_ITEMS, "limit", 2, "offset", 2);
        assertEquals(1, items(second).size());
        assertEquals(false, second.get("has_more"));
    }

    @Test
    void listItemsFiltersAndSortsByName() {
        Fake f = new Fake();
        f.stored.add(item("minecraft:stone", 64));
        f.stored.add(item("minecraft:dirt", 12));
        f.stored.add(new Stored("fluid", "minecraft:water", 1000, false, null, false));
        assertEquals(1, items(call(f, RsTools.LIST_ITEMS, "search", "STONE")).size());
        assertEquals(1, items(call(f, RsTools.LIST_ITEMS, "kind", "fluid")).size());
        assertEquals("minecraft:dirt", items(call(f, RsTools.LIST_ITEMS, "kind", "item", "sort", "name"))
                .get(0).get("item"));
        assertThrows(ToolArgException.class, () -> call(f, RsTools.LIST_ITEMS, "sort", "bogus"));
        assertThrows(ToolArgException.class, () -> call(f, RsTools.LIST_ITEMS, "kind", "bogus"));
    }

    @Test
    void customNamesAreCleanedAndMarkedUntrusted() {
        Fake f = new Fake();
        f.stored.add(item("minecraft:stone", 1));
        assertEquals(false, call(f, RsTools.LIST_ITEMS).get("untrusted"));
        f.stored.add(new Stored("item", "minecraft:diamond_sword", 1, false, "Evil\u0007 name", true));
        Map<String, Object> out = call(f, RsTools.LIST_ITEMS);
        assertEquals(true, out.get("untrusted"));
        String name = (String) items(out).stream().filter(m -> m.containsKey("name")).findFirst().orElseThrow()
                .get("name");
        assertTrue(!name.contains("\u0007"));
    }

    @Test
    void getItemSumsVariantsAndReportsPatterns() {
        Fake f = new Fake();
        f.stored.add(item("minecraft:iron_pickaxe", 1));
        f.stored.add(new Stored("item", "minecraft:iron_pickaxe", 2, false, null, true));
        f.craftables.add(new Craftable("item", "minecraft:iron_pickaxe", 2));
        Map<String, Object> out = call(f, RsTools.GET_ITEM, "item", "minecraft:iron_pickaxe");
        assertEquals(3L, out.get("count"));
        assertEquals(2, out.get("variants"));
        assertEquals(true, out.get("craftable"));
        assertEquals(2, out.get("patterns"));
        Map<String, Object> none = call(f, RsTools.GET_ITEM, "item", "stone");
        assertEquals("minecraft:stone", none.get("item"));
        assertEquals(0L, none.get("count"));
        assertEquals(false, none.get("craftable"));
        assertThrows(ToolArgException.class, () -> call(f, RsTools.GET_ITEM, "item", "Not A Id!"));
    }

    @Test
    void listCraftablesSearchesAndPages() {
        Fake f = new Fake();
        f.craftables.add(new Craftable("item", "minecraft:stick", 1));
        f.craftables.add(new Craftable("item", "minecraft:chest", 2));
        f.craftables.add(new Craftable("item", "minecraft:stone", 1));
        Map<String, Object> all = call(f, RsTools.LIST_CRAFTABLES, "limit", 2);
        assertEquals(3, all.get("total"));
        assertEquals("minecraft:chest", items(all).get(0).get("item"));
        assertEquals(true, all.get("has_more"));
        Map<String, Object> found = call(f, RsTools.LIST_CRAFTABLES, "search", "sto");
        assertEquals(1, items(found).size());
    }

    @Test
    @SuppressWarnings("unchecked")
    void craftingJobsShapeAndLimit() {
        Fake f = new Fake();
        f.tasks.add(new RsReader.Task("uuid-1", "item", "minecraft:stick", 64, "RUNNING", 0.25, 1000L, 1, 2, 0));
        Map<String, Object> out = call(f, RsTools.CRAFTING_JOBS);
        List<Map<String, Object>> jobs = (List<Map<String, Object>>) out.get("jobs");
        assertEquals(1, jobs.size());
        assertEquals("minecraft:stick", jobs.get(0).get("item"));
        assertEquals("RUNNING", jobs.get(0).get("state"));
        assertEquals(25.0, jobs.get(0).get("progress_percent"));
        assertEquals(2, jobs.get(0).get("missing_items"));
        assertEquals(false, out.get("has_more"));
        for (int i = 0; i < RsTools.MAX_JOBS + 5; i++) {
            f.tasks.add(new RsReader.Task("u" + i, "item", "minecraft:stick", 1, "READY", 2.0, 0L, 0, 0, 0));
        }
        Map<String, Object> cut = call(f, RsTools.CRAFTING_JOBS);
        assertEquals(RsTools.MAX_JOBS, ((List<?>) cut.get("jobs")).size());
        assertEquals(true, cut.get("has_more"));
        assertEquals(f.tasks.size(), cut.get("total"));
    }

    @Test
    void badArgumentsAreRejected() {
        Fake f = new Fake();
        assertThrows(ToolArgException.class, () -> ToolArgs.of(Map.of("x", 1, "y", 2), RsTools.NETWORK_INFO));
        assertThrows(ToolArgException.class,
                () -> ToolArgs.of(Map.of("x", 1, "y", 2, "z", 3, "bogus", 1), RsTools.NETWORK_INFO));
        assertThrows(ToolArgException.class, () -> ToolArgs.of(Map.of("x", 1, "y", 2, "z", 3), RsTools.GET_ITEM));
    }
}
