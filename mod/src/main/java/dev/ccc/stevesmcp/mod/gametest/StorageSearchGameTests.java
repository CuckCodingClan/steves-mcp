package dev.ccc.stevesmcp.mod.gametest;

import dev.ccc.stevesmcp.core.tool.ToolArgs;
import dev.ccc.stevesmcp.core.tool.ToolDescriptor;
import dev.ccc.stevesmcp.core.tool.storage.StorageTools;
import dev.ccc.stevesmcp.mod.StevesMcpMod;
import dev.ccc.stevesmcp.mod.integration.storage.StorageSearchIntegration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** find_item_everywhere and list_networks. The AE2 classes live in {@link StorageAe2Scene}, behind the mod check. */
@GameTestHolder(StevesMcpMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class StorageSearchGameTests {

    private StorageSearchGameTests() {
    }

    static Map<String, Object> call(GameTestHelper helper, ToolDescriptor tool, BlockPos rel, Map<String, Object> extra) {
        var group = new StorageSearchIntegration().create(helper.getLevel().getServer());
        BlockPos abs = helper.absolutePos(rel);
        Map<String, Object> raw = new HashMap<>(extra);
        raw.put("x", abs.getX());
        raw.put("y", abs.getY());
        raw.put("z", abs.getZ());
        raw.put("dimension", helper.getLevel().dimension().location().toString());
        return group.call(tool.name(), ToolArgs.of(raw, tool));
    }

    static void fill(GameTestHelper helper, BlockPos rel, int slot, ItemStack stack) {
        helper.setBlock(rel, Blocks.CHEST);
        ((Container) helper.getBlockEntity(rel)).setItem(slot, stack);
    }

    @GameTest(template = "empty", batch = "storage_chests")
    public static void storageChestsOnly(GameTestHelper helper) {
        fill(helper, new BlockPos(1, 2, 1), 0, new ItemStack(Items.DIAMOND, 5));
        fill(helper, new BlockPos(4, 2, 1), 3, new ItemStack(Items.DIAMOND, 7));
        // Small radius: arenas of earlier batches stay in the world next to this one (the AE2 storage scene holds
        // 147 diamonds), and the two chests here are 3 blocks apart.
        Map<String, Object> out = call(helper, StorageTools.FIND, new BlockPos(1, 2, 1),
                Map.of("item", "minecraft:diamond", "radius", 4));
        helper.assertTrue(Long.valueOf(12).equals(out.get("total")), "total 12: " + out);
        helper.assertTrue(Boolean.FALSE.equals(out.get("approximate")), "not approximate: " + out);
        helper.assertTrue(Integer.valueOf(2).equals(out.get("locations_total")), "2 locations: " + out);
        Map<String, Object> nets = call(helper, StorageTools.LIST, new BlockPos(1, 2, 1), Map.of("radius", 10));
        helper.assertTrue(((List<?>) nets.get("networks")).isEmpty(), "no networks: " + nets);
        helper.succeed();
    }

    // Own batch: GameTests of one batch are placed side by side, and a storage search would see the neighbours.
    @GameTest(template = "empty", timeoutTicks = 400, batch = "storage_ae2")
    public static void storageAe2BusAndUnlinkedChest(GameTestHelper helper) {
        if (!ModList.get().isLoaded("ae2")) {
            helper.succeed();
            return;
        }
        StorageAe2Scene.busAndChest(helper);
    }
}
