package dev.ccc.stevesmcp.mod.gametest;

import dev.ccc.stevesmcp.core.tool.ToolArgs;
import dev.ccc.stevesmcp.core.tool.ToolDescriptor;
import dev.ccc.stevesmcp.core.tool.ToolGroup;
import dev.ccc.stevesmcp.core.tool.ToolNotAvailableException;
import dev.ccc.stevesmcp.mod.integration.mekanism.MekanismIntegration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.tile.TileEntityBin;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/** The Mekanism scenes. Only reached behind the {@code ModList} check in {@link MekanismGameTests}. */
final class MekanismScene {

    private static final BlockPos POS = new BlockPos(0, 1, 0);
    private static final long ENERGY = 5000L;

    private MekanismScene() {
    }

    private static Map<String, Object> call(GameTestHelper helper, String tool) {
        ToolGroup group = new MekanismIntegration().create(helper.getLevel().getServer());
        BlockPos abs = helper.absolutePos(POS);
        Map<String, Object> raw = new HashMap<>();
        raw.put("x", abs.getX());
        raw.put("y", abs.getY());
        raw.put("z", abs.getZ());
        raw.put("dimension", helper.getLevel().dimension().location().toString());
        ToolDescriptor descriptor = group.tools().stream().filter(t -> t.name().equals(tool)).findFirst()
                .orElseThrow();
        return group.call(tool, ToolArgs.of(raw, descriptor));
    }

    @SuppressWarnings("unchecked")
    static void readBin(GameTestHelper helper) {
        helper.setBlock(POS, MekanismBlocks.BASIC_BIN.value().defaultBlockState());
        TileEntityBin bin = helper.getBlockEntity(POS);
        // 3000 is far above a stack of 64 and below the basic bin's 4096.
        bin.getBinSlot().setStack(new ItemStack(Items.COBBLESTONE, 3000));
        Map<String, Object> out = call(helper, "mek_read_block");
        helper.assertTrue(Boolean.TRUE.equals(out.get("loaded")), "not loaded: " + out);
        helper.assertTrue("mekanism:basic_bin".equals(out.get("block")), "wrong block: " + out);
        List<Map<String, Object>> items = (List<Map<String, Object>>) out.get("items");
        helper.assertTrue(items != null && items.size() == 1, "expected one item entry: " + out);
        helper.assertTrue("minecraft:cobblestone".equals(items.get(0).get("item")), "wrong item: " + items);
        helper.assertTrue(Long.valueOf(3000L).equals(items.get(0).get("count")), "wrong count: " + items);
        helper.assertTrue(out.get("bin") != null, "no bin section: " + out);
        helper.succeed();
    }

    @SuppressWarnings("unchecked")
    static void readEnergyCube(GameTestHelper helper) {
        helper.setBlock(POS, MekanismBlocks.BASIC_ENERGY_CUBE.value().defaultBlockState());
        // Test setup only: fill the cube through its own container (its external handler refuses outside input).
        mekanism.common.tile.TileEntityEnergyCube cube =
                (mekanism.common.tile.TileEntityEnergyCube) helper.getBlockEntity(POS);
        helper.assertTrue(cube != null, "no energy cube block entity");
        cube.getEnergyContainer().setEnergy(ENERGY);
        Map<String, Object> out = call(helper, "mek_read_block");
        helper.assertTrue(Boolean.TRUE.equals(out.get("loaded")), "not loaded: " + out);
        List<Map<String, Object>> list = (List<Map<String, Object>>) out.get("energy");
        helper.assertTrue(list != null && !list.isEmpty(), "no energy section: " + out);
        Map<String, Object> first = list.get(0);
        helper.assertTrue(Long.valueOf(ENERGY).equals(first.get("stored_joules")), "wrong joules: " + first);
        helper.assertTrue(first.get("capacity_joules") instanceof Long cap && cap >= ENERGY,
                "wrong capacity: " + first);
        helper.assertTrue(first.get("stored_fe") instanceof Long, "no FE value: " + first);
        helper.succeed();
    }

    static void readNonMekanismBlock(GameTestHelper helper) {
        helper.setBlock(POS, Blocks.CHEST);
        try {
            call(helper, "mek_read_block");
        } catch (ToolNotAvailableException expected) {
            helper.succeed();
            return;
        }
        helper.fail("a chest should not be readable by mek_read_block");
    }
}
