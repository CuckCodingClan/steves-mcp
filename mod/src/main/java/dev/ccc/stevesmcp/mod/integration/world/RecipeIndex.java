package dev.ccc.stevesmcp.mod.integration.world;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import dev.ccc.stevesmcp.core.port.Page;
import dev.ccc.stevesmcp.core.port.Skipped;
import dev.ccc.stevesmcp.core.port.world.WorldReader;
import dev.ccc.stevesmcp.mod.Ids;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;

/** Server-thread snapshot of result item -> recipe holders; no codec or full-manager scan on lookup. */
final class RecipeIndex {
    private record Entry(RecipeHolder<?> holder, String id, String type, String serializer, Long count,
                         boolean inferred) {}

    private Map<String, List<Entry>> byItem = Map.of();
    private int incomplete;

    void rebuild(MinecraftServer server) {
        RegistryAccess access = server.registryAccess();
        var ops = RegistryOps.create(JsonOps.INSTANCE, access);
        Map<String, List<Entry>> next = new HashMap<>();
        int missed = 0;
        for (RecipeHolder<?> holder : server.getRecipeManager().getRecipes()) {
            try {
                Recipe<?> recipe = holder.value();
                String id = holder.id().toString();
                String type = Ids.id(BuiltInRegistries.RECIPE_TYPE, recipe.getType());
                String serializer = Ids.id(BuiltInRegistries.RECIPE_SERIALIZER, recipe.getSerializer());
                ItemStack result;
                try {
                    result = recipe.getResultItem(access);
                } catch (RuntimeException | LinkageError e) {
                    result = ItemStack.EMPTY;
                }
                String item = result == null || result.isEmpty() ? null : RecipeMapper.itemId(result);
                if (item != null) {
                    next.computeIfAbsent(item, k -> new ArrayList<>())
                            .add(new Entry(holder, id, type, serializer, (long) result.getCount(), false));
                } else {
                    JsonElement json = Recipe.CODEC.encodeStart(ops, recipe).result().orElse(null);
                    if (json == null) {
                        missed++;
                        continue;
                    }
                    Map<String, Long> outputs = new LinkedHashMap<>();
                    if (RecipeOutputs.collect(json, outputs) || outputs.isEmpty()) {
                        missed++;
                    }
                    outputs.forEach((key, count) -> next.computeIfAbsent(key, k -> new ArrayList<>())
                            .add(new Entry(holder, id, type, serializer, count, true)));
                }
            } catch (RuntimeException | LinkageError e) {
                // A mod's broken recipe/codec must not prevent the rest of the snapshot being installed.
                missed++;
            }
        }
        next.values().forEach(entries -> entries.sort(Comparator.comparing(Entry::id)));
        byItem = next;
        incomplete = missed;
    }

    WorldReader.RecipePage find(String item, String type, int offset, int limit) {
        List<Entry> all = byItem.getOrDefault(item, List.of());
        List<WorldReader.RecipeInfo> rows = new ArrayList<>();
        int matched = 0;
        for (Entry entry : all) {
            if (type != null && !type.equals(entry.type()) && !type.equals(entry.serializer())) {
                continue;
            }
            int index = matched++;
            if (index >= offset && (long) index < (long) offset + limit) {
                try {
                    rows.add(RecipeMapper.map(entry.holder(), entry.id(), entry.type(), item, entry.count(),
                            entry.inferred()));
                } catch (RuntimeException | LinkageError e) {
                    Skipped.one(e);
                }
            }
        }
        return new WorldReader.RecipePage(new Page<>(rows, matched, offset, (long) offset + limit < matched),
                incomplete);
    }
}
