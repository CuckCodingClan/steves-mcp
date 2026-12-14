package dev.ccc.stevesmcp.core.tool.crafting;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.ccc.stevesmcp.core.port.Page;
import dev.ccc.stevesmcp.core.port.crafting.CraftingReader;
import dev.ccc.stevesmcp.core.port.world.WorldReader.IngredientInfo;
import dev.ccc.stevesmcp.core.port.world.WorldReader.RecipeInfo;
import dev.ccc.stevesmcp.core.port.world.WorldReader.RecipePage;
import dev.ccc.stevesmcp.core.tool.BlockPosition;
import dev.ccc.stevesmcp.core.tool.ToolArgException;
import dev.ccc.stevesmcp.core.tool.ToolArgs;
import dev.ccc.stevesmcp.core.tool.ToolNotAvailableException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CraftingToolsTest {

    private static final class Fake implements CraftingReader {
        final Map<String, List<RecipeInfo>> recipes = new HashMap<>();
        final Map<String, Long> stock = new HashMap<>();
        final Map<String, Boolean> craftable = new HashMap<>();
        String network = "ae2";
        boolean loaded = true;
        boolean approximate;
        Source seen;

        public RecipePage recipes(String item, int limit) {
            var all = recipes.getOrDefault(item, List.of());
            return new RecipePage(Page.of(all, 0, limit), 0);
        }

        public BlockPosition playerPosition(String player) {
            return new BlockPosition("minecraft:overworld", 5, 6, 7);
        }

        public boolean isLoaded(BlockPosition pos) { return loaded; }

        public String networkKind(BlockPosition pos) { return network; }

        public Have have(Source source, List<String> items, List<String> tags) {
            seen = source;
            long n = 0;
            boolean c = false;
            for (String i : items) {
                n += stock.getOrDefault(i, 0L);
                c |= craftable.getOrDefault(i, false);
            }
            return new Have(n, CraftingReader.NETWORK.equals(source.kind()) ? c : null, approximate);
        }
    }

    private static IngredientInfo one(String id) {
        return new IngredientInfo(List.of(id), List.of(), 1);
    }

    private final Fake fake = new Fake();
    private final CraftingTools tools = new CraftingTools(fake);

    private Fake sticks() {
        fake.recipes.put("minecraft:stick", new java.util.ArrayList<>(List.of(new RecipeInfo("minecraft:stick",
                "minecraft:crafting_shaped", List.of(one("minecraft:oak_planks"), one("minecraft:oak_planks")),
                "minecraft:stick", 4L, false, false))));
        return fake;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> call(Object... kv) {
        Map<String, Object> m = new HashMap<>();
        for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
        return tools.call("check_craft", ToolArgs.of(m, CraftingTools.CHECK_CRAFT));
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> row(Map<String, Object> out, int i) {
        return ((List<Map<String, Object>>) out.get("ingredients")).get(i);
    }

    @Test
    void countScalingMergesSlotsAndRoundsCraftsUp() {
        sticks().stock.put("minecraft:oak_planks", 2L);
        var out = call("item", "minecraft:stick", "count", 4, "x", 1, "y", 2, "z", 3);
        assertEquals(1L, out.get("crafts"));
        assertEquals(2L, row(out, 0).get("needed"));
        assertEquals(0L, row(out, 0).get("missing"));
        assertEquals(true, out.get("can_craft"));
        assertEquals(1L, out.get("max_crafts"));
        assertEquals(4L, out.get("max_items"));
        assertEquals(1, out.get("levels"));
        // 5 sticks need 2 crafts = 4 planks.
        out = call("item", "minecraft:stick", "count", 5, "x", 1, "y", 2, "z", 3);
        assertEquals(2L, out.get("crafts"));
        assertEquals(4L, row(out, 0).get("needed"));
        assertEquals(2L, row(out, 0).get("missing"));
        assertEquals(false, out.get("can_craft"));
        assertEquals(8L, out.get("produces"));
    }

    @Test
    void partialStockAndCraftableByNetwork() {
        sticks().stock.put("minecraft:oak_planks", 1L);
        fake.craftable.put("minecraft:oak_planks", true);
        var out = call("item", "minecraft:stick", "x", 1, "y", 2, "z", 3);
        assertEquals(false, out.get("can_craft"));
        assertEquals(0L, out.get("max_crafts"));
        assertEquals(1L, row(out, 0).get("missing"));
        assertEquals(true, row(out, 0).get("craftable_by_network"));
        assertEquals("ae2", ((Map<?, ?>) out.get("source")).get("kind"));
    }

    @Test
    void tagIngredientAndAlternativesAreSummedAndReported() {
        fake.recipes.put("minecraft:chest", List.of(new RecipeInfo("minecraft:chest", "minecraft:crafting_shaped",
                List.of(new IngredientInfo(List.of("minecraft:oak_planks", "minecraft:birch_planks"),
                        List.of("minecraft:planks"), 8)), "minecraft:chest", 1L, false, false)));
        fake.stock.put("minecraft:oak_planks", 3L);
        fake.stock.put("minecraft:birch_planks", 2L);
        var out = call("item", "minecraft:chest", "player", "Steve");
        var r = row(out, 0);
        assertEquals(List.of("minecraft:planks"), r.get("tags"));
        assertEquals(8, r.get("alternatives"));
        assertEquals(5L, r.get("have"));
        assertEquals(1L, r.get("needed"));
        assertEquals(true, out.get("can_craft"));
        assertEquals(5L, out.get("max_crafts"));
        assertFalse(r.containsKey("craftable_by_network"));
        assertEquals("player", fake.seen.kind());
    }

    @Test
    void bottleneckIngredientLimitsMaxCrafts() {
        fake.recipes.put("minecraft:torch", List.of(new RecipeInfo("minecraft:torch", "minecraft:crafting_shaped",
                List.of(one("minecraft:coal"), one("minecraft:stick")), "minecraft:torch", 4L, false, false)));
        fake.stock.put("minecraft:coal", 10L);
        fake.stock.put("minecraft:stick", 3L);
        var out = call("item", "minecraft:torch", "count", 8, "source", "around", "x", 1, "y", 2, "z", 3, "radius", 20);
        assertEquals(3L, out.get("max_crafts"));
        assertEquals(12L, out.get("max_items"));
        assertEquals(true, out.get("can_craft"));
        assertEquals(20, fake.seen.radius());
    }

    @Test
    void recipeIdSelectsAndUnknownIdNamesTheOthers() {
        sticks();
        fake.recipes.get("minecraft:stick").add(new RecipeInfo("minecraft:stick_bamboo", "minecraft:crafting_shaped",
                List.of(one("minecraft:bamboo"), one("minecraft:bamboo")), "minecraft:stick", 1L, false, false));
        fake.stock.put("minecraft:bamboo", 4L);
        var out = call("item", "minecraft:stick", "count", 2, "recipe", "minecraft:stick_bamboo", "x", 1, "y", 2, "z", 3);
        assertEquals("minecraft:stick_bamboo", ((Map<?, ?>) out.get("recipe")).get("id"));
        assertEquals(4L, row(out, 0).get("needed"));
        var e = assertThrows(ToolArgException.class, () -> call("item", "minecraft:stick", "recipe", "x:y", "x", 1, "y", 2, "z", 3));
        assertTrue(e.getMessage().contains("minecraft:stick"));
    }

    @Test
    void errorsAndNotLoaded() {
        assertThrows(ToolNotAvailableException.class, () -> call("item", "minecraft:dirt", "x", 1, "y", 2, "z", 3));
        sticks();
        assertThrows(ToolArgException.class, () -> call("item", "minecraft:stick"));
        assertThrows(ToolArgException.class, () -> call("item", "minecraft:stick", "x", 1, "y", 2, "z", 3, "player", "Steve"));
        assertThrows(ToolArgException.class, () -> call("item", "minecraft:stick", "source", "player", "x", 1, "y", 2, "z", 3));
        fake.loaded = false;
        assertEquals(false, call("item", "minecraft:stick", "x", 1, "y", 2, "z", 3).get("loaded"));
    }

    @Test
    void aroundPlayerUsesPlayerPositionAndApproximateIsReported() {
        sticks().stock.put("minecraft:oak_planks", 9L);
        fake.approximate = true;
        var out = call("item", "minecraft:stick", "source", "around", "player", "Steve");
        assertEquals(true, out.get("approximate"));
        assertEquals(5, fake.seen.pos().x());
        assertEquals(16, fake.seen.radius());
        assertEquals(4L, out.get("max_crafts"));
    }

    @Test
    void defaultRecipePrefersTheItemsOwnRecipeOverModVariantsAndDecompress() {
        // As found in ATM10: Aether's skyroot chest comes before minecraft:chest, AllTheCompressed's decompress before
        // minecraft:iron_block.
        RecipeInfo skyroot = new RecipeInfo("aether:skyroot_chest", "minecraft:crafting_shaped", List.of(), "minecraft:chest", 1L, false, false);
        RecipeInfo chest = new RecipeInfo("minecraft:chest", "minecraft:crafting_shaped", List.of(), "minecraft:chest", 1L, false, false);
        RecipeInfo decompress = new RecipeInfo("allthecompressed:decompress/iron_block_1x", "minecraft:crafting_shapeless", List.of(), "minecraft:iron_block", 9L, false, false);
        RecipeInfo ingots = new RecipeInfo("minecraft:iron_block", "minecraft:crafting_shaped", List.of(), "minecraft:iron_block", 1L, false, false);
        RecipeInfo smelt = new RecipeInfo("enderio:smelting/iron_block", "minecraft:smelting", List.of(), "minecraft:iron_block", 1L, false, false);
        assertTrue(CraftingTools.rank(chest, "minecraft:chest") < CraftingTools.rank(skyroot, "minecraft:chest"));
        assertTrue(CraftingTools.rank(ingots, "minecraft:iron_block") < CraftingTools.rank(decompress, "minecraft:iron_block"));
        assertTrue(CraftingTools.rank(decompress, "minecraft:iron_block") < CraftingTools.rank(smelt, "minecraft:iron_block"));
    }
}
