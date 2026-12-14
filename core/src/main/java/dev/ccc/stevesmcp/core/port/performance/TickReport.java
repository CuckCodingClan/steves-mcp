package dev.ccc.stevesmcp.core.port.performance;

import java.util.List;

/**
 * One snapshot of server load. All counts are of loaded things only. A scan that hit its budget says so in
 * {@code truncatedReason} and the counts are then lower bounds.
 *
 * @param truncatedReason null when every loaded entity, block entity and chunk was counted
 * @param spark           null when spark is not loaded or not ready
 */
public record TickReport(List<Dimension> dimensions, List<ChunkLoad> topChunks, String truncatedReason,
                         Spark spark) {

    public TickReport {
        dimensions = List.copyOf(dimensions);
        topChunks = List.copyOf(topChunks);
    }

    /** A count of one registry type, e.g. {@code minecraft:pig} or {@code minecraft:chest}. */
    public record TypeCount(String type, long count) {
    }

    /**
     * @param topEntities       up to 10 entity types, most numerous first
     * @param topBlockEntities  up to 10 block entity types, most numerous first
     * @param complete          false when the scan of this dimension was cut by the budget
     */
    public record Dimension(String dimension, double tps, double mspt, int loadedChunks, int players,
                            long entityTotal, List<TypeCount> topEntities,
                            long blockEntityTotal, List<TypeCount> topBlockEntities, boolean complete) {
        public Dimension {
            topEntities = List.copyOf(topEntities);
            topBlockEntities = List.copyOf(topBlockEntities);
        }
    }

    /** Entities and block entities in one chunk. */
    public record ChunkLoad(String dimension, int chunkX, int chunkZ, int blockEntities, int entities) {
        public long total() {
            return (long) blockEntities + entities;
        }
    }

    /**
     * Statistics from the spark mod's public API. Any field may be null when spark has no data yet.
     *
     * @param tps         ticks per second over 10 s, 1 min, 5 min
     * @param mspt        tick duration percentiles over 10 s and 1 min
     * @param cpuProcess  this JVM's CPU use (0..1) over 10 s, 1 min, 15 min
     * @param cpuSystem   the whole machine's CPU use (0..1) over 10 s, 1 min, 15 min
     */
    public record Spark(Windows tps, List<MsptWindow> mspt, Windows cpuProcess,
                        Windows cpuSystem) {
        public Spark {
            mspt = List.copyOf(mspt);
        }
    }

    /** Three values for three windows, for example {@code 10s, 1m, 5m}. */
    public record Windows(double w1, double w2, double w3) {
    }

    /** MSPT over one window, in milliseconds. */
    public record MsptWindow(String window, double mean, double median, double p95, double p99, double max) {
    }
}
