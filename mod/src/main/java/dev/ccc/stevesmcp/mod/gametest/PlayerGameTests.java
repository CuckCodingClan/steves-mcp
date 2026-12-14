package dev.ccc.stevesmcp.mod.gametest;

import dev.ccc.stevesmcp.core.tool.ToolArgs;
import dev.ccc.stevesmcp.core.tool.ToolDescriptor;
import dev.ccc.stevesmcp.core.tool.ToolGroup;
import dev.ccc.stevesmcp.core.tool.containers.ContainersTools;
import dev.ccc.stevesmcp.core.tool.storage.StorageTools;
import dev.ccc.stevesmcp.core.tool.world.WorldTools;
import dev.ccc.stevesmcp.mod.StevesMcpMod;
import dev.ccc.stevesmcp.mod.integration.containers.ContainersIntegration;
import dev.ccc.stevesmcp.mod.integration.storage.StorageSearchIntegration;
import dev.ccc.stevesmcp.mod.integration.world.WorldIntegration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Tools that need an online player, with a mock player added to the player list ({@link MockPlayers}). Each test has
 * its own batch (a mock player of one test must not be seen by the scans of another) and its own player name.
 * Mod-specific scenes are in {@link PlayerBackpackScene}, reached only behind the mod check.
 */
@GameTestHolder(StevesMcpMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class PlayerGameTests {

    private PlayerGameTests() {
    }

    static Map<String, Object> call(GameTestHelper helper, ToolGroup group, ToolDescriptor tool, Object... kv) {
        Map<String, Object> raw = new HashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            raw.put((String) kv[i], kv[i + 1]);
        }
        return group.call(tool.name(), ToolArgs.of(raw, tool));
    }

    static ToolGroup world(GameTestHelper helper) {
        return new WorldIntegration().create(helper.getLevel().getServer());
    }

    @SuppressWarnings("unchecked")
    static List<Map<String, Object>> list(Map<String, Object> out, String key) {
        return (List<Map<String, Object>>) out.get(key);
    }

    /** The row of {@code rows} with this item, or a failed assertion. */
    static Map<String, Object> row(GameTestHelper helper, List<Map<String, Object>> rows, String item, long count) {
        for (Map<String, Object> r : rows) {
            if (item.equals(r.get("item"))) {
                helper.assertTrue(Long.valueOf(count).equals(r.get("count")), item + " count: " + r);
                return r;
            }
        }
        throw new net.minecraft.gametest.framework.GameTestAssertException("no " + item + " in " + rows);
    }

    @GameTest(template = "empty", batch = "player_inventory")
    public static void playerInventoryMainArmourOffhand(GameTestHelper helper) {
        ServerPlayer p = MockPlayers.join(helper, "McpInvPlayer", new BlockPos(1, 2, 1));
        try {
            var inv = p.getInventory();
            inv.setItem(0, new ItemStack(Items.DIAMOND, 5));
            inv.setItem(10, new ItemStack(Items.STICK, 64));
            p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
            p.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
            p.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
            Map<String, Object> out = call(helper, world(helper), WorldTools.GET_PLAYER_INVENTORY,
                    "player", "McpInvPlayer");
            var main = list(out, "main");
            helper.assertTrue(Integer.valueOf(0).equals(row(helper, main, "minecraft:diamond", 5).get("slot")),
                    "diamond slot: " + main);
            helper.assertTrue(Integer.valueOf(10).equals(row(helper, main, "minecraft:stick", 64).get("slot")),
                    "stick slot: " + main);
            var armor = list(out, "armor");
            helper.assertTrue(Integer.valueOf(0).equals(row(helper, armor, "minecraft:iron_helmet", 1).get("slot")),
                    "helmet slot (0 = head): " + armor);
            helper.assertTrue(Integer.valueOf(3).equals(row(helper, armor, "minecraft:iron_boots", 1).get("slot")),
                    "boots slot (3 = feet): " + armor);
            row(helper, list(out, "offhand"), "minecraft:shield", 1);
            helper.assertTrue("McpInvPlayer".equals(out.get("player")), "player: " + out);
            if (ModList.get().isLoaded("curios")) {
                helper.assertTrue(out.get("curios") instanceof List<?>, "curios key with Curios loaded: " + out);
                PlayerBackpackScene.curios(helper, p);
            }
            helper.succeed();
        } finally {
            MockPlayers.leave(helper, p);
        }
    }

    @GameTest(template = "empty", batch = "player_world")
    public static void playerListAndGetPlayer(GameTestHelper helper) {
        ServerPlayer p = MockPlayers.join(helper, "McpWorldPlayer", new BlockPos(1, 2, 1));
        try {
            var group = world(helper);
            var players = list(call(helper, group, WorldTools.LIST_PLAYERS), "players");
            helper.assertTrue(players.stream().anyMatch(m -> "McpWorldPlayer".equals(m.get("name"))),
                    "list_players: " + players);
            var one = call(helper, group, WorldTools.GET_PLAYER, "player", "McpWorldPlayer");
            helper.assertTrue("McpWorldPlayer".equals(one.get("name")), "get_player: " + one);
            helper.assertTrue(one.get("effects") instanceof List<?>, "effects: " + one);
            var ents = call(helper, group, WorldTools.LIST_ENTITIES, "player", "McpWorldPlayer", "radius", 4);
            helper.assertTrue(ents.get("entities") instanceof List<?>, "list_entities by player: " + ents);
            var blocks = call(helper, group, WorldTools.QUERY_BLOCKS, "player", "McpWorldPlayer", "radius", 4,
                    "block", "minecraft:chest");
            helper.assertTrue(Integer.valueOf(0).equals(blocks.get("total")) || Long.valueOf(0).equals(blocks.get("total")),
                    "query_blocks by player, no chest yet: " + blocks);
            helper.succeed();
        } finally {
            MockPlayers.leave(helper, p);
        }
    }

    @GameTest(template = "empty", batch = "player_find")
    public static void playerCentredFindItemAndNetworks(GameTestHelper helper) {
        ServerPlayer p = MockPlayers.join(helper, "McpFindPlayer", new BlockPos(1, 2, 1));
        try {
            BlockPos chest = new BlockPos(3, 2, 1);
            helper.setBlock(chest, Blocks.CHEST);
            ((Container) helper.getBlockEntity(chest)).setItem(0, new ItemStack(Items.EMERALD, 9));
            var containers = new ContainersIntegration().create(helper.getLevel().getServer());
            var found = call(helper, containers, ContainersTools.FIND_ITEM, "player", "McpFindPlayer",
                    "item", "minecraft:emerald", "radius", 8);
            helper.assertTrue(Long.valueOf(9).equals(found.get("total_count")), "find_item by player: " + found);
            var near = call(helper, containers, ContainersTools.FIND_CONTAINERS, "player", "McpFindPlayer",
                    "radius", 8);
            helper.assertTrue(!list(near, "items").isEmpty(), "find_containers by player: " + near);
            var search = new StorageSearchIntegration().create(helper.getLevel().getServer());
            var everywhere = call(helper, search, StorageTools.FIND, "player", "McpFindPlayer",
                    "item", "minecraft:emerald", "radius", 8);
            helper.assertTrue(Long.valueOf(9).equals(everywhere.get("total")), "find_item_everywhere: " + everywhere);
            helper.assertTrue(everywhere.get("center") instanceof Map<?, ?> c && "McpFindPlayer".equals(c.get("player")),
                    "center names the player: " + everywhere);
            var nets = call(helper, search, StorageTools.LIST, "player", "McpFindPlayer", "radius", 8);
            helper.assertTrue(list(nets, "networks").isEmpty(), "list_networks by player: " + nets);
            helper.succeed();
        } finally {
            MockPlayers.leave(helper, p);
        }
    }

    @GameTest(template = "empty", batch = "player_backpack")
    public static void playerBackpackRead(GameTestHelper helper) throws Exception {
        if (ModList.get().isLoaded("sophisticatedbackpacks")) {
            ServerPlayer p = MockPlayers.join(helper, "McpPackPlayer", new BlockPos(1, 2, 1));
            try {
                PlayerBackpackScene.backpack(helper, p);
            } finally {
                MockPlayers.leave(helper, p);
            }
        }
        helper.succeed();
    }
}
