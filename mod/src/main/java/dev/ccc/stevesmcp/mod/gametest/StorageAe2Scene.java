package dev.ccc.stevesmcp.mod.gametest;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.parts.PartHelper;
import appeng.api.stacks.AEItemKey;
import appeng.api.util.AEColor;
import appeng.blockentity.storage.DriveBlockEntity;
import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEItems;
import appeng.core.definitions.AEParts;
import dev.ccc.stevesmcp.core.tool.storage.StorageTools;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Creative energy cell (1,2,1), glass cable (1,3,1), drive with a 64k cell (2,3,1), a storage bus on the cable's
 * north face looking at chest A (1,3,0) with 40 diamonds, an unlinked chest B (5,2,4) with 7. 100 diamonds are
 * inserted into the grid before the bus exists so they land in the cell. Expect 147 in total.
 * UNVERIFIED API use: {@code AEParts.STORAGE_BUS.get()} as the part item.
 */
final class StorageAe2Scene {
    private static final BlockPos CELL = new BlockPos(1, 2, 1), CABLE = new BlockPos(1, 3, 1);
    private static final BlockPos DRIVE = new BlockPos(2, 3, 1), CHEST_A = new BlockPos(1, 3, 0), CHEST_B = new BlockPos(5, 2, 4);

    private StorageAe2Scene() {
    }

    @SuppressWarnings("unchecked")
    static void busAndChest(GameTestHelper helper) {
        helper.setBlock(CELL, AEBlocks.CREATIVE_ENERGY_CELL.block());
        PartHelper.setPart(helper.getLevel(), helper.absolutePos(CABLE), Direction.UP, null,
                AEParts.GLASS_CABLE.item(AEColor.TRANSPARENT));
        helper.setBlock(DRIVE, AEBlocks.DRIVE.block());
        ((DriveBlockEntity) helper.getBlockEntity(DRIVE)).getInternalInventory().addItems(AEItems.ITEM_CELL_64K.stack());
        AtomicBoolean placed = new AtomicBoolean();
        helper.succeedWhen(() -> {
            var grid = ((DriveBlockEntity) helper.getBlockEntity(DRIVE)).getMainNode().getGrid();
            helper.assertTrue(grid != null && grid.getEnergyService().isNetworkPowered()
                    && !grid.getPathingService().isNetworkBooting(), "the grid is not ready yet");
            if (!placed.getAndSet(true)) {
                long in = grid.getStorageService().getInventory().insert(AEItemKey.of(Items.DIAMOND), 100,
                        Actionable.MODULATE, IActionSource.empty());
                helper.assertTrue(in == 100, "the cell took " + in);
                StorageSearchGameTests.fill(helper, CHEST_A, 0, new ItemStack(Items.DIAMOND, 40));
                StorageSearchGameTests.fill(helper, CHEST_B, 0, new ItemStack(Items.DIAMOND, 7));
                PartHelper.setPart(helper.getLevel(), helper.absolutePos(CABLE), Direction.NORTH, null,
                        AEParts.STORAGE_BUS.get());
                helper.assertTrue(false, "placed; waiting for the cached inventory");
            }
            Map<String, Object> out = StorageSearchGameTests.call(helper, StorageTools.FIND, CABLE,
                    Map.of("item", "minecraft:diamond", "radius", 16));
            helper.assertTrue(Long.valueOf(147).equals(out.get("total")), "total 147: " + out);
            var sources = (List<Map<String, Object>>) out.get("sources");
            helper.assertTrue(sources.size() == 2 && "ae2".equals(sources.get(0).get("source"))
                    && Long.valueOf(140).equals(sources.get(0).get("count")), "ae2 140 first: " + sources);
            helper.assertTrue(Long.valueOf(7).equals(sources.get(1).get("count")), "containers 7: " + sources);
            var viaChest = ((List<Map<String, Object>>) out.get("locations")).stream()
                    .filter(l -> "ae2#1".equals(l.get("via"))).count();
            helper.assertTrue(viaChest == 1, "chest A is via ae2#1: " + out.get("locations"));
            Map<String, Object> nets = StorageSearchGameTests.call(helper, StorageTools.LIST, DRIVE, Map.of("radius", 16));
            helper.assertTrue(((List<?>) nets.get("networks")).size() == 1, "one ae2 network: " + nets);
        });
    }
}
