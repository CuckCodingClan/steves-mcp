package dev.ccc.stevesmcp.mod.integration.energy;

import dev.ccc.stevesmcp.core.port.Skipped;
import dev.ccc.stevesmcp.core.port.energy.EnergyReader;
import dev.ccc.stevesmcp.core.tool.*;
import dev.ccc.stevesmcp.mod.storage.Budget;
import dev.ccc.stevesmcp.mod.storage.StorageAccess;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;

/** Bounded walk over the loaded block entities in range, same rules as the storage search. Never loads chunks. */
final class EnergyScanEngine implements EnergyReader {
    static final int MAX_BLOCK_ENTITIES = 4096, MAX_ENTRIES = 2000;
    private final MinecraftServer server;
    private final EnergyProbes.Created probes;

    EnergyScanEngine(MinecraftServer server, EnergyProbes.Created probes) {
        this.server = server;
        this.probes = probes;
    }

    public BlockPosition playerPosition(String player) {
        var online = server.getPlayerList().getPlayerByName(player);
        if (online == null) throw new ToolNotAvailableException("Player is not online; check list_players");
        return StorageAccess.position(online.serverLevel(), online.blockPosition());
    }

    public Scan scan(BlockPosition center, int radius) {
        var level = server.getLevel(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(center.dimension())));
        if (level == null) throw new ToolNotAvailableException("Unknown dimension; check server_info");
        var origin = new BlockPos(center.x(), center.y(), center.z());
        if (level.isOutsideBuildHeight(origin)) throw new ToolArgException("y is outside the dimension's build height");
        if (level.getChunkSource().getChunkNow(origin.getX() >> 4, origin.getZ() >> 4) == null) {
            return new Scan(false, List.of(), List.of(), List.of(), 0, 0, 0, null, 0);
        }
        var budget = new Budget();
        var acc = new EnergyAccumulator(level, budget, MAX_ENTRIES);
        int visited = 0, unloaded = 0, blockEntities = 0;
        walk:
        for (var cp : chunks(origin, radius)) {
            if (!budget.take()) break;
            visited++;
            var chunk = level.getChunkSource().getChunkNow(cp.x, cp.z);
            if (chunk == null) { unloaded++; continue; }
            for (var be : chunk.getBlockEntities().values()) {
                if (!budget.take()) break walk;
                if (be.isRemoved()) continue;
                double d2 = be.getBlockPos().distSqr(origin);
                if (d2 > (double) radius * radius) continue;
                if (blockEntities == MAX_BLOCK_ENTITIES) { budget.truncate("block_entities"); break walk; }
                blockEntities++;
                try {
                    inspect(level, be, Math.sqrt(d2), acc);
                } catch (RuntimeException | LinkageError e) { Skipped.one(e); }
            }
        }
        var failed = new TreeSet<>(probes.failed());
        failed.addAll(acc.failed);
        return new Scan(true, acc.entries(), acc.flux, List.copyOf(failed), visited, unloaded, blockEntities,
                budget.reason(), budget.elapsedMillis());
    }

    private void inspect(ServerLevel level, BlockEntity be, double distance, EnergyAccumulator acc) {
        String block = StorageAccess.block(be);
        if (block.startsWith("fluxnetworks:")) { acc.flux(be, block, distance); return; }
        boolean claimed = false;
        for (var probe : probes.probes()) {
            try {
                for (var hit : probe.identify(level, be)) {
                    claimed |= hit.claimsBlock();
                    acc.add(hit, be, block, distance);
                }
            } catch (RuntimeException | LinkageError e) { acc.failed.add(probe.source()); Skipped.one(e); }
        }
        if (claimed || !StorageAccess.nearbyLoaded(level, be.getBlockPos())) return;
        IEnergyStorage fe = firstFe(level, be);
        if (fe == null || fe.getMaxEnergyStored() <= 0) return;
        acc.add(new EnergyProbe.Hit(be, "fe", fe.getEnergyStored(), fe.getMaxEnergyStored(), fe.canExtract(),
                fe.canReceive(), false, true), be, block, distance);
    }

    private static IEnergyStorage firstFe(ServerLevel level, BlockEntity be) {
        var p = be.getBlockPos();
        var state = be.getBlockState();
        var found = level.getCapability(Capabilities.EnergyStorage.BLOCK, p, state, be, null);
        if (found != null) return found;
        for (Direction d : Direction.values()) {
            found = level.getCapability(Capabilities.EnergyStorage.BLOCK, p, state, be, d);
            if (found != null) return found;
        }
        return null;
    }

    private static List<ChunkPos> chunks(BlockPos center, int radius) {
        var result = new ArrayList<ChunkPos>();
        for (int x = (center.getX() - radius) >> 4; x <= (center.getX() + radius) >> 4; x++) {
            for (int z = (center.getZ() - radius) >> 4; z <= (center.getZ() + radius) >> 4; z++) result.add(new ChunkPos(x, z));
        }
        int x = center.getX() >> 4, z = center.getZ() >> 4;
        result.sort(Comparator.comparingInt(cp -> (cp.x - x) * (cp.x - x) + (cp.z - z) * (cp.z - z)));
        return result;
    }
}
