package dev.ccc.stevesmcp.mod.integration.world;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.ccc.stevesmcp.core.port.world.WorldReader;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;

/** Maps ingredients only for the requested page. */
final class RecipeMapper {
    private static final int MAX_INGREDIENTS = 32;
    private static final int MAX_ALTERNATIVES = 5;
    private static final int MAX_TAGS = 5;

    private RecipeMapper() {}

    static WorldReader.RecipeInfo map(RecipeHolder<?> holder, String id, String type, String item, Long count,
                                      boolean inferred) {
        List<WorldReader.IngredientInfo> ingredients = new ArrayList<>();
        var source = holder.value().getIngredients();
        int size = Math.min(source.size(), MAX_INGREDIENTS);
        for (int i = 0; i < size; i++) {
            Ingredient ingredient = source.get(i);
            if (ingredient != null && !ingredient.isEmpty()) {
                ingredients.add(ingredient(ingredient));
            }
        }
        return new WorldReader.RecipeInfo(id, type, ingredients, item, count, inferred, source.size() > size);
    }

    static String itemId(ItemStack stack) {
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
        return new WorldReader.IngredientInfo(all.stream().limit(MAX_ALTERNATIVES).toList(), tags(ingredient), all.size());
    }

    private static List<String> tags(Ingredient ingredient) {
        List<String> tags = new ArrayList<>();
        try {
            JsonElement json = Ingredient.CODEC.encodeStart(JsonOps.INSTANCE, ingredient).result().orElse(null);
            if (json instanceof JsonArray array) {
                for (int i = 0; i < Math.min(array.size(), 32) && tags.size() < MAX_TAGS; i++) {
                    addTag(array.get(i), tags);
                }
            } else {
                addTag(json, tags);
            }
        } catch (RuntimeException | LinkageError e) {
            // Custom ingredient without a plain encoding: no tag info.
        }
        return tags;
    }

    private static void addTag(JsonElement json, List<String> tags) {
        if (json instanceof JsonObject object && object.has("tag") && object.get("tag").isJsonPrimitive()) {
            String raw = object.get("tag").getAsString();
            ResourceLocation id = raw.length() > 128 ? null : ResourceLocation.tryParse(raw);
            if (id != null) {
                tags.add(id.toString());
            }
        }
    }
}
