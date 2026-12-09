package dev.ccc.stevesmcp.mod.integration.storage;

import dev.ccc.stevesmcp.core.port.Skipped;
import dev.ccc.stevesmcp.core.port.containers.KnownAggregators;
import dev.ccc.stevesmcp.core.port.storage.StorageSearchReader.ContainerHit;
import dev.ccc.stevesmcp.core.tool.BlockPosition;
import dev.ccc.stevesmcp.mod.storage.*;
import java.util.*;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.items.IItemHandler;

/** Deliberately independent of NeoForgeContainerReader: just the item tally needed here. */
final class PlainContainerProbe {
    final List<ContainerHit> hits = new ArrayList<>();
    final Map<BlockPosition, BlockPosition> aliases = new HashMap<>();
    private final Map<IItemHandler, BlockPosition> seen = new IdentityHashMap<>();

    void read(ServerLevel level, BlockEntity be, double distance, ItemMatcher query, Budget budget) {
        var block = StorageAccess.block(be);
        if (KnownAggregators.isAggregator(block)) return;
        var p = be.getBlockPos();
        var canonical = StorageAccess.canonical(level, p);
        if (!p.equals(canonical)) {
            var right = StorageAccess.existing(level, canonical);
            if (right == null) return;
            be = right;
        }
        var pos = StorageAccess.position(level, canonical);
        if (aliases.containsKey(pos)) return;
        var handler = StorageAccess.handler(level, be, null);
        if (handler == null && StorageAccess.nearbyLoaded(level, canonical)) {
            for (var side : Direction.values()) {
                handler = StorageAccess.handler(level, be, side);
                if (handler != null) break;
            }
        }
        if (handler == null) return;
        var previous = seen.putIfAbsent(handler, pos);
        aliases.put(pos, previous == null ? pos : previous);
        if (previous != null) return;
        var count = tally(handler, query, budget);
        if (count.amount() > 0) hits.add(new ContainerHit(pos, block, count.amount(), distance));
    }

    static StorageProbe.Count tally(IItemHandler handler, ItemMatcher query, Budget budget) {
        return StorageAccess.tally(handler, query, budget);
    }
}
