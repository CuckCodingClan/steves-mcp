package dev.ccc.stevesmcp.core.tool.colonies;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.ccc.stevesmcp.core.port.colonies.ColonyReader.*;
import dev.ccc.stevesmcp.core.tool.ToolArgException;
import dev.ccc.stevesmcp.core.tool.ToolArgs;
import dev.ccc.stevesmcp.core.tool.ToolNotAvailableException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ColonyNeedsTest {

    private FakeColonyReader reader;
    private ColoniesTools tools;

    @BeforeEach
    void setUp() {
        reader = new FakeColonyReader();
        tools = new ColoniesTools(reader);
    }

    private Map<String, Object> call(Object... kv) {
        Map<String, Object> raw = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            raw.put((String) kv[i], kv[i + 1]);
        }
        return tools.call("colony_needs", ToolArgs.of(raw, ColonyNeeds.COLONY_NEEDS));
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> needs(Map<String, Object> answer) {
        return (List<Map<String, Object>>) answer.get("needs");
    }

    @Test
    void builderShortfallsFirstThenRequestsThenCitizens() {
        Map<String, Object> a = call("colony", 7);
        assertEquals(7, a.get("id"));
        assertEquals("New Haven", a.get("name"));
        assertEquals(true, a.get("untrusted"));
        List<Map<String, Object>> rows = needs(a);
        assertEquals(List.of("builder_resource", "builder_resource", "request", "citizens", "citizens", "citizens"),
                rows.stream().map(r -> r.get("type")).toList());
        assertEquals(Map.of("type", "builder_resource", "item", "minecraft:stone", "kind", "item", "count", 70L,
                "work_orders", List.of(1)), rows.get(0));
        assertEquals(50L, rows.get(1).get("count"));
        assertEquals(Map.of("type", "request", "item", "minecraft:cobblestone", "kind", "item", "count", 128L),
                rows.get(2));
        // Citizen problems in fixed importance order; zero counts are left out.
        assertEquals(List.of("sick", "hungry", "idle"), rows.subList(3, 6).stream().map(r -> r.get("problem")).toList());
        assertEquals(1, rows.get(3).get("count"));
        assertEquals("colony_citizens status_filter=sick", rows.get(3).get("next"));
        assertEquals(2, a.get("builder_items_total"));
        assertEquals(1, a.get("requested_items_total"));
        assertEquals(2, a.get("work_orders"));
        assertEquals(0, a.get("work_orders_unreadable"));
        assertFalse(a.containsKey("truncated"));
    }

    @Test
    void ownerAndPlayerSelectTheColony() {
        assertEquals(7, call("owner", "steve").get("id"));
        reader.online.put("Alex", new ColonyKey(7, "minecraft:overworld"));
        reader.online.put("Bob", null);
        assertEquals(7, call("player", "Alex").get("id"));
        ToolNotAvailableException outside = assertThrows(ToolNotAvailableException.class, () -> call("player", "Bob"));
        assertTrue(outside.getMessage().contains("not standing in a colony"));
        assertTrue(assertThrows(ToolNotAvailableException.class, () -> call("player", "Carl"))
                .getMessage().contains("not online"));
        assertTrue(assertThrows(ToolNotAvailableException.class, () -> call("owner", "Nobody"))
                .getMessage().contains("colony_list"));
        reader.steveOwnsTwo = true;
        ToolNotAvailableException two = assertThrows(ToolNotAvailableException.class, () -> call("owner", "Steve"));
        assertTrue(two.getMessage().contains("11 (minecraft:the_end)"), two.getMessage());
    }

    @Test
    void exactlyOneSelectorAndValidNames() {
        assertThrows(ToolArgException.class, () -> call());
        assertThrows(ToolArgException.class, () -> call("colony", 7, "owner", "Steve"));
        assertThrows(ToolArgException.class, () -> call("owner", "not a name"));
        assertThrows(ToolArgException.class, () -> call("owner", "Steve", "dimension", "minecraft:overworld"));
        assertEquals(7, call("colony", 7, "dimension", "minecraft:overworld").get("id"));
        assertTrue(assertThrows(ToolNotAvailableException.class, () -> call("colony", 99))
                .getMessage().contains("colony_list"));
    }

    @Test
    void builderItemsAreSummedOncePerHutAndCapped() {
        List<ResourceNeed> many = new ArrayList<>();
        for (int i = 0; i < 25; i++) {
            many.add(new ResourceNeed("test:item_" + (100 + i), 10 + i, 0, 0, "DONT_HAVE"));
        }
        many.add(new ResourceNeed("minecraft:cobblestone", 5, 0, 0, "DONT_HAVE"));
        Pos hut = new Pos(1, 70, 1);
        reader.orders = List.of(
                new WorkOrderInfo(4, 3, "BUILD", "A", new Pos(5, 70, 5), 0, 1, true, hut, "Cit 0", "BUILDING", many, null),
                // Same builder hut: its list is the same and must not be counted twice.
                new WorkOrderInfo(5, 2, "BUILD", "B", new Pos(6, 70, 6), 0, 1, true, hut, "Cit 0", null, many, null),
                new WorkOrderInfo(6, 1, "UPGRADE", "C", new Pos(7, 70, 7), 1, 2, true, new Pos(2, 70, 2), "Cit 2",
                        null, null, "builder resources could not be read"));
        Map<String, Object> a = call("colony", 7);
        List<Map<String, Object>> builder = needs(a).stream().filter(r -> r.get("type").equals("builder_resource")).toList();
        assertEquals(ColonyNeeds.MAX_BUILDER_ITEMS, builder.size());
        assertEquals(34L, builder.getFirst().get("count"));
        assertEquals(List.of(4), builder.getFirst().get("work_orders"));
        assertEquals(26, a.get("builder_items_total"));
        assertEquals(1, a.get("work_orders_unreadable"));
        assertEquals("builder_item_limit", a.get("truncated_reason"));
    }

    @Test
    void requestOverlappingABuilderItemIsMarkedAndCutsAreReported() {
        reader.orders = List.of(new WorkOrderInfo(1, 3, "BUILD", "Home", new Pos(5, 70, 5), 0, 1, true,
                new Pos(1, 70, 1), "Cit 0", "BUILDING",
                List.of(new ResourceNeed("minecraft:cobblestone", 64, 0, 0, "DONT_HAVE")), null));
        reader.requestCut = "request_scan_limit";
        Map<String, Object> a = call("colony", 7);
        Map<String, Object> request = needs(a).stream().filter(r -> r.get("type").equals("request")).findFirst().orElseThrow();
        assertEquals(true, request.get("also_builder_resource"));
        assertEquals(true, a.get("truncated"));
        assertEquals("request_scan_limit", a.get("truncated_reason"));
    }
}
