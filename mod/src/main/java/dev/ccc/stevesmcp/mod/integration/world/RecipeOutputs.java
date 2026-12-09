package dev.ccc.stevesmcp.mod.integration.world;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

/** A bounded heuristic over one recipe's encoded result/output subtrees, never over ingredients or components. */
final class RecipeOutputs {
    private static final Set<String> OUTPUT_KEYS = Set.of("result", "output", "results", "outputs");
    private static final Set<String> IGNORED_KEYS = Set.of("components", "nbt", "tag", "conditions", "ingredient",
            "ingredients", "input", "inputs", "fluid", "chemical", "gas");
    private static final int MAX_NODES = 1024;
    private static final int MAX_DEPTH = 16;
    private static final int MAX_OUTPUTS = 32;

    private int remaining = MAX_NODES;
    private boolean truncated;

    static boolean collect(JsonElement json, Map<String, Long> outputs) {
        RecipeOutputs walk = new RecipeOutputs();
        walk.visit(json, false, 0, outputs);
        return walk.truncated;
    }

    private void visit(JsonElement value, boolean output, int depth, Map<String, Long> items) {
        if (--remaining < 0 || depth > MAX_DEPTH) {
            truncated = true;
            return;
        }
        if (value.isJsonObject()) {
            JsonObject obj = value.getAsJsonObject();
            // Avoid interpreting stack-like ids from clearly typed non-item outputs.
            if (output && !obj.has("fluid") && !obj.has("chemical") && !obj.has("gas")) {
                add(obj.get("id"), obj, items);
                add(obj.get("item"), obj, items);
            }
            for (var field : obj.entrySet()) {
                if (remaining <= 0) {
                    truncated = true;
                    break;
                }
                String key = field.getKey();
                if (!IGNORED_KEYS.contains(key)) {
                    visit(field.getValue(), output || OUTPUT_KEYS.contains(key), depth + 1, items);
                } else {
                    remaining--;
                }
            }
        } else if (value.isJsonArray()) {
            for (JsonElement element : value.getAsJsonArray()) {
                if (remaining <= 0) {
                    truncated = true;
                    break;
                }
                visit(element, output, depth + 1, items);
            }
        }
    }

    private void add(JsonElement value, JsonObject stack, Map<String, Long> items) {
        if (!(value instanceof JsonPrimitive primitive) || !primitive.isString()) {
            return;
        }
        String rawId = primitive.getAsString();
        ResourceLocation id = rawId.length() > 128 ? null : ResourceLocation.tryParse(rawId);
        if (id == null || !BuiltInRegistries.ITEM.containsKey(id) || id.toString().equals("minecraft:air")) {
            return;
        }
        String key = id.toString();
        if (!items.containsKey(key) && items.size() >= MAX_OUTPUTS) {
            truncated = true;
            return;
        }
        Long count = null;
        if (stack.get("count") instanceof JsonPrimitive n && n.isNumber()) {
            double d = n.getAsDouble();
            if (d >= 1 && d <= Integer.MAX_VALUE && d == Math.rint(d)) {
                count = (long) d;
            }
        }
        // Multiple alternatives can name the same item with different counts: do not claim a fixed count.
        if (!items.containsKey(key)) {
            items.put(key, count);
        } else if (!java.util.Objects.equals(items.get(key), count)) {
            items.put(key, null);
        }
    }
}
