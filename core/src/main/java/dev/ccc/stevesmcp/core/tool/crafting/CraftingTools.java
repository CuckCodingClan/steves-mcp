package dev.ccc.stevesmcp.core.tool.crafting;

import dev.ccc.stevesmcp.core.port.Capability;
import dev.ccc.stevesmcp.core.port.crafting.CraftingReader;
import dev.ccc.stevesmcp.core.port.crafting.CraftingReader.Source;
import dev.ccc.stevesmcp.core.port.world.WorldReader.RecipeInfo;
import dev.ccc.stevesmcp.core.tool.Answers;
import dev.ccc.stevesmcp.core.tool.BlockPosition;
import dev.ccc.stevesmcp.core.tool.Schemas;
import dev.ccc.stevesmcp.core.tool.ToolArgException;
import dev.ccc.stevesmcp.core.tool.ToolArgs;
import dev.ccc.stevesmcp.core.tool.ToolDescriptor;
import dev.ccc.stevesmcp.core.tool.ToolGroup;
import dev.ccc.stevesmcp.core.tool.ToolNotAvailableException;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/** {@code check_craft}: can this item be crafted from what a network, a player or an area holds? Always on. */
public final class CraftingTools implements ToolGroup {

    static final int RECIPE_LIMIT = 400;
    static final int MAX_COUNT = 100_000;
    private static final List<String> SOURCES = List.of(CraftingReader.NETWORK, CraftingReader.PLAYER, CraftingReader.AROUND);

    public static final ToolDescriptor CHECK_CRAFT = new ToolDescriptor("check_craft",
            "Can an item be crafted from stock? Reads the item's recipe (get_recipes shows all of them), scales it "
                    + "for count and compares every ingredient with the source: needed, have, missing, and for an "
                    + "AE2/RS network whether a missing ingredient is autocraftable. One level only: a missing "
                    + "ingredient is not expanded into its own recipe. Source: x/y/z of any block of an AE2 or RS "
                    + "network, or player (inventory), or source=around with x/y/z or player and radius (chests, "
                    + "drawers and networks via find_item_everywhere).",
            ToolDescriptor.schema(Schemas.merge(Schemas.position(), Schemas.props(
                    "item", Schemas.resourceId("Item to craft."),
                    "count", Schemas.integer(1, MAX_COUNT, "How many items; default 1."),
                    "recipe", Schemas.resourceId("Recipe id from get_recipes; default the item's own crafting recipe (decompress/uncraft recipes last)."),
                    "source", Schemas.enumOf(SOURCES, "Default: network with x/y/z, player with player."),
                    "player", Schemas.string(16, "Online player: the inventory, or the centre for source=around."),
                    "radius", Schemas.integer(1, 64, "Radius for source=around; default 16."))), List.of("item")),
            Capability.CRAFTING);

    private final CraftingReader reader;

    public CraftingTools(CraftingReader reader) {
        this.reader = reader;
    }

    @Override
    public Capability capability() {
        return Capability.CRAFTING;
    }

    @Override
    public List<ToolDescriptor> tools() {
        return List.of(CHECK_CRAFT);
    }

    @Override
    public Map<String, Object> call(String toolName, ToolArgs args) {
        if (!CHECK_CRAFT.name().equals(toolName)) {
            throw new IllegalStateException("No handler: " + toolName);
        }
        String item = args.requiredResourceId("item");
        int count = args.optionalInt("count", 1, 1, MAX_COUNT);
        String recipeId = args.optionalResourceId("recipe", null);
        Source source = source(args);
        if (source.pos() != null && !reader.isLoaded(source.pos())) {
            return Answers.notLoaded(source.pos());
        }
        String network = CraftingReader.NETWORK.equals(source.kind()) ? reader.networkKind(source.pos()) : null;
        var page = reader.recipes(item, RECIPE_LIMIT);
        List<RecipeInfo> all = page.page().items();
        if (all.isEmpty()) {
            throw new ToolNotAvailableException("No recipe makes " + item + "; check the id with list_registry or get_recipes");
        }
        return CraftPlan.answer(reader, item, count, pick(all, recipeId, item), source, network, all, page.page().total());
    }

    private static RecipeInfo pick(List<RecipeInfo> all, String recipeId, String item) {
        if (recipeId != null) {
            return all.stream().filter(r -> r.id().equals(recipeId)).findFirst().orElseThrow(() ->
                    new ToolArgException("recipe " + recipeId + " does not make " + item + " (or is not among the first "
                            + RECIPE_LIMIT + "); recipes that do: " + all.stream().limit(5).map(RecipeInfo::id).toList()
                            + "; see get_recipes"));
        }
        return all.stream().min(Comparator.comparingInt((RecipeInfo r) -> rank(r, item))).orElse(all.get(0));
    }

    /**
     * Lower is better: the item's own recipe (id equals the item id), then any crafting recipe from the item's own mod,
     * then other crafting recipes, then the rest. In ATM10 the first recipe found for minecraft:chest is from Aether and
     * for minecraft:iron_block a decompress recipe of AllTheCompressed, which is not what a player means.
     */
    static int rank(RecipeInfo r, String item) {
        String ns = item.contains(":") ? item.substring(0, item.indexOf(':')) : "minecraft";
        boolean crafting = r.type().startsWith("minecraft:crafting");
        boolean decompress = r.id().contains("decompress") || r.id().contains("uncraft");
        if (r.id().equals(item)) return 0;
        if (crafting && r.id().startsWith(ns + ":") && !decompress) return 1;
        if (crafting && !decompress) return 2;
        if (crafting) return 3;
        return 4;
    }

    private Source source(ToolArgs args) {
        String player = args.optionalString("player", null, 16);
        if (player != null && !player.matches("[A-Za-z0-9_]{1,16}")) {
            throw new ToolArgException("Invalid player name");
        }
        boolean hasPos = args.optionalInt("x", Integer.MIN_VALUE, -Schemas.COORDINATE_LIMIT, Schemas.COORDINATE_LIMIT)
                != Integer.MIN_VALUE;
        String kind = args.optionalString("source", null, 16);
        if (kind == null) {
            kind = player != null ? CraftingReader.PLAYER : CraftingReader.NETWORK;
        } else if (!SOURCES.contains(kind)) {
            throw new ToolArgException("source must be one of " + SOURCES);
        }
        if (kind.equals(CraftingReader.PLAYER)) {
            if (player == null || hasPos) {
                throw new ToolArgException("source=player needs player and no x/y/z");
            }
            return new Source(kind, null, player, 0);
        }
        if (player != null && hasPos || player == null && !hasPos) {
            throw new ToolArgException("Give a storage source: x/y/z of an AE2/RS network block, or player, or "
                    + "source=around with x/y/z or player; use list_networks to find a network");
        }
        if (kind.equals(CraftingReader.NETWORK)) {
            if (player != null) {
                throw new ToolArgException("source=network needs x/y/z, not player");
            }
            return new Source(kind, args.position(), null, 0);
        }
        BlockPosition center = player != null ? reader.playerPosition(player) : args.position();
        return new Source(kind, center, null, args.optionalInt("radius", 16, 1, 64));
    }
}
