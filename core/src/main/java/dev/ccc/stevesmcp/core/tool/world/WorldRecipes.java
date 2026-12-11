package dev.ccc.stevesmcp.core.tool.world;

import dev.ccc.stevesmcp.core.port.Page;
import dev.ccc.stevesmcp.core.port.world.WorldReader;
import dev.ccc.stevesmcp.core.tool.Paging;
import dev.ccc.stevesmcp.core.tool.ToolArgs;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The {@code get_recipes} answer. */
final class WorldRecipes {
    static final int DEFAULT_LIMIT = 5;

    private WorldRecipes() {}

    static Map<String, Object> answer(WorldReader reader, ToolArgs args) {
        String item = args.requiredResourceId("item");
        String type = args.optionalResourceId("type", null);
        int offset = args.optionalInt("offset", 0, 0, Integer.MAX_VALUE);
        int limit = args.optionalInt("limit", DEFAULT_LIMIT, 1, Paging.MAX_LIMIT);
        WorldReader.RecipePage result = reader.recipes(item, type, offset, limit);
        Page<WorldReader.RecipeInfo> page = result.page();
        List<Map<String, Object>> list = new ArrayList<>();
        for (WorldReader.RecipeInfo r : page.items()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", r.id());
            m.put("type", r.type());
            List<Map<String, Object>> ingredients = new ArrayList<>();
            for (WorldReader.IngredientInfo in : r.ingredients()) {
                Map<String, Object> i = new LinkedHashMap<>();
                i.put("items", in.items());
                if (!in.tags().isEmpty()) {
                    i.put("tags", in.tags());
                }
                if (in.alternatives() > in.items().size()) {
                    i.put("alternatives", in.alternatives());
                }
                ingredients.add(i);
            }
            m.put("ingredients", ingredients);
            if (r.ingredientsTruncated()) {
                m.put("ingredients_truncated", true);
            }
            m.put("result", r.result());
            m.put("result_count", r.resultCount());
            if (r.resultInferred()) {
                m.put("result_inferred", true);
            }
            list.add(m);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("item", item);
        out.put("recipes", list);
        out.put("total", page.total());
        out.put("offset", page.offset());
        out.put("has_more", page.hasMore());
        if (result.incompleteRecipes() > 0) {
            out.put("incomplete_recipes", result.incompleteRecipes());
        }
        return out;
    }
}
