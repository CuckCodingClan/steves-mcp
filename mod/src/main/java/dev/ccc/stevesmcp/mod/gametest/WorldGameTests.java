package dev.ccc.stevesmcp.mod.gametest;

import dev.ccc.stevesmcp.core.tool.ToolArgs;
import dev.ccc.stevesmcp.core.tool.ToolDescriptor;
import dev.ccc.stevesmcp.core.tool.ToolGroup;
import dev.ccc.stevesmcp.mod.StevesMcpMod;
import dev.ccc.stevesmcp.mod.integration.world.WorldIntegration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The world tools called directly on the test server. Player tools are not covered here: a mock player is not in the
 * player list, so get_player_inventory is covered by the unit tests only (the slot mapping lives in StackMapper and
 * NeoForgeWorldReader and is unverified in-game).
 */
@GameTestHolder(StevesMcpMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class WorldGameTests {

    private WorldGameTests() {
    }

    private static Map<String, Object> call(GameTestHelper helper, String tool, Map<String, Object> raw) {
        ToolGroup group = new WorldIntegration().create(helper.getLevel().getServer());
        ToolDescriptor d = group.tools().stream().filter(t -> t.name().equals(tool)).findFirst().orElseThrow();
        return group.call(tool, ToolArgs.of(raw, d));
    }

    private static Map<String, Object> at(BlockPos p, Object... extra) {
        Map<String, Object> m = new HashMap<>();
        m.put("x", p.getX());
        m.put("y", p.getY());
        m.put("z", p.getZ());
        for (int i = 0; i < extra.length; i += 2) {
            m.put((String) extra[i], extra[i + 1]);
        }
        return m;
    }

    @GameTest(template = "empty")
    public static void worldGetBlockChest(GameTestHelper helper) {
        BlockPos rel = new BlockPos(1, 2, 1);
        helper.setBlock(rel, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.EAST));
        Map<String, Object> out = call(helper, "get_block", at(helper.absolutePos(rel)));
        helper.assertTrue("minecraft:chest".equals(out.get("block")), "block was " + out.get("block"));
        helper.assertTrue(out.get("properties") instanceof Map<?, ?> m && "east".equals(m.get("facing")),
                "properties were " + out.get("properties"));
        helper.assertTrue("minecraft:chest".equals(out.get("block_entity")), "block entity " + out.get("block_entity"));
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void worldQueryBlocks(GameTestHelper helper) {
        helper.setBlock(new BlockPos(1, 2, 1), Blocks.STONE);
        helper.setBlock(new BlockPos(2, 2, 1), Blocks.GOLD_BLOCK);
        BlockPos a = helper.absolutePos(new BlockPos(0, 2, 0));
        BlockPos b = helper.absolutePos(new BlockPos(3, 3, 2));
        Map<String, Object> box = new HashMap<>();
        box.put("min_x", a.getX());
        box.put("min_y", a.getY());
        box.put("min_z", a.getZ());
        box.put("max_x", b.getX());
        box.put("max_y", b.getY());
        box.put("max_z", b.getZ());
        Map<String, Object> out = call(helper, "query_blocks", box);
        // The box also covers whatever the test area puts around the template (floor, barriers), so only check
        // that the two placed blocks are among the matches, and count gold exactly.
        helper.assertTrue(out.get("total") instanceof Number n && n.intValue() >= 2,
                "matches " + out.get("total"));
        box.put("block", "minecraft:gold_block");
        Map<String, Object> gold = call(helper, "query_blocks", box);
        helper.assertTrue(Integer.valueOf(1).equals(gold.get("total")), "gold matches " + gold);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void worldListEntitiesFindsPig(GameTestHelper helper) {
        helper.spawn(EntityType.PIG, new BlockPos(1, 2, 1));
        Map<String, Object> out = call(helper, "list_entities",
                at(helper.absolutePos(new BlockPos(0, 2, 0)), "radius", 8, "type", "minecraft:pig"));
        helper.assertTrue(out.get("entities") instanceof List<?> l && !l.isEmpty(), "no pig found: " + out);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void worldGetRecipesFurnace(GameTestHelper helper) {
        Map<String, Object> out = call(helper, "get_recipes", Map.of("item", "minecraft:furnace"));
        helper.assertTrue(out.get("recipes") instanceof List<?> l && !l.isEmpty()
                && ((Map<?, ?>) l.get(0)).get("type").toString().startsWith("minecraft:crafting"),
                "no crafting recipe: " + out);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void worldGetRecipesInfersMekanismOutput(GameTestHelper helper) {
        if (net.neoforged.fml.ModList.get().isLoaded("mekanism")) {
            Map<String, Object> out = call(helper, "get_recipes", Map.of("item", "mekanism:enriched_redstone",
                    "type", "mekanism:enriching", "limit", 200));
            // Mekanism recipes must be found, whether their result is reported directly or inferred from the codec.
            helper.assertTrue(out.get("recipes") instanceof List<?> recipes && recipes.stream().anyMatch(row ->
                    row instanceof Map<?, ?> r && "mekanism:enriching/enriched/redstone".equals(r.get("id"))),
                    "missing Mekanism recipe: " + out);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void worldReadsOfflinePlayerFile(GameTestHelper helper) throws java.io.IOException {
        var server = helper.getLevel().getServer();
        var uuid = java.util.UUID.randomUUID();
        var dir = server.getWorldPath(net.minecraft.world.level.storage.LevelResource.PLAYER_DATA_DIR);
        java.nio.file.Files.createDirectories(dir);
        var file = dir.resolve(uuid + ".dat");
        var data = new net.minecraft.nbt.CompoundTag();
        var pos = new net.minecraft.nbt.ListTag();
        for (double coord : new double[]{12.25, 70, -5}) {
            pos.add(net.minecraft.nbt.DoubleTag.valueOf(coord));
        }
        data.put("Pos", pos);
        data.putString("Dimension", "minecraft:the_nether");
        data.putFloat("Health", 16);
        data.putInt("XpLevel", 7);
        var inv = new net.minecraft.nbt.ListTag();
        var stack = new net.minecraft.nbt.CompoundTag();
        stack.putByte("Slot", (byte) 4);
        stack.putString("id", "minecraft:diamond");
        stack.putInt("count", 32);
        inv.add(stack);
        data.put("Inventory", inv);
        data.put("EnderItems", inv.copy());
        try {
            net.minecraft.nbt.NbtIo.writeCompressed(data, file);
            String seen = java.nio.file.Files.getLastModifiedTime(file).toInstant().toString();
            Map<String, Object> out = call(helper, "get_offline_player", Map.of("player", uuid.toString()));
            helper.assertTrue(uuid.toString().equals(out.get("uuid")) && seen.equals(out.get("last_seen"))
                    && "minecraft:the_nether".equals(out.get("dimension")) && Double.valueOf(12.25).equals(out.get("x"))
                    && Integer.valueOf(7).equals(out.get("xp_level")) && Integer.valueOf(1).equals(out.get("ender_chest_count"))
                    && out.get("inventory") instanceof List<?> rows && rows.size() == 1
                    && rows.getFirst() instanceof Map<?, ?> row && "minecraft:diamond".equals(row.get("item"))
                    && Long.valueOf(32).equals(row.get("count")), "offline playerdata mismatch: " + out);
        } finally {
            java.nio.file.Files.deleteIfExists(file);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void worldListRegistryChest(GameTestHelper helper) {
        Map<String, Object> out = call(helper, "list_registry", Map.of("registry", "minecraft:block", "search", "chest"));
        helper.assertTrue(String.valueOf(out.get("items")).contains("minecraft:chest"), "items " + out.get("items"));
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void worldResolveItemDiamond(GameTestHelper helper) {
        Map<String, Object> out = call(helper, "resolve_item", Map.of("text", "Diamond"));
        helper.assertTrue(out.get("matches") instanceof List<?> l && !l.isEmpty()
                && l.getFirst() instanceof Map<?, ?> m && "minecraft:diamond".equals(m.get("id")),
                "matches " + out.get("matches"));
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void worldWhoOwnsHereUnclaimed(GameTestHelper helper) {
        Map<String, Object> out = call(helper, "who_owns_here", at(helper.absolutePos(new BlockPos(1, 2, 1))));
        helper.assertTrue(out.get("claim") == null && out.get("colony") == null && Boolean.TRUE.equals(out.get("chunk_loaded")),
                "unclaimed spot answered " + out);
        helper.succeed();
    }
}
