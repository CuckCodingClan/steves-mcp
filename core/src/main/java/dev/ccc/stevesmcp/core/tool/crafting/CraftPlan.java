package dev.ccc.stevesmcp.core.tool.crafting;

import dev.ccc.stevesmcp.core.port.crafting.CraftingReader;
import dev.ccc.stevesmcp.core.port.crafting.CraftingReader.Have;
import dev.ccc.stevesmcp.core.port.crafting.CraftingReader.Source;
import dev.ccc.stevesmcp.core.port.world.WorldReader.IngredientInfo;
import dev.ccc.stevesmcp.core.port.world.WorldReader.RecipeInfo;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Scales one recipe for a count and compares each ingredient with the source. One level; nothing is expanded. */
final class CraftPlan {

    private CraftPlan() {
    }

    static Map<String, Object> answer(CraftingReader reader, String item, int count, RecipeInfo recipe, Source source,
                                      String networkKind, List<RecipeInfo> all, int totalRecipes) {
        long perCraft = recipe.resultCount() == null || recipe.resultCount() < 1 ? 1 : recipe.resultCount();
        long crafts = (count + perCraft - 1) / perCraft;
        // One row per distinct ingredient; identical slots (2 planks in the stick recipe) add up.
        Map<IngredientInfo, Integer> slots = new LinkedHashMap<>();
        for (IngredientInfo in : recipe.ingredients()) {
            slots.merge(in, 1, Integer::sum);
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        boolean can = true;
        boolean approximate = recipe.ingredientsTruncated();
        long maxCrafts = Long.MAX_VALUE;
        for (var slot : slots.entrySet()) {
            IngredientInfo in = slot.getKey();
            long needed = (long) slot.getValue() * crafts;
            Have have = reader.have(source, in.items(), in.tags());
            long missing = Math.max(0, needed - have.count());
            can &= missing == 0;
            approximate |= have.approximate() || in.tags().isEmpty() && in.alternatives() > in.items().size()
                    || in.tags().size() > 1;
            maxCrafts = Math.min(maxCrafts, have.count() / slot.getValue());
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("options", in.items());
            if (in.alternatives() > in.items().size()) {
                row.put("alternatives", in.alternatives());
            }
            if (!in.tags().isEmpty()) {
                row.put("tags", in.tags());
            }
            row.put("needed", needed);
            row.put("have", have.count());
            row.put("missing", missing);
            if (networkKind != null) {
                row.put("craftable_by_network", missing > 0 && Boolean.TRUE.equals(have.craftable()));
            }
            rows.add(row);
        }
        if (rows.isEmpty()) {
            maxCrafts = 0;
            can = false;
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("item", item);
        out.put("count", count);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("id", recipe.id());
        r.put("type", recipe.type());
        r.put("result_count", perCraft);
        out.put("recipe", r);
        out.put("crafts", crafts);
        out.put("produces", crafts * perCraft);
        out.put("ingredients", rows);
        out.put("can_craft", can);
        out.put("max_crafts", maxCrafts);
        out.put("max_items", maxCrafts * perCraft);
        out.put("source", describe(source, networkKind));
        out.put("levels", 1);
        out.put("note", "One level only: a missing ingredient is not expanded into its own recipe. Rows are counted "
                + "separately, so two rows that accept the same item may share one stock.");
        if (recipe.ingredientsTruncated()) {
            out.put("ingredients_truncated", true);
        }
        out.put("approximate", approximate);
        out.put("recipes_total", totalRecipes);
        out.put("other_recipes", all.stream().map(RecipeInfo::id).filter(id -> !id.equals(recipe.id())).limit(5).toList());
        return out;
    }

    private static Map<String, Object> describe(Source source, String networkKind) {
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("kind", networkKind != null ? networkKind : source.kind());
        if (source.player() != null) {
            s.put("player", source.player());
        }
        if (source.pos() != null) {
            s.put("x", source.pos().x());
            s.put("y", source.pos().y());
            s.put("z", source.pos().z());
            s.put("dimension", source.pos().dimension());
        }
        if (source.radius() > 0) {
            s.put("radius", source.radius());
        }
        return s;
    }
}
