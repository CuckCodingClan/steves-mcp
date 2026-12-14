package dev.ccc.stevesmcp.core.tool.flux;

import static dev.ccc.stevesmcp.core.tool.flux.FakeFluxReader.args;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.ccc.stevesmcp.core.port.Capability;
import dev.ccc.stevesmcp.core.tool.ToolArgException;
import dev.ccc.stevesmcp.core.tool.ToolNotAvailableException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class FluxToolsTest {

    private final FakeFluxReader fake = new FakeFluxReader();
    private final FluxTools tools = new FluxTools(fake);

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> rows(Map<String, Object> out, String key) {
        return (List<Map<String, Object>>) out.get(key);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> map(Object o) {
        return (Map<String, Object>) o;
    }

    private Map<String, Object> list(Object... kv) {
        return tools.call("flux_list_networks", args(FluxTools.LIST_NETWORKS, kv));
    }

    private Map<String, Object> info(Object... kv) {
        return tools.call("flux_network_info", args(FluxTools.NETWORK_INFO, kv));
    }

    @Test
    void groupDeclaresTwoFluxTools() {
        assertEquals(Capability.FLUX, tools.capability());
        assertEquals(List.of("flux_list_networks", "flux_network_info"),
                tools.tools().stream().map(t -> t.name()).toList());
        tools.tools().forEach(t -> assertEquals(Capability.FLUX, t.capability()));
    }

    @Test
    void listIsSortedByIdPagedAndUntrusted() {
        Map<String, Object> out = list();
        assertEquals(3, out.get("total"));
        assertEquals(Boolean.TRUE, out.get("untrusted"));
        assertEquals("FE", out.get("unit"));
        assertEquals(List.of(7, 12, 30), rows(out, "items").stream().map(r -> r.get("id")).toList());
        Map<String, Object> page = list("offset", 1, "limit", 1);
        assertEquals(1, rows(page, "items").size());
        assertEquals(12, rows(page, "items").get(0).get("id"));
        assertEquals(Boolean.TRUE, page.get("has_more"));
    }

    @Test
    void listRowHasEnergyAndNoSecrets() {
        Map<String, Object> row = rows(list(), "items").get(2);
        assertEquals("Base  Power", row.get("name"));
        assertEquals("#2A7FFF", row.get("color"));
        assertEquals("Alice", map(row.get("owner")).get("name"));
        assertEquals("encrypted", row.get("security"));
        assertEquals(2, row.get("member_count"));
        assertEquals(5, row.get("connections"));
        assertEquals(1_000_000L, row.get("stored_fe"));
        assertEquals(4_000_000L, row.get("capacity_fe"));
        assertEquals(800L, row.get("buffer_fe"));
        assertEquals(512L, row.get("input_fe_per_tick"));
        assertEquals(256L, row.get("output_fe_per_tick"));
        assertEquals(2, map(row.get("loaded_by_type")).get("plug"));
        assertFalse(row.containsKey("password"));
        assertFalse(row.containsKey("members"));
        assertFalse(row.containsKey("counts_truncated"));
    }

    @Test
    void listSearchMatchesNameOrOwner() {
        assertEquals(2, list("search", "MINE").get("total"));
        assertEquals(1, list("search", "carol").get("total"));
        assertEquals(0, list("search", "nothing").get("total"));
    }

    @Test
    void infoByIdSortsConnectionsByTypeThenPosition() {
        Map<String, Object> out = info("network_id", 30);
        assertEquals(30, out.get("id"));
        assertEquals(Boolean.TRUE, out.get("untrusted"));
        assertEquals(5, out.get("total"));
        List<Map<String, Object>> c = rows(out, "connection_rows");
        assertEquals(List.of("plug", "plug", "point", "storage", "controller"),
                c.stream().map(r -> r.get("type")).toList());
        assertEquals(2, c.get(0).get("x"));
        assertEquals("Solar Array", c.get(0).get("name"));
        assertEquals(FluxTools.CONNECTION_CAP, fake.lastCap);
    }

    @Test
    void connectionRowFields() {
        List<Map<String, Object>> c = rows(info("network_id", 30), "connection_rows");
        Map<String, Object> plug = c.get(1);
        assertEquals(10, plug.get("x"));
        assertEquals(0, plug.get("chunk_x"));
        assertEquals(-1, plug.get("chunk_z"));
        assertEquals(Boolean.TRUE, plug.get("chunk_loaded"));
        assertEquals("fluxnetworks:flux_plug", plug.get("block"));
        assertEquals(5, plug.get("priority"));
        assertEquals(1000L, plug.get("limit_fe_per_tick"));
        assertEquals(128L, plug.get("transfer_last_tick_fe"));
        assertEquals(200L, plug.get("buffer_fe"));
        Map<String, Object> point = c.get(2);
        assertEquals(Boolean.FALSE, point.get("chunk_loaded"));
        assertFalse(point.containsKey("block"));
        assertNull(point.get("limit_fe_per_tick"));
        assertEquals(Boolean.TRUE, point.get("limit_disabled"));
        assertEquals("minecraft:the_nether", point.get("dimension"));
        Map<String, Object> storage = c.get(3);
        assertEquals(1_000_000L, storage.get("stored_fe"));
        assertEquals(4_000_000L, storage.get("capacity_fe"));
        assertFalse(storage.containsKey("buffer_fe"));
    }

    @Test
    void infoTypeFilterAndPaging() {
        Map<String, Object> out = info("network_id", 30, "type", "plug", "limit", 1);
        assertEquals(2, out.get("total"));
        assertEquals(1, rows(out, "connection_rows").size());
        assertEquals(Boolean.TRUE, out.get("has_more"));
    }

    @Test
    void infoByPositionFindsTheNetwork() {
        Map<String, Object> out = info("x", 10, "y", 64, "z", -3);
        assertEquals(30, out.get("id"));
    }

    @Test
    void infoPositionStatuses() {
        Map<String, Object> out = info("x", 9000, "y", 64, "z", 9000);
        assertEquals(Boolean.FALSE, out.get("loaded"));
        var notFlux = assertThrows(ToolNotAvailableException.class, () -> info("x", 0, "y", 64, "z", 0));
        assertTrue(notFlux.getMessage().contains("flux_list_networks"));
        assertThrows(ToolNotAvailableException.class, () -> info("x", 1, "y", 64, "z", 1));
    }

    @Test
    void infoByNameIgnoresCaseAndReportsAmbiguity() {
        assertEquals(30, info("network", "base\u0007 power").get("id"));
        var e = assertThrows(ToolNotAvailableException.class, () -> info("network", "mine"));
        assertTrue(e.getMessage().contains("[7, 12]"), e.getMessage());
        assertThrows(ToolNotAvailableException.class, () -> info("network", "none"));
    }

    @Test
    void infoReportsCutConnectionList() {
        Map<String, Object> out = info("network_id", 7);
        assertEquals(Boolean.TRUE, out.get("truncated"));
        assertTrue(out.get("truncated_reason").toString().contains(String.valueOf(FluxTools.CONNECTION_CAP)));
        assertFalse(info("network_id", 30).containsKey("truncated"));
    }

    @Test
    void infoArgumentErrors() {
        assertThrows(ToolArgException.class, () -> info());
        assertThrows(ToolArgException.class, () -> info("network_id", 30, "network", "Mine"));
        assertThrows(ToolArgException.class, () -> info("network_id", 30, "x", 1, "y", 2, "z", 3));
        assertThrows(ToolArgException.class, () -> info("x", 1, "z", 3));
        assertThrows(ToolArgException.class, () -> info("network_id", 30, "dimension", "minecraft:the_nether"));
        assertThrows(ToolArgException.class, () -> info("network_id", 30, "type", "cable"));
        assertThrows(ToolArgException.class, () -> info("network_id", 30, "bogus", 1));
        assertThrows(ToolNotAvailableException.class, () -> info("network_id", 99));
    }
}
