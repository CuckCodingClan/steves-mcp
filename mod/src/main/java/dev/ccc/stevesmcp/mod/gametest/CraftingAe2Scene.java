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
import dev.ccc.stevesmcp.core.tool.ToolArgs;
import dev.ccc.stevesmcp.core.tool.crafting.CraftingTools;
import dev.ccc.stevesmcp.mod.integration.crafting.CraftingIntegration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Items;

/**
 * Creative energy cell (1,2,1), glass cable (1,3,1), drive with a 64k cell (2,3,1), 3 oak planks inserted into the
 * grid. check_craft minecraft:stick count 4 (recipe minecraft:stick: 2 planks -> 4 sticks) must be craftable with
 * 2 planks needed; count 9 needs 3 crafts = 6 planks, 3 missing. Only loaded when AE2 is.
 */
final class CraftingAe2Scene {
    private static final BlockPos CELL = new BlockPos(1, 2, 1), CABLE = new BlockPos(1, 3, 1), DRIVE = new BlockPos(2, 3, 1);

    private CraftingAe2Scene() {
    }

    private static Map<String, Object> check(GameTestHelper helper, int count) {
        var group = new CraftingIntegration().create(helper.getLevel().getServer());
        BlockPos abs = helper.absolutePos(CABLE);
        Map<String, Object> raw = new HashMap<>();
        raw.put("item", "minecraft:stick");
        raw.put("count", count);
        raw.put("recipe", "minecraft:stick");
        raw.put("x", abs.getX());
        raw.put("y", abs.getY());
        raw.put("z", abs.getZ());
        raw.put("dimension", helper.getLevel().dimension().location().toString());
        return group.call("check_craft", ToolArgs.of(raw, CraftingTools.CHECK_CRAFT));
    }

    @SuppressWarnings("unchecked")
    static void sticksFromPlanks(GameTestHelper helper) {
        helper.setBlock(CELL, AEBlocks.CREATIVE_ENERGY_CELL.block());
        PartHelper.setPart(helper.getLevel(), helper.absolutePos(CABLE), Direction.UP, null,
                AEParts.GLASS_CABLE.item(AEColor.TRANSPARENT));
        helper.setBlock(DRIVE, AEBlocks.DRIVE.block());
        ((DriveBlockEntity) helper.getBlockEntity(DRIVE)).getInternalInventory().addItems(AEItems.ITEM_CELL_64K.stack());
        AtomicBoolean inserted = new AtomicBoolean();
        helper.succeedWhen(() -> {
            var grid = ((DriveBlockEntity) helper.getBlockEntity(DRIVE)).getMainNode().getGrid();
            helper.assertTrue(grid != null && grid.getEnergyService().isNetworkPowered()
                    && !grid.getPathingService().isNetworkBooting(), "the grid is not ready yet");
            if (!inserted.getAndSet(true)) {
                long in = grid.getStorageService().getInventory().insert(AEItemKey.of(Items.OAK_PLANKS), 3,
                        Actionable.MODULATE, IActionSource.empty());
                helper.assertTrue(in == 3, "the cell took " + in);
                helper.assertTrue(false, "inserted; waiting for the cached inventory");
            }
            Map<String, Object> out = check(helper, 4);
            var row = ((List<Map<String, Object>>) out.get("ingredients")).get(0);
            helper.assertTrue(Boolean.TRUE.equals(out.get("can_craft")), "can_craft: " + out);
            helper.assertTrue(Long.valueOf(2).equals(row.get("needed")), "2 planks needed: " + out);
            helper.assertTrue(Long.valueOf(3).equals(row.get("have")), "3 planks held: " + out);
            helper.assertTrue(Long.valueOf(1).equals(out.get("max_crafts")), "max_crafts 1: " + out);
            Map<String, Object> more = check(helper, 9);
            var r2 = ((List<Map<String, Object>>) more.get("ingredients")).get(0);
            helper.assertTrue(Boolean.FALSE.equals(more.get("can_craft")) && Long.valueOf(3).equals(r2.get("missing"))
                    && Boolean.FALSE.equals(r2.get("craftable_by_network")), "9 sticks: " + more);
        });
    }
}
