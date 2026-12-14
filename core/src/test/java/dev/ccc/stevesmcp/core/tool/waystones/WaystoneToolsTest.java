package dev.ccc.stevesmcp.core.tool.waystones;

import static org.junit.jupiter.api.Assertions.*;

import dev.ccc.stevesmcp.core.port.Capability;
import dev.ccc.stevesmcp.core.port.waystones.WaystoneReader;
import dev.ccc.stevesmcp.core.port.waystones.WaystoneReader.Waystone;
import dev.ccc.stevesmcp.core.tool.BlockPosition;
import dev.ccc.stevesmcp.core.tool.ToolArgException;
import dev.ccc.stevesmcp.core.tool.ToolArgs;
import dev.ccc.stevesmcp.core.tool.ToolNotAvailableException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class WaystoneToolsTest {
    static final String OW = "minecraft:overworld";
    static final String NETHER = "minecraft:the_nether";

    static final class Fake implements WaystoneReader {
        List<Waystone> list = new ArrayList<>();
        boolean truncated;
        BlockPosition player = new BlockPosition(OW, 0, 64, 0);

        public BlockPosition playerPosition(String name) {
            if (!"Steve".equals(name)) throw new ToolNotAvailableException("Player is not online; check list_players");
            return player;
        }

        public Snapshot waystones() { return new Snapshot(list, truncated); }
    }

    static Waystone ws(String id, String name, String type, String dim, int x, int z, boolean global, String owner) {
        return new Waystone(id, name, type, dim, x, 64, z, global, owner);
    }

    final Fake fake = new Fake();
    final WaystoneTools tools = new WaystoneTools(fake);

    Map<String, Object> list(Object... kv) {
        return tools.call("list_waystones", ToolArgs.of(args(kv), WaystoneTools.LIST));
    }

    Map<String, Object> nearest(Object... kv) {
        return tools.call("nearest_waystone", ToolArgs.of(args(kv), WaystoneTools.NEAREST));
    }

    static Map<String, Object> args(Object... kv) {
        Map<String, Object> m = new HashMap<>();
        for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
        return m;
    }

    @SuppressWarnings("unchecked")
    static List<Map<String, Object>> rows(Map<String, Object> out, String key) {
        return (List<Map<String, Object>>) out.get(key);
    }

    void scene() {
        fake.list.add(ws("b", "Home Base", "waystones:waystone", OW, 100, 0, false, null));
        fake.list.add(ws("a", "spawn", "waystones:waystone", OW, 10, 0, true, "Alex"));
        fake.list.add(ws("c", "Nether Hub", "waystones:red_sharestone", NETHER, 5, 5, true, null));
        fake.list.add(ws("d", "far\nfarm", "waystones:warp_plate", OW, 3000, 0, false, null));
    }

    @Test
    void capabilityAndNames() {
        assertEquals(Capability.WAYSTONES, tools.capability());
        assertEquals(List.of("list_waystones", "nearest_waystone"), tools.tools().stream().map(t -> t.name()).toList());
        tools.tools().forEach(t -> assertEquals(Capability.WAYSTONES, t.capability()));
    }

    @Test
    void listWithoutCentreSortsByDimensionThenName() {
        scene();
        var out = list();
        assertEquals(4, out.get("total"));
        assertEquals(List.of("far farm", "Home Base", "spawn", "Nether Hub"),
                rows(out, "items").stream().map(r -> r.get("name")).toList());
        assertEquals(true, out.get("untrusted"));
        assertFalse(out.containsKey("center"));
        assertFalse(rows(out, "items").get(0).containsKey("distance"));
    }

    @Test
    void rowFields() {
        scene();
        var spawn = rows(list("search", "SPAWN"), "items").get(0);
        assertEquals("spawn", spawn.get("name"));
        assertEquals("waystone", spawn.get("type"));
        assertEquals("waystones:waystone", spawn.get("type_id"));
        assertEquals(OW, spawn.get("dimension"));
        assertEquals(10, spawn.get("x"));
        assertEquals(64, spawn.get("y"));
        assertEquals(true, spawn.get("global"));
        assertEquals("Alex", spawn.get("owner"));
        assertEquals("a", spawn.get("id"));
        var hub = rows(list("search", "hub"), "items").get(0);
        assertEquals("sharestone", hub.get("type"));
        assertFalse(hub.containsKey("owner"));
    }

    @Test
    void ownerOnlyKeptForGlobalWaystones() {
        assertNull(ws("x", "n", "waystones:waystone", OW, 0, 0, false, "Bob").owner());
        assertEquals("Bob", ws("x", "n", "waystones:waystone", OW, 0, 0, true, "Bob").owner());
    }

    @Test
    void dimensionFilterAndSearch() {
        scene();
        assertEquals(1, list("dimension", "the_nether").get("total"));
        assertEquals(1, list("search", "home").get("total"));
        assertEquals(0, list("search", "nothing").get("total"));
    }

    @Test
    void playerCentreSortsByDistanceInPlayersDimension() {
        scene();
        var out = list("player", "Steve", "radius", 200);
        assertEquals(List.of("a", "b"), rows(out, "items").stream().map(r -> r.get("id")).toList());
        assertEquals(10.0, rows(out, "items").get(0).get("distance"));
        assertEquals(200, out.get("radius"));
        @SuppressWarnings("unchecked") var c = (Map<String, Object>) out.get("center");
        assertEquals("Steve", c.get("player"));
        assertEquals(3, list("player", "Steve").get("total"));
    }

    @Test
    void xyzCentreUsesGivenDimension() {
        scene();
        var out = list("x", 0, "y", 64, "z", 0, "dimension", NETHER);
        assertEquals(1, out.get("total"));
        assertEquals("c", rows(out, "items").get(0).get("id"));
    }

    @Test
    void pagingIsStableOnTies() {
        for (int i = 0; i < 30; i++) fake.list.add(ws(String.format("id%02d", 29 - i), "", "waystones:waystone", OW, 5, 0, false, null));
        var first = list("player", "Steve");
        assertEquals(30, first.get("total"));
        assertEquals(25, rows(first, "items").size());
        assertEquals(true, first.get("has_more"));
        assertEquals("id00", rows(first, "items").get(0).get("id"));
        var second = list("player", "Steve", "offset", 25);
        assertEquals(5, rows(second, "items").size());
        assertEquals(false, second.get("has_more"));
        assertEquals(false, first.get("untrusted"));
    }

    @Test
    void truncatedSnapshotIsReported() {
        scene();
        fake.truncated = true;
        assertEquals("cap", list().get("truncated_reason"));
        assertEquals(true, nearest("player", "Steve").get("truncated"));
        fake.truncated = false;
        assertFalse(list().containsKey("truncated"));
    }

    @Test
    void nearestReturnsClosestInDimension() {
        scene();
        var out = nearest("player", "Steve", "count", 2);
        assertEquals(List.of("a", "b"), rows(out, "waystones").stream().map(r -> r.get("id")).toList());
        assertEquals(3, out.get("in_dimension"));
        assertEquals(true, out.get("untrusted"));
        assertEquals(3, rows(nearest("x", 0, "y", 64, "z", 0), "waystones").size());
    }

    @Test
    void nearestInEmptyDimensionSaysWhereToLook() {
        scene();
        var out = nearest("x", 0, "y", 64, "z", 0, "dimension", "minecraft:the_end");
        assertTrue(rows(out, "waystones").isEmpty());
        assertEquals(0, out.get("in_dimension"));
        assertTrue(((String) out.get("note")).contains("list_waystones"));
        assertEquals(false, out.get("untrusted"));
    }

    @Test
    void argumentErrors() {
        assertThrows(ToolArgException.class, () -> nearest());
        assertThrows(ToolArgException.class, () -> nearest("x", 1, "y", 2));
        assertThrows(ToolArgException.class, () -> nearest("player", "Steve", "x", 1, "y", 2, "z", 3));
        assertThrows(ToolArgException.class, () -> nearest("player", "Steve", "dimension", NETHER));
        assertThrows(ToolArgException.class, () -> nearest("player", "bad name!"));
        assertThrows(ToolArgException.class, () -> nearest("player", "Steve", "count", 11));
        assertThrows(ToolArgException.class, () -> list("radius", 10));
        assertThrows(ToolArgException.class, () -> list("limit", 201));
        assertThrows(ToolArgException.class, () -> list("bogus", 1));
        assertThrows(ToolNotAvailableException.class, () -> nearest("player", "Nobody"));
    }
}
