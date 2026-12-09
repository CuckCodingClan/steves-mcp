package dev.ccc.stevesmcp.core.port.containers;

import dev.ccc.stevesmcp.core.tool.BlockPosition;

import java.util.List;

/**
 * Reads containers through the game's item, fluid and energy capabilities. Implementations never load chunks,
 * never change anything and answer "not loaded" for positions in unloaded chunks. Counts are {@code long}.
 */
public interface ContainerReader {

    /** Upper bound of block entities one scan looks at, and of slots read from one container. */
    int MAX_BLOCK_ENTITIES = 2048;
    int MAX_SLOTS = 2048;

    /**
     * One block.
     *
     * @param side {@code down, up, north, south, west, east}, or null for "no side" (the unrestricted view)
     * @param full also read player-written stack names
     * @throws dev.ccc.stevesmcp.core.tool.ToolNotAvailableException unknown dimension, or no item, fluid or energy
     *                                                                capability at the position
     */
    Read read(BlockPosition pos, String side, boolean full);

    /**
     * Containers (blocks with an item handler) in loaded chunks within {@code radius} blocks of the centre, nearest
     * first. Aggregating blocks (drawer controllers, ...) are left out so nothing is counted twice. With a query
     * only containers holding a match are returned, each with the matching count.
     */
    Scan scan(BlockPosition center, int radius, ItemQuery query);

    /** The online player's block position; throws ToolNotAvailableException if not online. */
    BlockPosition playerPosition(String player);

    /** An item stack in a slot. {@code customName} is player-written text (null when absent or not asked for). */
    record StackView(int slot, String item, long count, long slotLimit, String customName) {
    }

    /** {@code fluid} is null for an empty tank. */
    record TankView(int tank, String fluid, long amount, long capacity) {
    }

    record EnergyView(long stored, long capacity) {
    }

    /**
     * @param slotCount     slots of the item handler, 0 when there is none
     * @param slotsReadCut  true when more than {@link #MAX_SLOTS} slots exist and only the first were read
     * @param side          the side whose view was read; null for the unrestricted view
     * @param aggregate     true for blocks that show the contents of other containers (drawer controllers)
     * @param energy        null when there is no energy capability
     */
    record View(String blockId, boolean aggregate, String side, int slotCount, boolean slotsReadCut,
                List<StackView> stacks, List<TankView> tanks, EnergyView energy) {
        public View {
            stacks = List.copyOf(stacks);
            tanks = List.copyOf(tanks);
        }
    }

    /** @param view null when not loaded */
    record Read(boolean loaded, View view) {
        public static Read notLoaded() {
            return new Read(false, null);
        }

        public static Read of(View view) {
            return new Read(true, view);
        }
    }

    /** What to look for; both null means no filter. At most one is set. {@code tag} has no leading '#'. */
    record ItemQuery(String item, String tag) {
        public static final ItemQuery ANY = new ItemQuery(null, null);

        public boolean isFilter() {
            return item != null || tag != null;
        }
    }

    /**
     * @param count matching items for a query, 0 without one
     */
    record Hit(int x, int y, int z, String blockId, int slotsUsed, int slotsTotal, long count, double distance) {
    }

    /**
     * @param scanned   block entities looked at
     * @param truncated true when the {@link #MAX_BLOCK_ENTITIES} limit stopped the scan (farther ones are missing)
     * @param hits      null when not loaded
     */
    record Scan(boolean loaded, List<Hit> hits, int scanned, boolean truncated) {
        public Scan {
            hits = hits == null ? List.of() : List.copyOf(hits);
        }

        public static Scan notLoaded() {
            return new Scan(false, List.of(), 0, false);
        }
    }
}
