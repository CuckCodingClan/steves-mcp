package dev.ccc.stevesmcp.mod.gametest;

import appeng.api.parts.PartHelper;
import appeng.api.util.AEColor;
import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEParts;
import java.util.List;
import java.util.Map;
import mekanism.common.registries.MekanismBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;

/** Mekanism energy cube with 5000 J plus a furnace; an AE2 creative energy cell on a cable with a second cell. */
final class EnergyScenes {
    private static final BlockPos CUBE = new BlockPos(1, 2, 1);
    private static final long JOULES = 5000L;

    private EnergyScenes() {
    }

    @SuppressWarnings("unchecked")
    static void mekanismCube(GameTestHelper helper) {
        helper.setBlock(CUBE, MekanismBlocks.BASIC_ENERGY_CUBE.value().defaultBlockState());
        var cube = (mekanism.common.tile.TileEntityEnergyCube) helper.getBlockEntity(CUBE);
        helper.assertTrue(cube != null, "no energy cube block entity");
        cube.getEnergyContainer().setEnergy(JOULES);
        long expected = mekanism.common.util.UnitDisplayUtils.EnergyUnit.FORGE_ENERGY.convertTo(JOULES);
        Map<String, Object> out = EnergyGameTests.call(helper, CUBE);
        var totals = (Map<String, Object>) out.get("totals");
        helper.assertTrue(Long.valueOf(expected).equals(totals.get("stored_fe")), "stored " + expected + ": " + out);
        helper.assertTrue(Integer.valueOf(1).equals(totals.get("entries")), "the furnace has no FE, one entry: " + out);
        var top = (List<Map<String, Object>>) out.get("top_storages");
        helper.assertTrue(top.size() == 1 && "mekanism:basic_energy_cube".equals(top.get(0).get("block")),
                "cube in top_storages: " + out);
        helper.succeed();
    }

    @SuppressWarnings("unchecked")
    static void ae2Grid(GameTestHelper helper) {
        BlockPos cell = new BlockPos(1, 2, 1), cable = new BlockPos(1, 3, 1);
        helper.setBlock(cell, AEBlocks.CREATIVE_ENERGY_CELL.block());
        PartHelper.setPart(helper.getLevel(), helper.absolutePos(cable), Direction.UP, null,
                AEParts.GLASS_CABLE.item(AEColor.TRANSPARENT));
        helper.succeedWhen(() -> {
            Map<String, Object> out = EnergyGameTests.call(helper, cable);
            var ae2 = ((List<Map<String, Object>>) out.get("top_storages")).stream()
                    .filter(e -> "ae2".equals(e.get("source"))).toList();
            helper.assertTrue(ae2.size() == 1, "one ae2 grid entry: " + out);
            helper.assertTrue(ae2.get(0).get("capacity_fe") instanceof Long cap && cap > 0, "grid capacity: " + out);
            helper.assertTrue(Integer.valueOf(1).equals(((Map<String, Object>) out.get("totals")).get("entries")),
                    "the cell and cable are counted once: " + out);
        });
    }
}
