package dev.ccc.stevesmcp.mod.gametest;

import dev.ccc.stevesmcp.core.tool.ToolArgs;
import dev.ccc.stevesmcp.core.tool.energy.EnergyTools;
import dev.ccc.stevesmcp.mod.StevesMcpMod;
import dev.ccc.stevesmcp.mod.integration.energy.EnergyIntegration;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** energy_overview. Mekanism and AE2 classes live in {@link EnergyScenes}, behind the mod checks. Own batches. */
@GameTestHolder(StevesMcpMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class EnergyGameTests {
    private EnergyGameTests() {
    }

    static Map<String, Object> call(GameTestHelper helper, BlockPos rel) {
        var group = new EnergyIntegration().create(helper.getLevel().getServer());
        BlockPos abs = helper.absolutePos(rel);
        Map<String, Object> raw = new HashMap<>();
        raw.put("x", abs.getX());
        raw.put("y", abs.getY());
        raw.put("z", abs.getZ());
        raw.put("dimension", helper.getLevel().dimension().location().toString());
        raw.put("radius", 8);
        return group.call(EnergyTools.OVERVIEW.name(), ToolArgs.of(raw, EnergyTools.OVERVIEW));
    }

    @GameTest(template = "empty", batch = "energy_mek")
    public static void energyMekanismCubeAndFurnace(GameTestHelper helper) {
        helper.setBlock(new BlockPos(3, 2, 3), Blocks.FURNACE);
        if (!ModList.get().isLoaded("mekanism")) {
            helper.succeed();
            return;
        }
        EnergyScenes.mekanismCube(helper);
    }

    @GameTest(template = "empty", timeoutTicks = 400, batch = "energy_ae2")
    public static void energyAe2CreativeCellCountedOnce(GameTestHelper helper) {
        if (!ModList.get().isLoaded("ae2")) {
            helper.succeed();
            return;
        }
        EnergyScenes.ae2Grid(helper);
    }
}
