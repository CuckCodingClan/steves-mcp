package dev.ccc.stevesmcp.core.port.waystones;

import dev.ccc.stevesmcp.core.tool.BlockPosition;
import java.util.List;
import java.util.Objects;

/**
 * Read-only view of the server's waystone list (Waystones mod). The reader never creates the waystone saved data
 * and never reads which player activated which waystone.
 */
public interface WaystoneReader {

    /** Position of an online player; throws {@code ToolNotAvailableException} when the player is not online. */
    BlockPosition playerPosition(String player);

    /** Every waystone the server knows that stands at its position, up to the reader's cap. */
    Snapshot waystones();

    /**
     * One waystone.
     *
     * @param id         the waystone's UUID as text
     * @param name       raw name as the owner wrote it (may be empty); the tool cleans it
     * @param typeId     waystone type id, e.g. {@code waystones:waystone}, {@code waystones:red_sharestone}
     * @param global     true when the waystone is visible to everyone without activating it
     * @param owner      owner name, only filled for global waystones (null otherwise or when unknown)
     */
    record Waystone(String id, String name, String typeId, String dimension, int x, int y, int z,
                    boolean global, String owner) {
        public Waystone {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(typeId, "typeId");
            Objects.requireNonNull(dimension, "dimension");
            name = name == null ? "" : name;
            if (!global) {
                owner = null;
            }
        }
    }

    /**
     * @param waystones the list (any order)
     * @param truncated true when the server knows more waystones than the reader's cap
     */
    record Snapshot(List<Waystone> waystones, boolean truncated) {
        public Snapshot {
            waystones = List.copyOf(waystones);
        }
    }
}
