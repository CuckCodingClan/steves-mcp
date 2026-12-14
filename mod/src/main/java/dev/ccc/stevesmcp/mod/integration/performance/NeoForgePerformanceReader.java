package dev.ccc.stevesmcp.mod.integration.performance;

import dev.ccc.stevesmcp.core.port.performance.PerformanceReader;
import dev.ccc.stevesmcp.core.port.performance.TickReport;
import dev.ccc.stevesmcp.core.port.performance.TopCounts;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.fml.ModList;

/**
 * Counts loaded entities, block entities and chunks per dimension. Server thread only. Never loads a chunk: it walks
 * the chunk holders that already exist and takes their ticking chunk if there is one. The scan has a total time
 * budget (shared fairly between dimensions) and an item cap; when either is hit the dimension is reported
 * incomplete.
 */
public final class NeoForgePerformanceReader implements PerformanceReader {

    static final long TOTAL_BUDGET_NANOS = 40_000_000L;
    static final long ITEM_CAP = 300_000L;

    private final MinecraftServer server;

    public NeoForgePerformanceReader(MinecraftServer server) {
        this.server = server;
    }

    @Override
    public TickReport tickReport() {
        List<ServerLevel> levels = new ArrayList<>();
        server.getAllLevels().forEach(levels::add);
        levels.sort(java.util.Comparator.comparing(l -> l.dimension().location().toString()));
        long start = System.nanoTime();
        long[] items = {0};
        String[] reason = {null};
        List<TickReport.Dimension> dims = new ArrayList<>();
        List<TickReport.ChunkLoad> chunks = new ArrayList<>();
        for (int i = 0; i < levels.size(); i++) {
            long deadline = start + TOTAL_BUDGET_NANOS * (i + 1) / levels.size();
            dims.add(scan(levels.get(i), deadline, items, reason, chunks));
        }
        TickReport.Spark spark = null;
        if (ModList.get().isLoaded("spark")) {
            spark = SparkStats.read();
        }
        return new TickReport(dims, TopCounts.topChunks(chunks, TopCounts.LIMIT), reason[0], spark);
    }

    private TickReport.Dimension scan(ServerLevel level, long deadline, long[] items, String[] reason,
                                      List<TickReport.ChunkLoad> chunkOut) {
        String id = level.dimension().location().toString();
        Map<String, Long> entityTypes = new HashMap<>();
        Map<String, Long> beTypes = new HashMap<>();
        Long2IntOpenHashMap entityPerChunk = new Long2IntOpenHashMap();
        Long2IntOpenHashMap bePerChunk = new Long2IntOpenHashMap();
        long entityTotal = 0;
        long beTotal = 0;
        boolean complete = true;
        for (Entity e : level.getAllEntities()) {
            if (over(deadline, items, reason)) {
                complete = false;
                break;
            }
            entityTotal++;
            entityTypes.merge(String.valueOf(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType())), 1L, Long::sum);
            entityPerChunk.addTo(e.chunkPosition().toLong(), 1);
        }
        for (ChunkHolder holder : level.getChunkSource().chunkMap.getChunks()) {
            if (!complete) {
                break;
            }
            LevelChunk chunk = holder.getTickingChunk();
            if (chunk == null) {
                continue;
            }
            for (BlockEntity be : chunk.getBlockEntities().values()) {
                if (over(deadline, items, reason)) {
                    complete = false;
                    break;
                }
                beTotal++;
                beTypes.merge(String.valueOf(BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(be.getType())), 1L, Long::sum);
                bePerChunk.addTo(chunk.getPos().toLong(), 1);
            }
        }
        Long2ObjectOpenHashMap<int[]> merged = new Long2ObjectOpenHashMap<>();
        bePerChunk.long2IntEntrySet().forEach(en -> merged.computeIfAbsent(en.getLongKey(), k -> new int[2])[0] = en.getIntValue());
        entityPerChunk.long2IntEntrySet().forEach(en -> merged.computeIfAbsent(en.getLongKey(), k -> new int[2])[1] = en.getIntValue());
        List<TickReport.ChunkLoad> local = new ArrayList<>(merged.size());
        merged.long2ObjectEntrySet().forEach(en -> local.add(new TickReport.ChunkLoad(id,
                ChunkPos.getX(en.getLongKey()), ChunkPos.getZ(en.getLongKey()), en.getValue()[0], en.getValue()[1])));
        chunkOut.addAll(TopCounts.topChunks(local, TopCounts.LIMIT));
        long[] times = server.getTickTime(level.dimension());
        double mspt = 0;
        if (times != null && times.length > 0) {
            long sum = 0;
            for (long t : times) {
                sum += t;
            }
            mspt = (double) sum / times.length / 1_000_000.0;
        }
        double tps = 1000.0 / Math.max(mspt, level.tickRateManager().millisecondsPerTick());
        return new TickReport.Dimension(id, tps, mspt, level.getChunkSource().getLoadedChunksCount(),
                level.players().size(), entityTotal, TopCounts.top(entityTypes, TopCounts.LIMIT), beTotal,
                TopCounts.top(beTypes, TopCounts.LIMIT), complete);
    }

    private static boolean over(long deadline, long[] items, String[] reason) {
        if (++items[0] > ITEM_CAP) {
            reason[0] = "budget";
            return true;
        }
        if ((items[0] & 255) == 0 && System.nanoTime() > deadline) {
            reason[0] = "time";
            return true;
        }
        return false;
    }
}
