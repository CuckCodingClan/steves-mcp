package dev.ccc.stevesmcp.core.tool.containers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.ccc.stevesmcp.core.port.containers.BackpackReader;
import dev.ccc.stevesmcp.core.port.containers.ContainerReader;
import dev.ccc.stevesmcp.core.tool.ToolArgException;
import dev.ccc.stevesmcp.core.tool.ToolArgs;
import dev.ccc.stevesmcp.core.tool.ToolNotAvailableException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class BackpackToolsTest {

    private List<BackpackReader.Backpack> result = List.of();
    private Integer lastSlot;
    private boolean lastFull;
    private final BackpackTools tools = new BackpackTools((player, slot, full) -> {
        lastSlot = slot;
        lastFull = full;
        return result;
    });

    private Map<String, Object> call(Map<String, Object> args) {
        return tools.call("read_backpack", ToolArgs.of(args, BackpackTools.READ_BACKPACK));
    }

    @Test
    void mapsStacksAndUpgrades() {
        result = List.of(new BackpackReader.Backpack("inventory", 4, "sophisticatedbackpacks:iron_backpack", true,
                54,
                List.of(new ContainerReader.StackView(0, "minecraft:gold_ingot", 500, 512, "bad\u0000name")),
                List.of(new BackpackReader.UpgradeView(0, "sophisticatedbackpacks:pickup_upgrade", true)),
                false, null));
        Map<String, Object> out = call(Map.of("player", "Steve", "slot", 4, "detail", true));
        assertEquals(4, lastSlot);
        assertTrue(lastFull);
        assertEquals(true, out.get("untrusted"));
        @SuppressWarnings("unchecked")
        Map<String, Object> bp = ((List<Map<String, Object>>) out.get("backpacks")).get(0);
        assertEquals(true, bp.get("opened"));
        @SuppressWarnings("unchecked")
        Map<String, Object> stack = ((List<Map<String, Object>>) bp.get("stacks")).get(0);
        assertEquals(500L, stack.get("count"));
        assertEquals(512L, stack.get("slot_limit"));
        assertFalse(((String) stack.get("name")).contains("\u0000"));
        assertEquals(1, ((List<?>) bp.get("upgrades")).size());
    }

    @Test
    void unopenedBackpackHasNoStacks() {
        result = List.of(new BackpackReader.Backpack("curios:back", 0, "sophisticatedbackpacks:backpack", false, 0,
                List.of(), List.of(), false, null));
        Map<String, Object> out = call(Map.of("player", "Steve"));
        assertEquals(null, lastSlot);
        @SuppressWarnings("unchecked")
        Map<String, Object> bp = ((List<Map<String, Object>>) out.get("backpacks")).get(0);
        assertEquals(false, bp.get("opened"));
        assertEquals(List.of(), bp.get("stacks"));
        assertEquals(true, out.get("untrusted")); // echoed player name
    }

    @Test
    void noBackpackIsNotAvailable() {
        assertThrows(ToolNotAvailableException.class, () -> call(Map.of("player", "Steve")));
    }

    @Test
    @SuppressWarnings("unchecked")
    void pagesAcrossBackpacksInStableOrder() {
        var stacks = java.util.stream.IntStream.range(0, 20)
                .mapToObj(i -> new ContainerReader.StackView(i, "minecraft:gold_ingot", 1, 0, null)).toList();
        var inventory = new BackpackReader.Backpack("inventory", 4, "sophisticatedbackpacks:backpack", true, 27,
                stacks, List.of(), false, null);
        var curio = new BackpackReader.Backpack("curios:back", 0, "sophisticatedbackpacks:backpack", true, 27,
                stacks, List.of(), true, null);
        result = List.of(curio, inventory);
        var first = call(Map.of("player", "Steve"));
        assertEquals(40, first.get("total"));
        assertEquals(true, first.get("has_more"));
        assertEquals("slot_cap", first.get("truncated_reason"));
        var firstBags = (List<Map<String, Object>>) first.get("backpacks");
        assertEquals("inventory", firstBags.get(0).get("location"));
        assertEquals(20, ((List<?>) firstBags.get(0).get("stacks")).size());
        assertEquals(5, ((List<?>) firstBags.get(1).get("stacks")).size());

        var second = call(Map.of("player", "Steve", "offset", 25));
        assertEquals(25, second.get("offset"));
        assertEquals(false, second.get("has_more"));
        var secondBags = (List<Map<String, Object>>) second.get("backpacks");
        assertEquals(List.of(), secondBags.get(0).get("stacks"));
        var secondStacks = (List<Map<String, Object>>) secondBags.get(1).get("stacks");
        assertEquals(15, secondStacks.size());
        assertEquals(5, secondStacks.get(0).get("slot"));
    }

    @Test
    void argumentErrors() {
        assertThrows(ToolArgException.class, () -> call(Map.of()));
        assertThrows(ToolArgException.class, () -> call(Map.of("player", "Steve", "slot", 1000)));
        assertThrows(ToolArgException.class, () -> call(Map.of("player", "a_name_that_is_too_long")));
    }
}
