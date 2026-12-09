package dev.ccc.stevesmcp.core.tool.mekanism;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.ccc.stevesmcp.core.port.mekanism.MekanismData;
import dev.ccc.stevesmcp.core.port.mekanism.MekanismReader;
import dev.ccc.stevesmcp.core.tool.ToolArgException;
import dev.ccc.stevesmcp.core.tool.ToolArgs;
import dev.ccc.stevesmcp.core.tool.ToolDescriptor;
import dev.ccc.stevesmcp.core.tool.ToolNotAvailableException;
import dev.ccc.stevesmcp.core.tool.BlockPosition;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class MekanismToolsTest {

    private static final class FakeReader implements MekanismReader {
        MekanismData.Block block = MekanismData.Block.notLoaded();
        MekanismData.QioInfo info = MekanismData.QioInfo.notLoaded();
        MekanismData.QioItems items = MekanismData.QioItems.notLoaded();
        boolean notAvailable;

        @Override
        public MekanismData.Block readBlock(BlockPosition pos) {
            if (notAvailable) {
                throw new ToolNotAvailableException("not a Mekanism block");
            }
            return block;
        }

        @Override
        public MekanismData.QioInfo qioInfo(BlockPosition pos) {
            if (notAvailable) {
                throw new ToolNotAvailableException("no QIO frequency");
            }
            return info;
        }

        @Override
        public MekanismData.QioItems qioItems(BlockPosition pos) {
            if (notAvailable) {
                throw new ToolNotAvailableException("no QIO frequency");
            }
            return items;
        }
    }

    private final FakeReader reader = new FakeReader();
    private final MekanismTools tools = new MekanismTools(reader);

    private Map<String, Object> call(ToolDescriptor tool, Map<String, Object> raw) {
        Map<String, Object> args = new HashMap<>(Map.of("x", 1, "y", 2, "z", 3));
        args.putAll(raw);
        return tools.call(tool.name(), ToolArgs.of(args, tool));
    }

    private static MekanismData.Block block(List<MekanismData.ItemSlot> slots, MekanismData.Bin bin,
                                           List<MekanismData.EnergyContainer> energy) {
        return new MekanismData.Block(true, "mekanism:basic_bin", true, "HIGH", energy, List.of(), List.of(),
                slots.size(), slots, null, bin, null);
    }

    @Test
    void declaresThreeTools() {
        assertEquals(List.of("mek_read_block", "mek_qio_info", "mek_qio_items"),
                tools.tools().stream().map(ToolDescriptor::name).toList());
    }

    @Test
    void binShowsRealCountAbove64() {
        reader.block = block(List.of(new MekanismData.ItemSlot(0, "minecraft:cobblestone", 3000, 4096, null)),
                new MekanismData.Bin(false, null, 4096), List.of());
        Map<String, Object> out = call(MekanismTools.READ_BLOCK, Map.of());
        assertEquals(true, out.get("loaded"));
        assertEquals(false, out.get("untrusted"));
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> items = (List<Map<String, Object>>) out.get("items");
        assertEquals("minecraft:cobblestone", items.get(0).get("item"));
        assertEquals(3000L, items.get(0).get("count"));
        assertEquals(4096L, items.get(0).get("slot_limit"));
        assertTrue(out.containsKey("bin"));
    }

    @Test
    void energyReportsJoulesAndFe() {
        reader.block = block(List.of(), null, List.of(new MekanismData.EnergyContainer(2500, 2_000_000, 1000, 800_000)));
        Map<String, Object> out = call(MekanismTools.READ_BLOCK, Map.of());
        @SuppressWarnings("unchecked")
        Map<String, Object> e = ((List<Map<String, Object>>) out.get("energy")).get(0);
        assertEquals(2500L, e.get("stored_joules"));
        assertEquals(800_000L, e.get("capacity_fe"));
        assertEquals("HIGH", out.get("redstone_mode"));
        assertFalse(out.containsKey("items"));
    }

    @Test
    void customItemNameIsCleanedAndUntrusted() {
        reader.block = block(List.of(new MekanismData.ItemSlot(0, "minecraft:stick", 1, 64, "evil\nname")),
                null, List.of());
        Map<String, Object> out = call(MekanismTools.READ_BLOCK, Map.of());
        assertEquals(true, out.get("untrusted"));
        @SuppressWarnings("unchecked")
        Map<String, Object> item = ((List<Map<String, Object>>) out.get("items")).get(0);
        assertEquals("evil name", item.get("name"));
    }

    @Test
    void multiblockShowsDetailsOnlyWhenFormed() {
        Map<String, Object> details = new HashMap<>();
        details.put("stored_joules", 5L);
        MekanismData.Multiblock formed = new MekanismData.Multiblock("induction_matrix", true, 5, 5, 5, 27, details);
        reader.block = new MekanismData.Block(true, "mekanism:induction_casing", null, null, List.of(), List.of(),
                List.of(), 0, List.of(), null, null, formed);
        @SuppressWarnings("unchecked")
        Map<String, Object> mb = (Map<String, Object>) call(MekanismTools.READ_BLOCK, Map.of()).get("multiblock");
        assertEquals(true, mb.get("formed"));
        assertEquals(27, mb.get("volume"));
        assertEquals(5L, mb.get("stored_joules"));

        reader.block = new MekanismData.Block(true, "mekanism:induction_casing", null, null, List.of(), List.of(),
                List.of(), 0, List.of(), null, null, MekanismData.Multiblock.unformed("induction_matrix"));
        @SuppressWarnings("unchecked")
        Map<String, Object> un = (Map<String, Object>) call(MekanismTools.READ_BLOCK, Map.of()).get("multiblock");
        assertEquals(false, un.get("formed"));
        assertFalse(un.containsKey("volume"));
    }

    @Test
    void unloadedBlockAnswersNotLoaded() {
        Map<String, Object> out = call(MekanismTools.READ_BLOCK, Map.of());
        assertEquals(false, out.get("loaded"));
        assertEquals("minecraft:overworld", out.get("dimension"));
        assertEquals(1, out.get("x"));
    }

    @Test
    void notAvailablePropagates() {
        reader.notAvailable = true;
        assertThrows(ToolNotAvailableException.class, () -> call(MekanismTools.READ_BLOCK, Map.of()));
        assertThrows(ToolNotAvailableException.class, () -> call(MekanismTools.QIO_INFO, Map.of()));
        assertThrows(ToolNotAvailableException.class, () -> call(MekanismTools.QIO_ITEMS, Map.of()));
    }

    @Test
    void qioInfoCleansFrequencyAndListsDrives() {
        reader.info = new MekanismData.QioInfo(true, "my\nfreq", 100, 1000, 3, 10,
                List.of(new MekanismData.QioDrive("mekanism:base_qio_drive", 4, 5, 6, 0, 100, 1000, 3, 10)));
        Map<String, Object> out = call(MekanismTools.QIO_INFO, Map.of());
        assertEquals("my freq", out.get("frequency"));
        assertEquals(true, out.get("untrusted"));
        assertEquals(1000L, out.get("items_total"));
        assertEquals(1, out.get("drive_count"));
        assertEquals(false, out.get("drives_truncated"));
    }

    @Test
    void qioInfoCutsDriveList() {
        List<MekanismData.QioDrive> drives = new ArrayList<>();
        for (int i = 0; i < 150; i++) {
            drives.add(new MekanismData.QioDrive("d", 0, 0, 0, i, 0, 1, 0, 1));
        }
        reader.info = new MekanismData.QioInfo(true, "f", 0, 150, 0, 150, drives);
        Map<String, Object> out = call(MekanismTools.QIO_INFO, Map.of());
        assertEquals(150, out.get("drive_count"));
        assertEquals(100, ((List<?>) out.get("drives")).size());
        assertEquals(true, out.get("drives_truncated"));
    }

    @Test
    void qioItemsSortedByCountSearchedAndPaged() {
        reader.items = new MekanismData.QioItems(true, "freq", List.of(
                new MekanismData.QioStack("minecraft:dirt", 10, null),
                new MekanismData.QioStack("minecraft:iron_ingot", 500, null),
                new MekanismData.QioStack("minecraft:iron_ore", 70, "Named"),
                new MekanismData.QioStack("minecraft:gold_ingot", 99, null)));
        Map<String, Object> all = call(MekanismTools.QIO_ITEMS, Map.of("limit", 2));
        assertEquals(4, all.get("total"));
        assertEquals(true, all.get("has_more"));
        assertEquals(true, all.get("untrusted"));
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> first = (List<Map<String, Object>>) all.get("items");
        assertEquals("minecraft:iron_ingot", first.get(0).get("item"));
        assertEquals("minecraft:gold_ingot", first.get(1).get("item"));

        Map<String, Object> iron = call(MekanismTools.QIO_ITEMS, Map.of("search", "IRON"));
        assertEquals(2, iron.get("total"));
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> ironItems = (List<Map<String, Object>>) iron.get("items");
        assertEquals("Named", ironItems.get(1).get("name"));

        Map<String, Object> page2 = call(MekanismTools.QIO_ITEMS, Map.of("offset", 3));
        assertEquals(1, ((List<?>) page2.get("items")).size());
        assertEquals(false, page2.get("has_more"));
    }

    @Test
    void argumentErrors() {
        assertThrows(ToolArgException.class, () -> tools.call("mek_read_block",
                ToolArgs.of(Map.of("x", 1, "y", 2), MekanismTools.READ_BLOCK)));
        assertThrows(ToolArgException.class, () -> tools.call("mek_qio_items",
                ToolArgs.of(Map.of("x", 1, "y", 2, "z", 3, "bogus", 1), MekanismTools.QIO_ITEMS)));
        assertThrows(ToolArgException.class, () -> call(MekanismTools.QIO_ITEMS, Map.of("limit", 0)));
    }
}
