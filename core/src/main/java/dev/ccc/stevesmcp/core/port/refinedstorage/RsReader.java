package dev.ccc.stevesmcp.core.port.refinedstorage;

import dev.ccc.stevesmcp.core.tool.BlockPosition;
import java.util.List;
import java.util.Optional;

/**
 * What the Refined Storage 2 tools need from the game. Every method re-resolves the network from the position;
 * an empty {@link Optional} means "no network there, or it is not initialised yet". No Minecraft types.
 */
public interface RsReader {

    /** Resource kinds in answers. */
    String KIND_ITEM = "item";
    String KIND_FLUID = "fluid";
    String KIND_OTHER = "other";
    String KIND_CHEMICAL = "chemical";

    /** False when the chunk of the position is not loaded (the reader must not load it). */
    boolean isLoaded(BlockPosition pos);

    Optional<NetworkInfo> networkInfo(BlockPosition pos);

    /** Every stored resource (one entry per resource key, so one item id may appear several times). */
    Optional<? extends Iterable<Stored>> stored(BlockPosition pos);

    /** Everything some pattern outputs. */
    Optional<? extends Iterable<Craftable>> craftables(BlockPosition pos);

    /** Running autocrafting tasks. */
    Optional<List<Task>> tasks(BlockPosition pos);

    /**
     * Used and total capacity of the storage of one resource type. {@code unlimited} when a storage reports no
     * real limit; then {@code total} is meaningless.
     */
    record Usage(long used, long total, boolean unlimited) {
    }

    /**
     * @param energyInfinite a creative controller is present; stored and capacity are not meaningful then
     * @param energyUsage    sum of the per-tick usage of the nodes, same unit as stored
     */
    record NetworkInfo(boolean online, boolean energyInfinite, long energyStored, long energyCapacity,
                       long energyUsage, int controllers, int storageNodes, int resourceCount,
                       Usage items, Usage fluids, int patterns, int craftableResources, int runningTasks) {
    }

    /**
     * @param kind          {@link #KIND_ITEM}, {@link #KIND_FLUID} or {@link #KIND_OTHER}
     * @param customName    player-written custom name of an item, or null
     * @param hasComponents true when the item/fluid carries data components (damage, enchantments, ...)
     */
    record Stored(String kind, String id, long amount, boolean craftable, String customName,
                  boolean hasComponents, int variant) {
        public Stored(String kind, String id, long amount, boolean craftable, String name, boolean hasComponents) {
            this(kind, id, amount, craftable, name, hasComponents, 0);
        }
    }

    record Craftable(String kind, String id, java.util.function.IntSupplier patternCount, int variant) {
        public Craftable(String kind, String id, int patterns) {
            this(kind, id, () -> patterns, 0);
        }
        public int patterns() { return patternCount.getAsInt(); }
    }

    /**
     * @param state            READY, EXTRACTING_INITIAL_RESOURCES, RUNNING, RETURNING_INTERNAL_STORAGE, COMPLETED
     * @param progress         0..1
     * @param startTimeMillis  as reported by RS (epoch millis, unit not verified)
     * @param rejected         number of task items flagged REJECTED
     * @param noneFound        number of task items flagged NONE_FOUND (missing resource)
     * @param locked           number of task items flagged LOCKED
     */
    record Task(String id, String kind, String resource, long amount, String state, double progress,
                long startTimeMillis, int rejected, int noneFound, int locked) {
    }
}
