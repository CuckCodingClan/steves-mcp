package dev.ccc.stevesmcp.mod.gametest;

import appeng.api.config.Actionable;
import appeng.api.networking.IGrid;
import appeng.api.networking.security.IActionSource;
import appeng.api.parts.PartHelper;
import appeng.api.stacks.AEItemKey;
import appeng.api.util.AEColor;
import appeng.blockentity.storage.DriveBlockEntity;
import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEItems;
import appeng.core.definitions.AEParts;
import dev.ccc.stevesmcp.core.tool.ToolArgs;
import dev.ccc.stevesmcp.core.tool.ToolDescriptor;
import dev.ccc.stevesmcp.core.tool.ToolGroup;
import dev.ccc.stevesmcp.core.tool.ToolNotAvailableException;
import dev.ccc.stevesmcp.mod.integration.ae2.Ae2Integration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Items;

/**
 * The AE2 scene of {@link Ae2GameTests}. Layout (relative to the test): creative energy cell at (1,2,1), glass
 * cable on top of it at (1,3,1), drive with one 64k item cell at (2,3,1). No controller, so the grid runs in ad-hoc
 * mode. Only loaded when AE2 is.
 */
final class Ae2Scene {

    private static final BlockPos CELL = new BlockPos(1, 2, 1);
    private static final BlockPos CABLE = new BlockPos(1, 3, 1);
    private static final BlockPos DRIVE = new BlockPos(2, 3, 1);
    private static final long COBBLE = 1234;

    private Ae2Scene() {
    }

    private interface Checks {
        void run(GameTestHelper helper, ToolGroup group);
    }

    private static void build(GameTestHelper helper) {
        helper.setBlock(CELL, AEBlocks.CREATIVE_ENERGY_CELL.block());
        PartHelper.setPart(helper.getLevel(), helper.absolutePos(CABLE), Direction.UP, null,
                AEParts.GLASS_CABLE.item(AEColor.TRANSPARENT));
        helper.setBlock(DRIVE, AEBlocks.DRIVE.block());
        DriveBlockEntity drive = helper.getBlockEntity(DRIVE);
        drive.getInternalInventory().addItems(AEItems.ITEM_CELL_64K.stack());
    }

    private static ToolGroup group(GameTestHelper helper) {
        return new Ae2Integration().create(helper.getLevel().getServer());
    }

    private static Map<String, Object> call(GameTestHelper helper, ToolGroup group, BlockPos rel, String tool,
                                            Map<String, Object> extra) {
        BlockPos abs = helper.absolutePos(rel);
        Map<String, Object> raw = new HashMap<>(extra);
        raw.put("x", abs.getX());
        raw.put("y", abs.getY());
        raw.put("z", abs.getZ());
        raw.put("dimension", helper.getLevel().dimension().location().toString());
        ToolDescriptor descriptor = group.tools().stream().filter(t -> t.name().equals(tool)).findFirst()
                .orElseThrow();
        return group.call(tool, ToolArgs.of(raw, descriptor));
    }

    /**
     * Builds the scene, waits until the grid is powered and booted, inserts cobblestone once, then runs
     * {@code checks} every tick until none of its assertions fails. The first tick after the insert always fails on
     * purpose: AE2 refreshes the cached inventory on the next tick.
     */
    private static void scene(GameTestHelper helper, Checks checks) {
        build(helper);
        AtomicBoolean inserted = new AtomicBoolean();
        ToolGroup group = group(helper);
        helper.succeedWhen(() -> {
            DriveBlockEntity drive = helper.getBlockEntity(DRIVE);
            IGrid grid = drive.getMainNode().getGrid();
            helper.assertTrue(grid != null, "the grid has not formed yet");
            helper.assertTrue(grid.getEnergyService().isNetworkPowered(), "the grid is not powered yet");
            helper.assertTrue(!grid.getPathingService().isNetworkBooting(), "the grid is still booting");
            if (!inserted.getAndSet(true)) {
                long in = grid.getStorageService().getInventory().insert(AEItemKey.of(Items.COBBLESTONE), COBBLE,
                        Actionable.MODULATE, IActionSource.empty());
                helper.assertTrue(in == COBBLE, "the cell took " + in + " of " + COBBLE + " cobblestone");
                helper.assertTrue(false, "inserted; waiting one tick for the cached inventory");
            }
            try {
                checks.run(helper, group);
            } catch (ToolNotAvailableException e) {
                helper.assertTrue(false, "tool not available yet: " + e.getMessage());
            }
        });
    }

    @SuppressWarnings("unchecked")
    static void networkInfo(GameTestHelper helper) {
        scene(helper, (h, group) -> {
            // Any block of the network works: ask through the cable, the drive and the energy cell.
            Map<String, Object> a = call(h, group, CABLE, "ae2_network_info", Map.of());
            h.assertTrue(Boolean.TRUE.equals(a.get("powered")), "not powered: " + a);
            h.assertTrue(Boolean.TRUE.equals(a.get("online")), "not online: " + a);
            h.assertTrue(Integer.valueOf(1).equals(a.get("drives")), "drives should be 1: " + a);
            h.assertTrue(Integer.valueOf(1).equals(a.get("cells")), "cells should be 1: " + a);
            Map<String, Object> items = (Map<String, Object>) a.get("item_storage");
            h.assertTrue(items != null && Long.valueOf(65536L).equals(items.get("total_bytes")),
                    "64k cell should have 65536 bytes: " + items);
            Map<String, Object> fromDrive = call(h, group, DRIVE, "ae2_network_info", Map.of());
            h.assertTrue(Integer.valueOf(1).equals(fromDrive.get("drives")), "from drive: " + fromDrive);
            Map<String, Object> fromCell = call(h, group, CELL, "ae2_network_info", Map.of());
            h.assertTrue(Integer.valueOf(1).equals(fromCell.get("drives")), "from energy cell: " + fromCell);
        });
    }

    @SuppressWarnings("unchecked")
    static void listItems(GameTestHelper helper) {
        scene(helper, (h, group) -> {
            Map<String, Object> a = call(h, group, CABLE, "ae2_list_items", Map.of("search", "cobblestone"));
            List<Map<String, Object>> items = (List<Map<String, Object>>) a.get("items");
            h.assertTrue(items.size() == 1, "expected one cobblestone entry: " + a);
            h.assertTrue("minecraft:cobblestone".equals(items.get(0).get("item")), "wrong item: " + items);
            h.assertTrue(Long.valueOf(COBBLE).equals(items.get(0).get("count")), "wrong count: " + items);
            Map<String, Object> none = call(h, group, CABLE, "ae2_list_items", Map.of("kind", "fluid"));
            h.assertTrue(((List<?>) none.get("items")).isEmpty(), "no fluids expected: " + none);
        });
    }

    static void getItem(GameTestHelper helper) {
        scene(helper, (h, group) -> {
            Map<String, Object> a = call(h, group, CABLE, "ae2_get_item", Map.of("item", "minecraft:cobblestone"));
            h.assertTrue(Long.valueOf(COBBLE).equals(a.get("count")), "wrong count: " + a);
            h.assertTrue(Integer.valueOf(1).equals(a.get("variants")), "wrong variants: " + a);
            h.assertTrue(Boolean.FALSE.equals(a.get("craftable")), "no pattern exists: " + a);
            Map<String, Object> missing = call(h, group, CABLE, "ae2_get_item", Map.of("item", "minecraft:diamond"));
            h.assertTrue(Long.valueOf(0L).equals(missing.get("count")), "diamond count should be 0: " + missing);
            Map<String, Object> jobs = call(h, group, CABLE, "ae2_crafting_jobs", Map.of());
            h.assertTrue(((List<?>) jobs.get("jobs")).isEmpty(), "no jobs expected: " + jobs);
        });
    }

    static void quartzFiberUsesCableGrid(GameTestHelper helper) {
        build(helper);
        helper.setBlock(CELL, AEBlocks.DRIVE.block());
        helper.setBlock(DRIVE.relative(Direction.EAST), AEBlocks.CREATIVE_ENERGY_CELL.block());
        PartHelper.setPart(helper.getLevel(), helper.absolutePos(CABLE), Direction.DOWN, null,
                AEParts.QUARTZ_FIBER.get());
        ToolGroup group = group(helper);
        helper.succeedWhen(() -> {
            DriveBlockEntity inner = helper.getBlockEntity(DRIVE);
            DriveBlockEntity outer = helper.getBlockEntity(CELL);
            IGrid own = inner.getMainNode().getGrid();
            IGrid neighbour = outer.getMainNode().getGrid();
            helper.assertTrue(own != null && neighbour != null && own != neighbour, "expected two grids");
            var host = appeng.api.networking.GridHelper.getNodeHost(helper.getLevel(), helper.absolutePos(CABLE));
            helper.assertTrue(host != null && host.getGridNode(Direction.DOWN) != null
                    && host.getGridNode(Direction.DOWN).getGrid() == neighbour, "fiber did not expose outer grid");
            var result = call(helper, group, CABLE, "ae2_network_info", Map.of());
            helper.assertTrue(Integer.valueOf(1).equals(result.get("cells")), "should see inner grid: " + result);
        });
    }

    static void noNetwork(GameTestHelper helper) {
        ToolGroup group = group(helper);
        try {
            call(helper, group, new BlockPos(0, 4, 0), "ae2_network_info", Map.of());
            helper.fail("an air block must not be a network");
        } catch (ToolNotAvailableException expected) {
            helper.succeed();
        }
    }
}
