package dev.ccc.stevesmcp.core.port.world;

import dev.ccc.stevesmcp.core.port.Page;
import dev.ccc.stevesmcp.core.tool.BlockPosition;

import java.util.List;
import java.util.Map;

/**
 * What the {@code world} tools need from the game. Called on the server thread only. Methods throw
 * {@link dev.ccc.stevesmcp.core.tool.ToolNotAvailableException} for "nothing there" (player offline, unknown
 * dimension, unloaded chunk in a scanned box) and {@link dev.ccc.stevesmcp.core.tool.ToolArgException} for ids that
 * do not exist (unknown registry or block).
 */
public interface WorldReader {

    /** {@code name} is the cleaned custom name or null; {@code components} is null unless detail was asked for. */
    record StackInfo(String item, long count, String name, Map<String, Object> components) {
    }

    /** One occupied slot. {@code label} is a name such as {@code head}, or null. */
    record Slot(int slot, String label, StackInfo stack) {
    }

    record PlayerSummary(String name, String uuid, String dimension, double x, double y, double z,
                         String gameMode, double health, int food) {
    }

    /** {@code spawn}, {@code playTimeTicks} and {@code deaths} are null when not saved or not known. */
    record OfflinePlayer(String uuid, String dimension, double x, double y, double z, String lastSeen,
                         Double health, Integer xpLevel, List<Slot> inventory, int enderChestCount,
                         Spawn spawn, Long playTimeTicks, Integer deaths) {
    }

    record Effect(String id, int amplifier, int durationTicks) {
    }

    record Spawn(String dimension, int x, int y, int z) {
    }

    /**
     * {@code spawn} is null when the player has no respawn point; {@code heldItem} is null for an empty main hand;
     * {@code ownership} is the merged {@link OwnershipProvider} answer at the player's position (empty if none).
     */
    record PlayerDetail(PlayerSummary summary, int xpLevel, List<Effect> effects, Spawn spawn, StackInfo heldItem,
                        String biome, Map<String, Object> ownership) {
    }

    /** An item, block or fluid: {@code name} is the English display name (null if the game has none). */
    record NamedEntry(String id, String name, String kind, String mod) {
    }

    /** {@code loaded} is false when the chunk is not loaded (colony owners are then unknown). */
    record Ownership(boolean loaded, Map<String, Object> owners) {
    }

    /**
     * {@code curios} is null when Curios is not installed; its slots carry the slot type (e.g. {@code back}) as
     * {@code label} and the index within that type as {@code slot}.
     */
    record PlayerInventory(String player, List<Slot> main, List<Slot> armor, List<Slot> offhand,
                           List<Slot> enderChest, List<Slot> curios) {
    }

    record WorldState(String dimension, long gameTime, long dayTime, long day, String weather, String difficulty,
                      Map<String, String> gameRules) {
    }

    /** {@code blockEntity} is null when the block has none. */
    record BlockInfo(String block, Map<String, String> properties, String blockEntity, boolean itemHandler,
                     boolean fluidHandler, boolean energyHandler) {
    }

    record BlockHit(int x, int y, int z, String block, Map<String, String> properties) {
    }

    /** {@code hits} holds at most the limit; {@code totalMatches} counts all matches in the box. */
    record BlockScan(List<BlockHit> hits, int totalMatches, int scanned) {
    }

    /** {@code name} is the custom name (untrusted) or null; {@code health} is null for non-living entities. */
    record EntityInfo(String type, String uuid, String name, double x, double y, double z, double distance,
                      Double health) {
    }

    /** {@code entities} holds at most the limit, nearest first; {@code total} counts all matches in range. */
    record EntityScan(List<EntityInfo> entities, int total) {
    }

    /** A few alternatives of one ingredient, and the tags it came from when known. */
    record IngredientInfo(List<String> items, List<String> tags, int alternatives) {
    }

    record RecipeInfo(String id, String type, List<IngredientInfo> ingredients, String result, Long resultCount,
                      boolean resultInferred, boolean ingredientsTruncated) {
    }

    record RecipePage(Page<RecipeInfo> page, int incompleteRecipes) {
    }

    List<PlayerSummary> listPlayers();

    PlayerDetail getPlayer(String name);

    default BlockPosition playerPosition(String name) {
        PlayerSummary p = getPlayer(name).summary();
        return new BlockPosition(p.dimension(), (int) Math.floor(p.x()), (int) Math.floor(p.y()), (int) Math.floor(p.z()));
    }

    OfflinePlayer getOfflinePlayer(String nameOrUuid);

    PlayerInventory getPlayerInventory(String name, boolean detail);

    Page<String> listRegistry(String registry, String search, int offset, int limit);

    /** Every item, block (without an item form) and fluid of the given kinds ({@code item|block|fluid}), unsorted. */
    List<NamedEntry> namedEntries(List<String> kinds);

    /** Claim and colony owners of a position, from the optional providers. Never loads a chunk. */
    Ownership ownership(BlockPosition pos);

    WorldState worldState(String dimension, boolean includeRules);

    /** Null when the chunk is not loaded. */
    BlockInfo getBlock(BlockPosition pos);

    BlockScan queryBlocks(String dimension, int minX, int minY, int minZ, int maxX, int maxY, int maxZ,
                          String block, int offset, int limit, boolean detail);

    /** Null when the chunk of the centre is not loaded. */
    EntityScan listEntities(BlockPosition center, int radius, String type, int offset, int limit);

    /** A stable page of recipes indexed by output item and optionally filtered by type or serializer. */
    RecipePage recipes(String item, String type, int offset, int limit);
}
