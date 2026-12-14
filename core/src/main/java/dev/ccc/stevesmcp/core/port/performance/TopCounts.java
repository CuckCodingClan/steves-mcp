package dev.ccc.stevesmcp.core.port.performance;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/** Stable top-N selection shared by the reader and the tool (most first, ties by id / position). */
public final class TopCounts {

    public static final int LIMIT = 10;

    private TopCounts() {
    }

    /** The {@code n} largest entries: count descending, then type id ascending. */
    public static List<TickReport.TypeCount> top(Map<String, ? extends Number> counts, int n) {
        List<TickReport.TypeCount> all = new ArrayList<>(counts.size());
        for (Map.Entry<String, ? extends Number> e : counts.entrySet()) {
            all.add(new TickReport.TypeCount(e.getKey(), e.getValue().longValue()));
        }
        all.sort(Comparator.comparingLong(TickReport.TypeCount::count).reversed()
                .thenComparing(TickReport.TypeCount::type));
        return List.copyOf(all.subList(0, Math.min(n, all.size())));
    }

    /** The {@code n} busiest chunks: total descending, then dimension, chunk x, chunk z ascending. */
    public static List<TickReport.ChunkLoad> topChunks(List<TickReport.ChunkLoad> chunks, int n) {
        List<TickReport.ChunkLoad> all = new ArrayList<>(chunks);
        all.sort(Comparator.comparingLong(TickReport.ChunkLoad::total).reversed()
                .thenComparing(TickReport.ChunkLoad::dimension)
                .thenComparingInt(TickReport.ChunkLoad::chunkX)
                .thenComparingInt(TickReport.ChunkLoad::chunkZ));
        return List.copyOf(all.subList(0, Math.min(n, all.size())));
    }
}
