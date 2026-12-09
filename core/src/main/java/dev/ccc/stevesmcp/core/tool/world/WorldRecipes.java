package dev.ccc.stevesmcp.core.tool.world;

import dev.ccc.stevesmcp.core.port.world.WorldReader;
import dev.ccc.stevesmcp.core.tool.Paging;
import dev.ccc.stevesmcp.core.tool.ToolArgs;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The {@code get_recipes} answer. */
final class WorldRecipes {

    private WorldRecipes() {
    }

    static Map<String, Object> answer(WorldReader reader, ToolArgs args) {
        String item = args.requiredResourceId("item");
        String type = args.optionalResourceId("type", null);
        int limit = args.optionalInt("limit", Paging.DEFAULT_LIMIT, 1, Paging.MAX_LIMIT);
        List<WorldReader.RecipeInfo> all = reader.recipes(item, type);
        List<Map<String, Object>> list = new ArrayList<>();
        for (WorldReader.RecipeInfo r : all.subList(0, Math.min(limit, all.size()))) {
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
            m.put("result", r.result());
            m.put("result_count", r.resultCount());
            list.add(m);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("item", item);
        out.put("recipes", list);
        out.put("total", all.size());
        out.put("truncated", all.size() > list.size());
        return out;
    }
}
