package dev.ccc.stevesmcp.mod.integration.storage;

import dev.ccc.stevesmcp.core.port.Skipped;
import dev.ccc.stevesmcp.core.port.storage.StorageSearchReader;
import dev.ccc.stevesmcp.core.tool.*;
import dev.ccc.stevesmcp.mod.storage.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;

final class StorageSearchEngine implements StorageSearchReader {
    private final MinecraftServer server;
    private final StorageProbes.Created probes;

    StorageSearchEngine(MinecraftServer server, StorageProbes.Created probes) {
        this.server = server;
        this.probes = probes;
    }

    public BlockPosition playerPosition(String player) {
        var online = server.getPlayerList().getPlayerByName(player);
        if (online == null) throw new ToolNotAvailableException("Player is not online; check list_players");
        return StorageAccess.position(online.serverLevel(), online.blockPosition());
    }

    public Scan scan(BlockPosition center, int radius, Query query, String kind) {
        var level = server.getLevel(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(center.dimension())));
        if (level == null) throw new ToolNotAvailableException("Unknown dimension; check server_info");
        var origin = at(center);
        if (level.isOutsideBuildHeight(origin)) throw new ToolArgException("y is outside the dimension's build height");
        if (level.getChunkSource().getChunkNow(origin.getX() >> 4, origin.getZ() >> 4) == null) {
            return new Scan(false, List.of(), List.of(), List.of(), List.of(), 0, 0, 0, null, 0, 0, false);
        }
        var matcher = query == null ? null : ItemMatcher.of(query);
        var budget = new Budget();
        var state = new StorageScanState(level, probes, matcher, kind, budget);
        var chunks = chunks(origin, radius);
        int visited = 0, unloaded = 0, blockEntities = 0;
        walk:
        for (var cp : chunks) {
            if (!budget.take()) break;
            visited++;
            var chunk = level.getChunkSource().getChunkNow(cp.x, cp.z);
            if (chunk == null) { unloaded++; continue; }
            for (var be : chunk.getBlockEntities().values()) {
                if (!budget.take()) break walk;
                if (be.isRemoved()) continue;
                var p = be.getBlockPos();
                double d2 = p.distSqr(origin);
                if (d2 > radius * radius) continue;
                if (blockEntities == 4096) { budget.truncate("block_entities"); break walk; }
                blockEntities++;
                try {
                    state.inspect(be, Math.sqrt(d2));
                } catch (RuntimeException | LinkageError e) { Skipped.one(e); }
            }
        }
        return state.finish(visited, unloaded, blockEntities);
    }

    static BlockPos at(BlockPosition p) { return new BlockPos(p.x(), p.y(), p.z()); }

    private static List<ChunkPos> chunks(BlockPos center, int radius) {
        var result = new ArrayList<ChunkPos>();
        for (int x = (center.getX() - radius) >> 4; x <= (center.getX() + radius) >> 4; x++) {
            for (int z = (center.getZ() - radius) >> 4; z <= (center.getZ() + radius) >> 4; z++) {
                result.add(new ChunkPos(x, z));
            }
        }
        int x = center.getX() >> 4, z = center.getZ() >> 4;
        result.sort(Comparator.comparingInt(cp -> (cp.x - x) * (cp.x - x) + (cp.z - z) * (cp.z - z)));
        return result;
    }
}
