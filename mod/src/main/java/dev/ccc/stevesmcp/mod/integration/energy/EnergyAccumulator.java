package dev.ccc.stevesmcp.mod.integration.energy;

import dev.ccc.stevesmcp.core.port.energy.EnergyReader.*;
import dev.ccc.stevesmcp.mod.storage.Budget;
import dev.ccc.stevesmcp.mod.storage.StorageAccess;
import java.util.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Collects hits; one entry per identity, positioned at the nearest member seen. */
final class EnergyAccumulator {
    private static final class Seen {
        EnergyProbe.Hit hit; String block; dev.ccc.stevesmcp.core.tool.BlockPosition pos; double distance; int members;
    }

    final List<Flux> flux = new ArrayList<>();
    final Set<String> failed = new TreeSet<>();
    private final ServerLevel level;
    private final Budget budget;
    private final int maxEntries;
    private final Map<Object, Seen> seen = new IdentityHashMap<>();
    private final List<Seen> order = new ArrayList<>();

    EnergyAccumulator(ServerLevel level, Budget budget, int maxEntries) {
        this.level = level; this.budget = budget; this.maxEntries = maxEntries;
    }

    void flux(BlockEntity be, String block, double distance) {
        if (flux.size() >= 500) { budget.truncate("flux"); return; }
        flux.add(new Flux(block, StorageAccess.position(level, be.getBlockPos()), distance));
    }

    void add(EnergyProbe.Hit hit, BlockEntity be, String block, double distance) {
        var found = seen.get(hit.identity());
        var at = StorageAccess.position(level, be.getBlockPos());
        if (found == null) {
            if (order.size() >= maxEntries) { budget.truncate("entries"); return; }
            found = new Seen();
            found.hit = hit; found.block = block; found.pos = at; found.distance = distance;
            seen.put(hit.identity(), found);
            order.add(found);
        } else if (distance < found.distance) {
            found.block = block; found.pos = at; found.distance = distance;
        }
        found.members++;
    }

    List<Entry> entries() {
        var out = new ArrayList<Entry>();
        for (var s : order) {
            var h = s.hit;
            out.add(new Entry(s.pos, s.block, s.distance, h.source(), h.storedFe(), h.capacityFe(), h.canExtract(),
                    h.canReceive(), h.storage(), s.members));
        }
        return out;
    }
}
