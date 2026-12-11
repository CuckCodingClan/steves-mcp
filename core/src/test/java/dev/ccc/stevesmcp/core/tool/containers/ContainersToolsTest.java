package dev.ccc.stevesmcp.core.tool.containers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.ccc.stevesmcp.core.port.containers.ContainerReader;
import dev.ccc.stevesmcp.core.port.containers.KnownAggregators;
import dev.ccc.stevesmcp.core.tool.BlockPosition;
import dev.ccc.stevesmcp.core.tool.ToolArgException;
import dev.ccc.stevesmcp.core.tool.ToolArgs;
import dev.ccc.stevesmcp.core.tool.ToolDescriptor;
import dev.ccc.stevesmcp.core.tool.ToolNotAvailableException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ContainersToolsTest {

    private static final ContainerReader.View CHEST = new ContainerReader.View("minecraft:chest", false, null, 27,
            false,
            List.of(new ContainerReader.StackView(0, "minecraft:cobblestone", 3000, 4096, null),
                    new ContainerReader.StackView(1, "minecraft:stick", 5, 64, "evil\u0007 name"),
                    new ContainerReader.StackView(2, "minecraft:dirt", 1, 64, null)),
            List.of(new ContainerReader.TankView(0, "minecraft:water", 2000, 8000)),
            new ContainerReader.EnergyView(10, 100));

    private final FakeReader fake = new FakeReader();
    private final ContainersTools tools = new ContainersTools(fake);

    private Map<String, Object> call(ToolDescriptor tool, Map<String, Object> args) {
        return tools.call(tool.name(), ToolArgs.of(args, tool));
    }

    @Test
    void readContainerShape() {
        fake.read = ContainerReader.Read.of(CHEST);
        Map<String, Object> out = call(ContainersTools.READ_CONTAINER, Map.of("x", 1, "y", 2, "z", 3));
        assertEquals("minecraft:chest", out.get("block"));
        assertEquals(false, out.get("aggregate"));
        assertEquals(3, out.get("total"));
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> stacks = (List<Map<String, Object>>) out.get("stacks");
        assertEquals(3000L, stacks.get(0).get("count"));
        assertEquals(4096L, stacks.get(0).get("slot_limit"));
        assertFalse(stacks.get(2).containsKey("slot_limit"));
        assertEquals("item", stacks.get(0).get("kind"));
        assertEquals(Map.of("stored_fe", 10L, "capacity_fe", 100L), out.get("energy"));
        assertEquals(List.of(Map.of("tank", 0, "item", "minecraft:water", "kind", "fluid", "unit", "mB",
                "count", 2000L, "capacity", 8000L)), out.get("tanks"));
        assertFalse(fake.lastFull);
    }

    @Test
    void customNamesAreCleanedAndMarkedUntrusted() {
        fake.read = ContainerReader.Read.of(CHEST);
        Map<String, Object> out = call(ContainersTools.READ_CONTAINER,
                Map.of("x", 1, "y", 2, "z", 3, "detail", true));
        assertTrue(fake.lastFull);
        assertEquals(true, out.get("untrusted"));
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> stacks = (List<Map<String, Object>>) out.get("stacks");
        assertFalse(((String) stacks.get(1).get("name")).contains("\u0007"));
    }

    @Test
    void readContainerPagesStacks() {
        fake.read = ContainerReader.Read.of(CHEST);
        Map<String, Object> out = call(ContainersTools.READ_CONTAINER,
                Map.of("x", 1, "y", 2, "z", 3, "limit", 2));
        assertEquals(true, out.get("has_more"));
        assertEquals(3, out.get("total"));
        assertEquals(2, ((List<?>) out.get("stacks")).size());
    }

    @Test
    void readContainerUnloaded() {
        fake.read = ContainerReader.Read.notLoaded();
        Map<String, Object> out = call(ContainersTools.READ_CONTAINER, Map.of("x", 1, "y", 2, "z", 3));
        assertEquals(false, out.get("loaded"));
        assertEquals(1, out.get("x"));
    }

    @Test
    void sideIsPassedAndChecked() {
        fake.read = ContainerReader.Read.of(CHEST);
        call(ContainersTools.READ_CONTAINER, Map.of("x", 1, "y", 2, "z", 3, "side", "north"));
        assertEquals("north", fake.lastSide);
        assertThrows(ToolArgException.class,
                () -> call(ContainersTools.READ_CONTAINER, Map.of("x", 1, "y", 2, "z", 3, "side", "left")));
    }

    @Test
    void findContainersListsHitsAndTruncation() {
        fake.scan = new ContainerReader.Scan(true,
                List.of(new ContainerReader.Hit(1, 2, 3, "minecraft:chest", 2, 27, 0, 1.234),
                        new ContainerReader.Hit(4, 2, 3, "minecraft:barrel", 0, 27, 0, 3.0)), 2048, true,
                Map.of(ContainerReader.Unread.LOOT_NOT_GENERATED, 2, ContainerReader.Unread.BACKPACK_BLOCK, 1,
                        ContainerReader.Unread.NEIGHBOUR_NOT_LOADED, 5), 0);
        Map<String, Object> out = call(ContainersTools.FIND_CONTAINERS, Map.of("x", 0, "y", 2, "z", 3, "radius", 8));
        assertEquals(2, out.get("total"));
        assertEquals(true, out.get("truncated"));
        assertEquals(2048, out.get("scanned"));
        assertEquals("block_entity_cap", out.get("truncated_reason"));
        assertEquals(2, out.get("loot_not_generated"));
        assertEquals(1, out.get("backpack_block"));
        assertEquals(5, out.get("neighbour_not_loaded"));
        assertEquals(8, fake.lastRadius);
        assertFalse(fake.lastQuery.isFilter());
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> items = (List<Map<String, Object>>) out.get("items");
        assertEquals(1.2, items.get(0).get("distance"));
        assertFalse(items.get(0).containsKey("count"));
    }

    @Test
    void findContainersNeedsRadiusAndChecksRange() {
        assertThrows(ToolArgException.class,
                () -> call(ContainersTools.FIND_CONTAINERS, Map.of("x", 0, "y", 2, "z", 3)));
        assertThrows(ToolArgException.class,
                () -> call(ContainersTools.FIND_CONTAINERS, Map.of("x", 0, "y", 2, "z", 3, "radius", 33)));
    }

    @Test
    void findItemTotalsAcrossContainers() {
        fake.scan = new ContainerReader.Scan(true,
                List.of(new ContainerReader.Hit(1, 2, 3, "minecraft:chest", 1, 27, 10, 1),
                        new ContainerReader.Hit(2, 2, 3, "minecraft:chest", 1, 4096, 5_000_000_000L, 2)),
                2, false, Map.of(), 1);
        Map<String, Object> out = call(ContainersTools.FIND_ITEM,
                Map.of("x", 0, "y", 2, "z", 3, "radius", 8, "item", "iron_ingot"));
        assertEquals(5_000_000_010L, out.get("total_count"));
        assertEquals("slot_cap", out.get("truncated_reason"));
        assertEquals(1, out.get("slots_read_cut"));
        assertEquals("minecraft:iron_ingot", fake.lastQuery.item());
        assertEquals("minecraft:iron_ingot", out.get("item"));
    }

    @Test
    void findItemByTag() {
        fake.scan = new ContainerReader.Scan(true, List.of(), 0, false, Map.of(), 0);
        Map<String, Object> out = call(ContainersTools.FIND_ITEM,
                Map.of("x", 0, "y", 2, "z", 3, "radius", 8, "tag", "c:ingots/iron"));
        assertEquals("c:ingots/iron", fake.lastQuery.tag());
        assertEquals(0L, out.get("total_count"));
    }

    @Test
    void findItemNeedsExactlyOneOfItemAndTag() {
        assertThrows(ToolArgException.class,
                () -> call(ContainersTools.FIND_ITEM, Map.of("x", 0, "y", 2, "z", 3, "radius", 8)));
        assertThrows(ToolArgException.class, () -> call(ContainersTools.FIND_ITEM,
                Map.of("x", 0, "y", 2, "z", 3, "radius", 8, "item", "a:b", "tag", "a:c")));
    }

    @Test
    void findItemUnloaded() {
        fake.scan = ContainerReader.Scan.notLoaded();
        Map<String, Object> out = call(ContainersTools.FIND_ITEM,
                Map.of("x", 0, "y", 2, "z", 3, "radius", 8, "item", "a:b"));
        assertEquals(false, out.get("loaded"));
    }

    @Test
    void aggregatorsAreRecognised() {
        assertTrue(KnownAggregators.isAggregator("functionalstorage:storage_controller"));
        assertTrue(KnownAggregators.isAggregator("functionalstorage:framed_storage_controller"));
        assertTrue(KnownAggregators.isAggregator("sophisticatedstorage:controller"));
        assertFalse(KnownAggregators.isAggregator("functionalstorage:oak_drawer_1"));
        assertFalse(KnownAggregators.isAggregator("minecraft:chest"));
        assertFalse(KnownAggregators.isAggregator("othermod:controller"));
    }

    @Test
    void groupDeclaresThreeToolsOnContainersCapability() {
        assertEquals(List.of("read_container", "find_containers", "find_item"),
                tools.tools().stream().map(ToolDescriptor::name).toList());
    }

    @Test
    void unsafeReadDoesNotPretendTheChestIsEmpty() {
        fake.read = ContainerReader.Read.unread("minecraft:chest", ContainerReader.Unread.LOOT_NOT_GENERATED);
        Map<String, Object> out = call(ContainersTools.READ_CONTAINER, Map.of("x", 1, "y", 2, "z", 3));
        assertEquals(true, out.get("loot_not_generated"));
        assertEquals("minecraft:chest", out.get("block"));
        assertFalse(out.containsKey("stacks"));
    }

    @Test
    void findsUsePlayerCentreAndRejectMixedCentres() {
        var center = new BlockPosition("minecraft:the_nether", 5, 65, 6);
        fake.playerCenter = center;
        call(ContainersTools.FIND_CONTAINERS, Map.of("player", "Steve", "radius", 8));
        assertEquals(center, fake.lastCenter);
        fake.lastCenter = null;
        call(ContainersTools.FIND_ITEM, Map.of("player", "Steve", "item", "stone", "radius", 8));
        assertEquals(center, fake.lastCenter);
        assertThrows(ToolArgException.class, () -> call(ContainersTools.FIND_CONTAINERS,
                Map.of("player", "Steve", "x", 1, "radius", 8)));
        assertTrue(assertThrows(ToolNotAvailableException.class, () -> call(ContainersTools.FIND_CONTAINERS,
                Map.of("player", "Offline", "radius", 8))).getMessage().contains("list_players"));
    }

    private static final class FakeReader implements ContainerReader {
        Read read = Read.notLoaded();
        Scan scan = Scan.notLoaded();
        String lastSide;
        boolean lastFull;
        int lastRadius;
        ItemQuery lastQuery;
        BlockPosition playerCenter;
        BlockPosition lastCenter;

        @Override
        public BlockPosition playerPosition(String player) {
            if (!"Steve".equals(player) || playerCenter == null) {
                throw new ToolNotAvailableException("player is not online; use list_players");
            }
            return playerCenter;
        }

        @Override
        public Read read(BlockPosition pos, String side, boolean full) {
            lastSide = side;
            lastFull = full;
            return read;
        }

        @Override
        public Scan scan(BlockPosition center, int radius, ItemQuery query) {
            lastCenter = center;
            lastRadius = radius;
            lastQuery = query;
            return scan;
        }
    }
}
