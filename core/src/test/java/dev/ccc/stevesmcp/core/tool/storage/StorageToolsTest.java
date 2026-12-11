package dev.ccc.stevesmcp.core.tool.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.ccc.stevesmcp.core.port.storage.StorageSearchReader;
import dev.ccc.stevesmcp.core.port.storage.StorageSearchReader.ContainerHit;
import dev.ccc.stevesmcp.core.port.storage.StorageSearchReader.Link;
import dev.ccc.stevesmcp.core.port.storage.StorageSearchReader.Query;
import dev.ccc.stevesmcp.core.port.storage.StorageSearchReader.Scan;
import dev.ccc.stevesmcp.core.port.storage.StorageSearchReader.SystemHit;
import dev.ccc.stevesmcp.core.tool.BlockPosition;
import dev.ccc.stevesmcp.core.tool.ToolArgException;
import dev.ccc.stevesmcp.core.tool.ToolArgs;
import dev.ccc.stevesmcp.core.tool.ToolDescriptor;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class StorageToolsTest {

    private static final class Fake implements StorageSearchReader {
        Scan scan = new Scan(true, List.of(), List.of(), List.of(), List.of(), 1, 0, 0, null, 0, 0, false);
        BlockPosition center;
        int radius;
        Query query;
        String kind;

        public BlockPosition playerPosition(String player) { return new BlockPosition("minecraft:the_nether", 7, 8, 9); }

        public Scan scan(BlockPosition c, int r, Query q, String k) {
            center = c; radius = r; query = q; kind = k;
            return scan;
        }
    }

    private final Fake fake = new Fake();
    private final StorageTools tools = new StorageTools(fake);

    private Map<String, Object> call(ToolDescriptor tool, Map<String, Object> args) {
        return tools.call(tool.name(), ToolArgs.of(args, tool));
    }

    private static Map<String, Object> args(Object... kv) {
        Map<String, Object> m = new HashMap<>();
        for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
        return m;
    }

    private static final Map<String, Object> AT = args("x", 1, "y", 2, "z", 3);

    private static Map<String, Object> at(Object... kv) {
        var m = new HashMap<>(AT);
        m.putAll(args(kv));
        return m;
    }

    @Test
    void bothToolsAreInTheGroup() {
        assertEquals(List.of("list_networks", "find_item_everywhere"),
                tools.tools().stream().map(ToolDescriptor::name).toList());
    }

    @Test
    void argumentErrors() {
        var find = StorageTools.FIND;
        assertThrows(ToolArgException.class, () -> call(find, at()), "neither item nor tag");
        assertThrows(ToolArgException.class, () -> call(find, at("item", "minecraft:dirt", "tag", "c:dirt")));
        assertThrows(ToolArgException.class, () -> call(find, args("item", "minecraft:dirt")), "no centre");
        assertThrows(ToolArgException.class, () -> call(find, at("player", "Steve", "item", "minecraft:dirt")));
        assertThrows(ToolArgException.class, () -> call(find, at("item", "minecraft:dirt", "radius", 0)));
        assertThrows(ToolArgException.class, () -> call(find, at("item", "minecraft:dirt", "radius", 65)));
        assertThrows(ToolArgException.class, () -> call(find, at("item", "minecraft:dirt", "sort", "size")));
        assertThrows(ToolArgException.class, () -> call(find, at("item", "minecraft:dirt", "limit", 101)));
        assertThrows(ToolArgException.class, () -> call(find, at("item", "minecraft:dirt", "bogus", 1)));
        assertThrows(ToolArgException.class, () -> call(StorageTools.LIST, at("kind", "nope")));
        assertThrows(ToolArgException.class, () -> call(StorageTools.LIST, args("player", "bad name!")));
    }

    @Test
    void playerResolvesTheCentreAndDefaultsApply() {
        Map<String, Object> out = call(StorageTools.FIND, args("player", "Steve", "item", "minecraft:dirt"));
        assertEquals("minecraft:the_nether", fake.center.dimension());
        assertEquals(32, fake.radius);
        assertEquals("minecraft:dirt", fake.query.item());
        @SuppressWarnings("unchecked") Map<String, Object> centre = (Map<String, Object>) out.get("center");
        assertEquals("Steve", centre.get("player"));
        assertEquals(64, call(StorageTools.LIST, at("radius", 64)).get("radius"));
        assertEquals(64, fake.radius);
    }

    @Test
    void unloadedCentreIsReportedNotAnError() {
        fake.scan = new Scan(false, List.of(), List.of(), List.of(), List.of(), 0, 0, 0, null, 0, 0, false);
        assertEquals(false, call(StorageTools.LIST, at()).get("loaded"));
    }

    private static SystemHit sys(String id, String kind, long count, double distance, String frequency) {
        return new SystemHit(id, kind, new BlockPosition("minecraft:overworld", 1, 1, 1), distance, 3, count, 1,
                false, null, true, Map.of(), frequency);
    }

    private static ContainerHit chest(int x, long count, double distance) {
        return new ContainerHit(new BlockPosition("minecraft:overworld", x, 64, 0), "minecraft:chest", count, distance);
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> rows(Map<String, Object> out, String key) {
        return (List<Map<String, Object>>) out.get(key);
    }

    @Test
    void searchAnswerHasSourcesViaAndTotals() {
        fake.scan = new Scan(true, List.of(sys("ae2#1", "ae2", 140, 3, null)), List.of(chest(1, 40, 2), chest(2, 7, 1)),
                List.of(new Link("ae2#1", "storage_bus", new BlockPosition("minecraft:overworld", 1, 64, 0), null, true)),
                List.of("rs"), 4, 1, 10, null, 2, 0, false);
        Map<String, Object> out = call(StorageTools.FIND, at("item", "minecraft:diamond"));
        assertEquals(147L, out.get("total"));
        assertEquals(List.of("rs"), out.get("sources_unavailable"));
        assertEquals("ae2", rows(out, "sources").get(0).get("source"));
        assertEquals("containers", rows(out, "sources").get(1).get("source"));
        var first = rows(out, "locations").get(0);
        assertEquals("ae2#1", first.get("via"));
        assertEquals(false, out.get("approximate"));
        assertNull(out.get("untrusted"));
    }

    @Test
    void overlapAndUncertainMakeTheAnswerApproximate() {
        var pos = new BlockPosition("minecraft:overworld", 1, 64, 0);
        fake.scan = new Scan(true, List.of(sys("ae2#1", "ae2", 100, 1, null), sys("controller#1", "controller", 80, 2, null)),
                List.of(chest(1, 64, 1)), List.of(new Link("ae2#1", "storage_bus", pos, null, true),
                new Link("controller#1", "controller", pos, null, true)), List.of(), 1, 0, 1, null, 0, 0, false);
        Map<String, Object> out = call(StorageTools.FIND, at("item", "minecraft:diamond"));
        assertEquals(116L, out.get("total"));
        assertEquals(true, out.get("approximate"));
        assertEquals(1, rows(out, "overlaps").size());
    }

    @Test
    void unavailableSystemGoesToNotCounted() {
        var down = new SystemHit("ae2#1", "ae2", new BlockPosition("minecraft:overworld", 1, 1, 1), 1, 1, 0, 0, false,
                "not powered", false, Map.of(), null);
        fake.scan = new Scan(true, List.of(down), List.of(chest(1, 5, 1)), List.of(), List.of(), 1, 0, 1, null, 0, 0, false);
        Map<String, Object> out = call(StorageTools.FIND, at("item", "minecraft:diamond"));
        assertEquals(5L, out.get("total"));
        assertEquals("offline", rows(out, "not_counted").get(0).get("reason"));
    }

    @Test
    void locationsAreSortedPagedAndFlagged() {
        var chests = new ArrayList<ContainerHit>();
        for (int i = 1; i <= 5; i++) chests.add(chest(i, i * 10, 10 - i));
        fake.scan = new Scan(true, List.of(), chests, List.of(), List.of(), 1, 0, 5, null, 0, 0, false);
        var byCount = call(StorageTools.FIND, at("item", "minecraft:dirt", "limit", 2));
        assertEquals(50L, rows(byCount, "locations").get(0).get("count"));
        assertEquals(true, byCount.get("has_more"));
        assertEquals(5, byCount.get("locations_total"));
        var byDistance = call(StorageTools.FIND, at("item", "minecraft:dirt", "sort", "distance", "limit", 2));
        assertEquals(50L, rows(byDistance, "locations").get(0).get("count"));
        assertEquals(40L, rows(byDistance, "locations").get(1).get("count"));
        assertFalse((Boolean) call(StorageTools.FIND, at("item", "minecraft:dirt")).get("has_more"));
    }

    @Test
    void qioFrequencyIsCleanedAndMarksTheAnswerUntrusted() {
        fake.scan = new Scan(true, List.of(sys("qio#1", "qio", 50, 1, "Main\u0007 evil")), List.of(), List.of(), List.of(),
                1, 0, 1, null, 0, 0, false);
        var find = call(StorageTools.FIND, at("item", "minecraft:dirt"));
        assertEquals(true, find.get("untrusted"));
        assertFalse(((String) rows(find, "sources").get(0).get("frequency")).contains("\u0007"));
        assertEquals(true, call(StorageTools.LIST, at()).get("untrusted"));
    }

    @Test
    void listNetworksReportsContainedAndKindFilter() {
        fake.scan = new Scan(true, List.of(sys("ae2#1", "ae2", 0, 1, null), sys("ae2#2", "ae2", 0, 2, null)), List.of(),
                List.of(new Link("ae2#1", "storage_bus", null, "ae2#2", true)), List.of(), 1, 0, 1, null, 0, 0, false);
        var out = call(StorageTools.LIST, at("kind", "ae2", "limit", 1));
        assertEquals("ae2", fake.kind);
        assertEquals(2, out.get("total"));
        assertEquals(true, out.get("has_more"));
        assertEquals(1, rows(out, "networks").size());
        assertEquals("ae2#2", rows(out, "contained").get(0).get("id"));
        assertTrue(rows(out, "networks").get(0).containsKey("storage_links"));
    }
}
