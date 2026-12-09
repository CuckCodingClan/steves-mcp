package dev.ccc.stevesmcp.mod.gametest;

import dev.ccc.stevesmcp.core.tool.ToolArgs;
import dev.ccc.stevesmcp.core.tool.ToolDescriptor;
import dev.ccc.stevesmcp.core.tool.ToolGroup;
import dev.ccc.stevesmcp.core.tool.containers.ContainersTools;
import dev.ccc.stevesmcp.mod.StevesMcpMod;
import dev.ccc.stevesmcp.mod.integration.containers.ContainersIntegration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The containers group called directly (no HTTP). Uses vanilla blocks; the Sophisticated test is guarded. */
@GameTestHolder(StevesMcpMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ContainersGameTests {

    private ContainersGameTests() {
    }

    private static Map<String, Object> call(GameTestHelper helper, ToolDescriptor tool, Map<String, Object> args) {
        ToolGroup group = new ContainersIntegration().create(helper.getLevel().getServer());
        return group.call(tool.name(), ToolArgs.of(args, tool));
    }

    private static Map<String, Object> at(GameTestHelper helper, BlockPos rel, Object... more) {
        BlockPos abs = helper.absolutePos(rel);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("x", abs.getX());
        m.put("y", abs.getY());
        m.put("z", abs.getZ());
        for (int i = 0; i < more.length; i += 2) {
            m.put((String) more[i], more[i + 1]);
        }
        return m;
    }

    private static Container container(GameTestHelper helper, BlockPos rel) {
        return (Container) helper.getBlockEntity(rel);
    }

    @GameTest(template = "empty")
    public static void readContainerChest(GameTestHelper helper) {
        BlockPos rel = new BlockPos(1, 2, 1);
        helper.setBlock(rel, Blocks.CHEST);
        Container chest = container(helper, rel);
        chest.setItem(0, new ItemStack(Items.DIAMOND, 7));
        chest.setItem(5, new ItemStack(Items.STICK, 64));
        chest.setItem(26, new ItemStack(Items.APPLE, 1));
        Map<String, Object> out = call(helper, ContainersTools.READ_CONTAINER, at(helper, rel));
        helper.assertTrue(Boolean.TRUE.equals(out.get("loaded")), "loaded");
        helper.assertTrue("minecraft:chest".equals(out.get("block")), "block id " + out.get("block"));
        helper.assertTrue(Integer.valueOf(3).equals(out.get("total")), "3 stacks, got " + out.get("total"));
        helper.assertTrue(Integer.valueOf(27).equals(out.get("slots")), "27 slots, got " + out.get("slots"));
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> stacks = (List<Map<String, Object>>) out.get("stacks");
        helper.assertTrue("minecraft:diamond".equals(stacks.get(0).get("item"))
                && Long.valueOf(7).equals(stacks.get(0).get("count")), "first stack " + stacks.get(0));
        helper.assertTrue(Integer.valueOf(26).equals(stacks.get(2).get("slot")), "last slot " + stacks.get(2));
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void unopenedChestLootIsNotGenerated(GameTestHelper helper) {
        BlockPos rel = new BlockPos(1, 2, 1);
        helper.setBlock(rel, Blocks.CHEST);
        var chest = (RandomizableContainerBlockEntity) helper.getBlockEntity(rel);
        var loot = ResourceKey.create(Registries.LOOT_TABLE, ResourceLocation.parse("minecraft:chests/simple_dungeon"));
        chest.setLootTable(loot);

        var direct = call(helper, ContainersTools.READ_CONTAINER, at(helper, rel));
        helper.assertTrue(Boolean.TRUE.equals(direct.get("loot_not_generated")), "pending loot: " + direct);
        helper.assertTrue(!direct.containsKey("stacks"), "contents must not be read: " + direct);
        helper.assertTrue(loot.equals(chest.getLootTable()), "read_container cleared the loot table");

        var scan = call(helper, ContainersTools.FIND_ITEM,
                at(helper, rel, "item", "minecraft:diamond", "radius", 1));
        helper.assertTrue(Integer.valueOf(1).equals(scan.get("loot_not_generated")), "scan did not report loot: " + scan);
        helper.assertTrue(loot.equals(chest.getLootTable()), "find_item cleared the loot table");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void findContainersBarrelAndChest(GameTestHelper helper) {
        BlockPos chestRel = new BlockPos(1, 2, 1);
        BlockPos barrelRel = new BlockPos(4, 2, 1);
        helper.setBlock(chestRel, Blocks.CHEST);
        helper.setBlock(barrelRel, Blocks.BARREL);
        container(helper, chestRel).setItem(0, new ItemStack(Items.COAL, 3));
        Map<String, Object> out = call(helper, ContainersTools.FIND_CONTAINERS, at(helper, chestRel, "radius", 8));
        helper.assertTrue(Boolean.TRUE.equals(out.get("loaded")), "loaded");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> items = (List<Map<String, Object>>) out.get("items");
        BlockPos chestAbs = helper.absolutePos(chestRel);
        BlockPos barrelAbs = helper.absolutePos(barrelRel);
        int chestAt = -1;
        int barrelAt = -1;
        for (int i = 0; i < items.size(); i++) {
            Map<String, Object> it = items.get(i);
            if (it.get("x").equals(chestAbs.getX()) && it.get("y").equals(chestAbs.getY())
                    && it.get("z").equals(chestAbs.getZ())) {
                chestAt = i;
                helper.assertTrue(Integer.valueOf(1).equals(it.get("slots_used")), "chest slots_used " + it);
            }
            if (it.get("x").equals(barrelAbs.getX()) && it.get("y").equals(barrelAbs.getY())
                    && it.get("z").equals(barrelAbs.getZ())) {
                barrelAt = i;
                helper.assertTrue("minecraft:barrel".equals(it.get("block")), "barrel id " + it);
            }
        }
        helper.assertTrue(chestAt >= 0 && barrelAt >= 0, "chest and barrel are both listed: " + items);
        helper.assertTrue(chestAt < barrelAt, "nearest first");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void findItemTotalsAcrossChests(GameTestHelper helper) {
        BlockPos a = new BlockPos(1, 2, 1);
        BlockPos b = new BlockPos(4, 2, 1);
        helper.setBlock(a, Blocks.CHEST);
        helper.setBlock(b, Blocks.CHEST);
        container(helper, a).setItem(0, new ItemStack(Items.NETHER_STAR, 2));
        container(helper, a).setItem(1, new ItemStack(Items.NETHER_STAR, 3));
        container(helper, b).setItem(4, new ItemStack(Items.NETHER_STAR, 10));
        container(helper, b).setItem(5, new ItemStack(Items.DIRT, 10));
        Map<String, Object> out = call(helper, ContainersTools.FIND_ITEM,
                at(helper, a, "item", "minecraft:nether_star", "radius", 10));
        helper.assertTrue(Long.valueOf(15).equals(out.get("total_count")), "total 15, got " + out.get("total_count"));
        helper.assertTrue(Integer.valueOf(2).equals(out.get("total")), "2 containers, got " + out.get("total"));
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void unloadedPositionIsNotLoaded(GameTestHelper helper) {
        Map<String, Object> args = new LinkedHashMap<>();
        args.put("x", 25_000_000);
        args.put("y", 64);
        args.put("z", 25_000_000);
        Map<String, Object> out = call(helper, ContainersTools.READ_CONTAINER, args);
        helper.assertTrue(Boolean.FALSE.equals(out.get("loaded")), "loaded must be false: " + out);
        args.put("radius", 4);
        Map<String, Object> scan = call(helper, ContainersTools.FIND_CONTAINERS, args);
        helper.assertTrue(Boolean.FALSE.equals(scan.get("loaded")), "scan loaded must be false: " + scan);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void placedBackpackIsNotRead(GameTestHelper helper) {
        if (!ModList.get().isLoaded("sophisticatedbackpacks")) {
            helper.succeed();
            return;
        }
        BlockPos rel = new BlockPos(1, 2, 1);
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("sophisticatedbackpacks:iron_backpack"));
        helper.assertTrue(block != Blocks.AIR, "expected the iron backpack block");
        helper.setBlock(rel, block);
        var direct = call(helper, ContainersTools.READ_CONTAINER, at(helper, rel));
        helper.assertTrue(Boolean.TRUE.equals(direct.get("backpack_block")), "placed backpack: " + direct);
        helper.assertTrue(!direct.containsKey("stacks"), "placed backpack inventories must not be read");
        var scan = call(helper, ContainersTools.FIND_CONTAINERS, at(helper, rel, "radius", 1));
        helper.assertTrue(Integer.valueOf(1).equals(scan.get("backpack_block")), "scan did not skip backpack: " + scan);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void sophisticatedChestViaCapability(GameTestHelper helper) {
        if (!ModList.get().isLoaded("sophisticatedstorage")) {
            helper.succeed();
            return;
        }
        ResourceLocation id = ResourceLocation.parse("sophisticatedstorage:chest");
        if (!BuiltInRegistries.BLOCK.containsKey(id)) {
            helper.succeed();
            return;
        }
        BlockPos rel = new BlockPos(1, 2, 1);
        helper.setBlock(rel, BuiltInRegistries.BLOCK.get(id));
        BlockPos abs = helper.absolutePos(rel);
        // Test setup only: fill it through the handler (the tools never insert).
        var handler = helper.getLevel().getCapability(
                net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, abs, null);
        helper.assertTrue(handler != null, "no item handler on the Sophisticated chest");
        handler.insertItem(0, new ItemStack(Items.EMERALD, 12), false);
        Map<String, Object> out = call(helper, ContainersTools.READ_CONTAINER, at(helper, rel));
        helper.assertTrue("sophisticatedstorage:chest".equals(out.get("block")), "block " + out.get("block"));
        helper.assertTrue(Integer.valueOf(1).equals(out.get("total")), "one stack, got " + out);
        helper.succeed();
    }
}
