package dev.ccc.stevesmcp.core.port.crafting;

import dev.ccc.stevesmcp.core.port.world.WorldReader;
import dev.ccc.stevesmcp.core.tool.BlockPosition;
import java.util.List;

/** What {@code check_craft} needs from the game: recipes (the world group's index) and stock in one source. */
public interface CraftingReader {

    String NETWORK = "network";
    String PLAYER = "player";
    String AROUND = "around";

    /** Recipes that make {@code item}, sorted by id, at most {@code limit}; {@code page().total()} is the full count. */
    WorldReader.RecipePage recipes(String item, int limit);

    /** Position of an online player; {@code ToolNotAvailableException} when offline. */
    BlockPosition playerPosition(String player);

    /** False when the chunk of the position is not loaded (the reader must not load it). */
    boolean isLoaded(BlockPosition pos);

    /** {@code ae2} or {@code rs}; {@code ToolNotAvailableException} when no network block is at the position. */
    String networkKind(BlockPosition pos);

    /**
     * How many of an ingredient the source holds. When {@code tags} is not empty the ingredient is the union of
     * the tags (items only listed as samples); otherwise it is any of {@code items}.
     * {@code ToolNotAvailableException} when the source cannot answer (offline player, unpowered network).
     */
    Have have(Source source, List<String> items, List<String> tags);

    /**
     * @param kind   {@link #NETWORK}, {@link #PLAYER} or {@link #AROUND}
     * @param pos    network block or search centre; null for {@link #PLAYER}
     * @param player online player name for {@link #PLAYER}, else null
     * @param radius search radius for {@link #AROUND}, else 0
     */
    record Source(String kind, BlockPosition pos, String player, int radius) {
    }

    /**
     * @param craftable   some option can be autocrafted by the network; null when the source is no network
     * @param approximate the count may be too low or too high (scan cut, overlaps)
     */
    record Have(long count, Boolean craftable, boolean approximate) {
    }
}
