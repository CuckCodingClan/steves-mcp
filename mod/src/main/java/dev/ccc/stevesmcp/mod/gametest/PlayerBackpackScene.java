package dev.ccc.stevesmcp.mod.gametest;

import dev.ccc.stevesmcp.core.tool.containers.BackpackTools;
import dev.ccc.stevesmcp.core.tool.world.WorldTools;
import dev.ccc.stevesmcp.mod.integration.containers.BackpacksIntegration;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.p3pp3rf1y.sophisticatedbackpacks.backpack.BackpackStorage;
import net.p3pp3rf1y.sophisticatedbackpacks.backpack.wrapper.BackpackWrapper;
import net.p3pp3rf1y.sophisticatedbackpacks.init.ModItems;
import net.p3pp3rf1y.sophisticatedcore.init.ModCoreDataComponents;
import top.theillusivec4.curios.api.CuriosApi;

/** Sophisticated Backpacks and Curios parts of {@link PlayerGameTests}. Loaded only when those mods are present. */
final class PlayerBackpackScene {

    private PlayerBackpackScene() {
    }

    static void backpack(GameTestHelper helper, ServerPlayer p) {
        var stack = new ItemStack(ModItems.BACKPACK.get());
        // Filled through the mod's own wrapper, as a player would: this creates the storage entry and the UUID.
        var wrapper = BackpackWrapper.fromStack(stack);
        wrapper.getInventoryHandler().setStackInSlot(0, new ItemStack(Items.GOLD_INGOT, 100));
        var id = stack.get(ModCoreDataComponents.STORAGE_UUID.get());
        helper.assertTrue(id != null, "the wrapper did not give the backpack a contents UUID");
        try {
            p.getInventory().setItem(2, stack);
            var group = new BackpacksIntegration().create(helper.getLevel().getServer());
            Map<String, Object> out = PlayerGameTests.call(helper, group, BackpackTools.READ_BACKPACK,
                    "player", "McpPackPlayer");
            var packs = PlayerGameTests.list(out, "backpacks");
            helper.assertTrue(packs.size() == 1, "one backpack: " + out);
            var pack = packs.get(0);
            helper.assertTrue("inventory".equals(pack.get("location")) && Integer.valueOf(2).equals(pack.get("slot")),
                    "location/slot: " + pack);
            helper.assertTrue(Boolean.TRUE.equals(pack.get("opened")) && pack.get("error") == null, "opened: " + pack);
            var stacks = PlayerGameTests.list(pack, "stacks");
            helper.assertTrue(stacks.size() == 1, "one stack in the backpack: " + pack);
            helper.assertTrue("minecraft:gold_ingot".equals(stacks.get(0).get("item"))
                    && Long.valueOf(100).equals(stacks.get(0).get("count"))
                    && Integer.valueOf(0).equals(stacks.get(0).get("slot")), "slot 0 gold x100: " + stacks);
            var bySlot = PlayerGameTests.call(helper, group, BackpackTools.READ_BACKPACK,
                    "player", "McpPackPlayer", "slot", 2);
            helper.assertTrue(PlayerGameTests.list(bySlot, "backpacks").size() == 1, "slot filter: " + bySlot);
        } finally {
            if (id != null) {
                BackpackStorage.get().removeBackpackContents(id);
            }
        }
    }

    /** Equips the first Curios slot type that has a slot, then checks get_player_inventory's curios section. */
    static void curios(GameTestHelper helper, ServerPlayer p) {
        var inv = CuriosApi.getCuriosInventory(p).orElse(null);
        if (inv == null) {
            return; // no Curios inventory on the mock player: nothing to assert
        }
        String type = null;
        for (var e : new TreeMap<>(inv.getCurios()).entrySet()) {
            if (e.getValue().getSlots() > 0) {
                type = e.getKey();
                e.getValue().getStacks().setStackInSlot(0, new ItemStack(Items.NETHER_STAR));
                break;
            }
        }
        if (type == null) {
            return; // slot types come from data packs and were not applied to the mock player
        }
        var out = PlayerGameTests.call(helper, PlayerGameTests.world(helper), WorldTools.GET_PLAYER_INVENTORY,
                "player", "McpInvPlayer");
        List<Map<String, Object>> curios = PlayerGameTests.list(out, "curios");
        var row = PlayerGameTests.row(helper, curios, "minecraft:nether_star", 1);
        helper.assertTrue(type.equals(row.get("slot_type")) && Integer.valueOf(0).equals(row.get("index")),
                "curios slot_type/index: " + row);
    }
}
