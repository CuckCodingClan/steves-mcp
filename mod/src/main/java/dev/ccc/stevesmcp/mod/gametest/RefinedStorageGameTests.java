package dev.ccc.stevesmcp.mod.gametest;

import dev.ccc.stevesmcp.core.tool.ToolArgs;
import dev.ccc.stevesmcp.core.tool.ToolDescriptor;
import dev.ccc.stevesmcp.core.tool.ToolGroup;
import dev.ccc.stevesmcp.core.tool.refinedstorage.RsTools;
import dev.ccc.stevesmcp.mod.StevesMcpMod;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Refined Storage 2 tools against a real network: creative controller + disk drive + item disk, items inserted
 * through {@code StorageNetworkComponent}. Passes trivially when {@code refinedstorage} is not loaded. All code
 * that touches RS classes is in {@link Scene}, which is only reached behind the {@link ModList} check.
 */
@GameTestHolder(StevesMcpMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RefinedStorageGameTests {

    private static final BlockPos CONTROLLER = new BlockPos(0, 2, 0);
    private static final BlockPos DRIVE = new BlockPos(0, 3, 0);

    private RefinedStorageGameTests() {
    }

    private static boolean loaded() {
        return ModList.get().isLoaded("refinedstorage");
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void rsNetworkInfoAndListItems(GameTestHelper helper) {
        if (!loaded()) {
            helper.succeed();
            return;
        }
        Scene.build(helper, CONTROLLER, DRIVE);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(Scene.networkReady(helper, DRIVE), "network not ready"))
                .thenWaitUntil(() -> helper.assertTrue(Scene.insertStone(helper, DRIVE), "stone not inserted"))
                .thenWaitUntil(() -> helper.assertTrue(Scene.insertDirt(helper, DRIVE), "dirt not inserted"))
                .thenExecute(() -> check(helper))
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void rsNoNetworkIsNotAvailable(GameTestHelper helper) {
        if (!loaded()) {
            helper.succeed();
            return;
        }
        // A plain block is not an RS block: the tool must refuse.
        try {
            call(helper, RsTools.NETWORK_INFO, DRIVE);
            helper.fail("expected ToolNotAvailableException");
        } catch (dev.ccc.stevesmcp.core.tool.ToolNotAvailableException expected) {
            helper.succeed();
        }
    }

    private static ToolGroup group(GameTestHelper helper) {
        return Scene.group(helper);
    }

    private static Map<String, Object> call(GameTestHelper helper, ToolDescriptor tool, BlockPos relative,
                                            Object... kv) {
        BlockPos abs = helper.absolutePos(relative);
        Map<String, Object> raw = new HashMap<>();
        raw.put("x", abs.getX());
        raw.put("y", abs.getY());
        raw.put("z", abs.getZ());
        raw.put("dimension", helper.getLevel().dimension().location().toString());
        for (int i = 0; i < kv.length; i += 2) {
            raw.put((String) kv[i], kv[i + 1]);
        }
        return group(helper).call(tool.name(), ToolArgs.of(raw, tool));
    }

    @SuppressWarnings("unchecked")
    private static void check(GameTestHelper helper) {
        Map<String, Object> info = call(helper, RsTools.NETWORK_INFO, DRIVE);
        helper.assertTrue(Boolean.TRUE.equals(info.get("online")), "network should be online: " + info);
        Map<String, Object> energy = (Map<String, Object>) info.get("energy");
        helper.assertTrue(Boolean.TRUE.equals(energy.get("infinite")), "creative controller is infinite: " + info);
        helper.assertTrue(((Number) info.get("storage_nodes")).intValue() >= 1, "one disk drive: " + info);

        Map<String, Object> list = call(helper, RsTools.LIST_ITEMS, CONTROLLER, "kind", "item");
        List<Map<String, Object>> items = (List<Map<String, Object>>) list.get("items");
        helper.assertTrue(items.size() == 2, "two item rows: " + list);
        helper.assertTrue("minecraft:stone".equals(items.get(0).get("item"))
                && Long.valueOf(64).equals(items.get(0).get("count")), "stone x64 first: " + list);
        helper.assertTrue("minecraft:dirt".equals(items.get(1).get("item"))
                && Long.valueOf(12).equals(items.get(1).get("count")), "dirt x12 second: " + list);

        Map<String, Object> one = call(helper, RsTools.GET_ITEM, DRIVE, "item", "minecraft:stone");
        helper.assertTrue(Long.valueOf(64).equals(one.get("count")), "get_item stone: " + one);
    }

    /** All Refined Storage types live here. */
    private static final class Scene {

        private Scene() {
        }

        static ToolGroup group(GameTestHelper helper) {
            return new dev.ccc.stevesmcp.mod.integration.refinedstorage.RefinedStorageIntegration()
                    .create(helper.getLevel().getServer());
        }

        static void build(GameTestHelper helper, BlockPos controller, BlockPos drive) {
            var blocks = com.refinedmods.refinedstorage.common.content.Blocks.INSTANCE;
            var items = com.refinedmods.refinedstorage.common.content.Items.INSTANCE;
            helper.setBlock(controller, blocks.getCreativeController().getDefault());
            helper.setBlock(drive, blocks.getDiskDrive());
            var be = (com.refinedmods.refinedstorage.common.storage.diskdrive.AbstractDiskDriveBlockEntity)
                    helper.getBlockEntity(drive);
            var disk = new net.minecraft.world.item.ItemStack(items.getItemStorageDisk(
                    com.refinedmods.refinedstorage.common.storage.ItemStorageVariant.ONE_K), 1);
            // initialises the disk's storage id, as RS's own tests do
            disk.inventoryTick(helper.getLevel(), helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL),
                    0, false);
            be.getDiskInventory().setItem(0, disk);
            be.setChanged();
        }

        private static com.refinedmods.refinedstorage.api.network.storage.StorageNetworkComponent storage(
                GameTestHelper helper, BlockPos relative) {
            BlockPos abs = helper.absolutePos(relative);
            var reader = new dev.ccc.stevesmcp.mod.integration.refinedstorage.RsNetworkReader(
                    helper.getLevel().getServer());
            var network = reader.network(new dev.ccc.stevesmcp.core.tool.BlockPosition(
                    helper.getLevel().dimension().location().toString(), abs.getX(), abs.getY(), abs.getZ()));
            return network == null ? null
                    : network.getComponent(com.refinedmods.refinedstorage.api.network.storage.StorageNetworkComponent.class);
        }

        static boolean networkReady(GameTestHelper helper, BlockPos relative) {
            return storage(helper, relative) != null;
        }

        private static boolean insert(GameTestHelper helper, BlockPos relative,
                                      net.minecraft.world.item.Item item, long amount) {
            var s = storage(helper, relative);
            if (s == null) {
                return false;
            }
            var resource = new com.refinedmods.refinedstorage.common.support.resource.ItemResource(item);
            // the first insert can return 0 until the drive has registered the disk; nothing changed then
            return s.insert(resource, amount, com.refinedmods.refinedstorage.api.core.Action.EXECUTE,
                    com.refinedmods.refinedstorage.api.storage.Actor.EMPTY) == amount;
        }

        static boolean insertStone(GameTestHelper helper, BlockPos relative) {
            return insert(helper, relative, net.minecraft.world.item.Items.STONE, 64);
        }

        static boolean insertDirt(GameTestHelper helper, BlockPos relative) {
            return insert(helper, relative, net.minecraft.world.item.Items.DIRT, 12);
        }
    }
}
