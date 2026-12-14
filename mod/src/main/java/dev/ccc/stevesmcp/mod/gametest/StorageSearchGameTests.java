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
        BlockPos a = new BlockPos(1, 2, 1);
        BlockPos b = new BlockPos(4, 2, 1);
        fill(helper, a, 0, new ItemStack(Items.DIAMOND, 5));
        fill(helper, b, 3, new ItemStack(Items.DIAMOND, 7));
        // GameTest arenas sit next to each other and earlier arenas stay in the world, so the area total can include
        // diamonds from other tests. Check this scene's two chests by position instead of the area total.
        Map<String, Object> out = call(helper, StorageTools.FIND, a, Map.of("item", "minecraft:diamond", "radius", 10));
        helper.assertTrue(out.get("total") instanceof Number n && n.longValue() >= 12, "total >= 12: " + out);
        helper.assertTrue(Boolean.FALSE.equals(out.get("approximate")), "not approximate: " + out);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> locations = (List<Map<String, Object>>) out.get("locations");
        helper.assertTrue(countAt(helper, locations, a) == 5, "chest A holds 5: " + locations);
        helper.assertTrue(countAt(helper, locations, b) == 7, "chest B holds 7: " + locations);
        helper.succeed();
    }

    /** The diamond count reported for the container at this test-relative position, or -1 if it is not listed. */
    private static long countAt(GameTestHelper helper, List<Map<String, Object>> locations, BlockPos rel) {
        BlockPos abs = helper.absolutePos(rel);
        for (Map<String, Object> l : locations) {
            if (Integer.valueOf(abs.getX()).equals(l.get("x")) && Integer.valueOf(abs.getY()).equals(l.get("y"))
                    && Integer.valueOf(abs.getZ()).equals(l.get("z"))) {
                return ((Number) l.get("count")).longValue();
            }
        }
        return -1;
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
