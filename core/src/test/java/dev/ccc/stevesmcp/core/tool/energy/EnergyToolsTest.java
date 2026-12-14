package dev.ccc.stevesmcp.core.tool.energy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.ccc.stevesmcp.core.port.Capability;
import dev.ccc.stevesmcp.core.port.energy.EnergyReader;
import dev.ccc.stevesmcp.core.port.energy.EnergyReader.Entry;
import dev.ccc.stevesmcp.core.port.energy.EnergyReader.Flux;
import dev.ccc.stevesmcp.core.port.energy.EnergyReader.Scan;
import dev.ccc.stevesmcp.core.tool.BlockPosition;
import dev.ccc.stevesmcp.core.tool.ToolArgException;
import dev.ccc.stevesmcp.core.tool.ToolArgs;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class EnergyToolsTest {
    private static final class Fake implements EnergyReader {
        Scan scan = scanOf(List.of(), List.of(), null);
        BlockPosition center;
        int radius;

        public BlockPosition playerPosition(String player) { return new BlockPosition("minecraft:the_nether", 7, 8, 9); }

        public Scan scan(BlockPosition c, int r) { center = c; radius = r; return scan; }
    }

    private static Scan scanOf(List<Entry> entries, List<Flux> flux, String cut) {
        return new Scan(true, entries, flux, List.of(), 2, 1, 5, cut, 3);
    }

    private static Entry entry(String block, int x, long stored, long cap, boolean out, boolean in) {
        return new Entry(new BlockPosition("minecraft:overworld", x, 2, 3), block, x, "fe", stored, cap, out, in, false, 1);
    }

    private final Fake fake = new Fake();
    private final EnergyTools tools = new EnergyTools(fake);

    private Map<String, Object> call(Map<String, Object> raw) {
        return tools.call("energy_overview", ToolArgs.of(raw, EnergyTools.OVERVIEW));
    }

    private static Map<String, Object> at(Object... kv) {
        Map<String, Object> m = new HashMap<>(Map.of("x", 1, "y", 2, "z", 3));
        for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
        return m;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> map(Object o) { return (Map<String, Object>) o; }

    @Test
    void capabilityAndName() {
        assertEquals(Capability.ENERGY, tools.capability());
        assertEquals("energy_overview", tools.tools().get(0).name());
        assertEquals(Capability.ENERGY, tools.tools().get(0).capability());
    }

    @Test
    void argumentErrors() {
        assertThrows(ToolArgException.class, () -> call(Map.of()));
        assertThrows(ToolArgException.class, () -> call(at("radius", 65)));
        assertThrows(ToolArgException.class, () -> call(at("radius", 0)));
        assertThrows(ToolArgException.class, () -> call(at("limit", 51)));
        assertThrows(ToolArgException.class, () -> call(at("player", "Steve")));
        assertThrows(ToolArgException.class, () -> call(Map.of("player", "bad name!")));
        assertThrows(ToolArgException.class, () -> call(at("bogus", 1)));
    }

    @Test
    void playerResolvesCentreAndDefaultsApply() {
        var out = call(Map.of("player", "Steve"));
        assertEquals("minecraft:the_nether", fake.center.dimension());
        assertEquals(32, fake.radius);
        assertEquals("Steve", map(out.get("center")).get("player"));
        call(at("radius", 64));
        assertEquals(64, fake.radius);
    }

    @Test
    void unloadedCentreIsNotAnError() {
        fake.scan = new Scan(false, List.of(), List.of(), List.of(), 0, 0, 0, null, 0);
        assertEquals(false, call(at()).get("loaded"));
    }

    @Test
    void totalsGroupsAndTopStorages() {
        var entries = new ArrayList<Entry>();
        entries.add(entry("mekanism:basic_energy_cube", 1, 100, 2_000_000, true, true));
        entries.add(entry("thermal:dynamo", 2, 50, 10_000, true, false));
        entries.add(entry("minecraft:furnace_like", 3, 10, 1000, false, true));
        entries.add(entry("mod:big_thing", 4, 7, 5_000_000, true, true));
        fake.scan = scanOf(entries, List.of(), null);
        var out = call(at());
        assertEquals(167L, map(out.get("totals")).get("stored_fe"));
        assertEquals(7_011_000L, map(out.get("totals")).get("capacity_fe"));
        var groups = map(out.get("groups"));
        assertEquals(2L, map(groups.get("storage")).get("count"));
        assertEquals(1L, map(groups.get("generators")).get("count"));
        assertEquals(1L, map(groups.get("machines")).get("count"));
        var top = (List<?>) out.get("top_storages");
        assertEquals("mekanism:basic_energy_cube", map(top.get(0)).get("block"));
        assertEquals(2, top.size());
    }

    @Test
    void topStoragesAreLimitedAndStable() {
        var entries = new ArrayList<Entry>();
        for (int i = 0; i < 15; i++) entries.add(entry("mod:battery", 15 - i, 5, 100, true, true));
        fake.scan = scanOf(entries, List.of(), null);
        var out = call(at("limit", 10));
        var top = (List<?>) out.get("top_storages");
        assertEquals(10, top.size());
        assertEquals(1, map(top.get(0)).get("x"));
        assertEquals(15, out.get("top_storages_total"));
    }

    @Test
    void fluxBlocksAreNotCountedAndPointToFluxTools() {
        var p = new BlockPosition("minecraft:overworld", 1, 2, 3);
        fake.scan = scanOf(List.of(), List.of(new Flux("fluxnetworks:flux_plug", p, 4), new Flux("fluxnetworks:flux_plug", p, 2)), null);
        var out = call(at());
        var nc = (List<?>) out.get("not_counted");
        assertEquals(1, nc.size());
        assertEquals(2, map(nc.get(0)).get("count"));
        assertTrue(map(nc.get(0)).get("hint").toString().contains("flux_"));
        assertEquals(0L, map(out.get("totals")).get("stored_fe"));
    }

    @Test
    void truncationIsReported() {
        fake.scan = scanOf(List.of(), List.of(), "budget");
        var scan = map(call(at()).get("scan"));
        assertEquals(true, scan.get("truncated"));
        assertEquals("budget", scan.get("truncated_reason"));
        fake.scan = scanOf(List.of(), List.of(), null);
        scan = map(call(at()).get("scan"));
        assertFalse((Boolean) scan.get("truncated"));
        assertNull(scan.get("truncated_reason"));
    }

    @Test
    void totalsSaturateInsteadOfOverflowing() {
        var entries = List.of(entry("a:cell", 1, Long.MAX_VALUE, Long.MAX_VALUE, true, true),
                entry("a:cell", 2, 5, 5, true, true));
        fake.scan = scanOf(entries, List.of(), null);
        assertEquals(Long.MAX_VALUE, map(call(at()).get("totals")).get("stored_fe"));
    }
}
