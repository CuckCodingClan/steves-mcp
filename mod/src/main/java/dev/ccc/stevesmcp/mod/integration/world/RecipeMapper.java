package dev.ccc.stevesmcp.mod.integration.world;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.ccc.stevesmcp.core.port.world.WorldReader;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;

/** Reads the live recipe manager. */
final class RecipeMapper {

    private static final int MAX_ALTERNATIVES = 5;
    private static final int MAX_TAGS = 5;

    private RecipeMapper() {
    }

    static List<WorldReader.RecipeInfo> recipes(MinecraftServer server, String item, String type) {
        RegistryAccess access = server.registryAccess();
        List<WorldReader.RecipeInfo> out = new ArrayList<>();
        for (RecipeHolder<?> holder : server.getRecipeManager().getRecipes()) {
            // One odd modded recipe must never fail the whole tool: skip it. (On ATM10 some recipe types are not in
            // the recipe type registry, so their key is null.)
            try {
                WorldReader.RecipeInfo info = map(holder, access, item, type);
                if (info != null) {
                    out.add(info);
                }
            } catch (RuntimeException | LinkageError e) {
                // skipped
            }
        }
        out.sort(Comparator.comparing(WorldReader.RecipeInfo::id));
        return out;
    }

    private static WorldReader.RecipeInfo map(RecipeHolder<?> holder, RegistryAccess access, String item,
                                              String type) {
        Recipe<?> recipe = holder.value();
        ItemStack result = recipe.getResultItem(access);
        if (result == null || result.isEmpty() || !item.equals(itemId(result))) {
            return null;
        }
        ResourceLocation typeKey = BuiltInRegistries.RECIPE_TYPE.getKey(recipe.getType());
        String recipeType = typeKey == null ? "unknown" : typeKey.toString();
        if (type != null && !type.equals(recipeType)) {
            return null;
        }
        List<WorldReader.IngredientInfo> ingredients = new ArrayList<>();
        for (Ingredient ingredient : recipe.getIngredients()) {
            if (ingredient != null && !ingredient.isEmpty()) {
                ingredients.add(ingredient(ingredient));
            }
        }
        return new WorldReader.RecipeInfo(holder.id().toString(), recipeType, ingredients, item, result.getCount());
    }

    private static String itemId(ItemStack stack) {
        ResourceLocation key = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return key == null ? null : key.toString();
    }

    private static WorldReader.IngredientInfo ingredient(Ingredient ingredient) {
        Set<String> all = new LinkedHashSet<>();
        for (ItemStack stack : ingredient.getItems()) {
            String id = itemId(stack);
            if (id != null) {
                all.add(id);
            }
        }
        List<String> shown = all.stream().limit(MAX_ALTERNATIVES).toList();
        return new WorldReader.IngredientInfo(shown, tags(ingredient), all.size());
    }

    /** Tag ids found by encoding the ingredient to JSON; empty when it cannot be encoded. */
    private static List<String> tags(Ingredient ingredient) {
        List<String> tags = new ArrayList<>();
        try {
            JsonElement json = Ingredient.CODEC.encodeStart(JsonOps.INSTANCE, ingredient).result().orElse(null);
            collect(json, tags);
        } catch (RuntimeException e) {
            // custom ingredient without a plain encoding: no tag info
        }
        return tags;
    }

    private static void collect(JsonElement json, List<String> tags) {
        if (json == null || tags.size() >= MAX_TAGS) {
            return;
        }
        if (json instanceof JsonArray array) {
            array.forEach(e -> collect(e, tags));
        } else if (json instanceof JsonObject object && object.has("tag") && object.get("tag").isJsonPrimitive()) {
            tags.add(object.get("tag").getAsString());
        }
    }
}
