package dev.ccc.stevesmcp.mod.integration.colonies;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.savedata.IServerColonySaveData;
import dev.ccc.stevesmcp.core.port.colonies.ColonyNotFoundException;
import dev.ccc.stevesmcp.core.port.colonies.ColonyReader.ColonyKey;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

/**
 * Finds colonies through the per-dimension save data with the "get" lookup ({@code getSaveData}), so reading never
 * creates save data for a dimension that has none (the colony manager's own lookups use "get or compute").
 */
final class ColonyLookup {

    private final MinecraftServer server;

    ColonyLookup(MinecraftServer server) {
        this.server = server;
    }

    /** All colonies, by dimension and then id. */
    List<IColony> all() {
        List<IColony> out = new ArrayList<>();
        for (ServerLevel level : server.getAllLevels()) {
            IServerColonySaveData data = IServerColonySaveData.getSaveData(level);
            if (data != null) {
                out.addAll(data.getColonies());
            }
        }
        out.sort(Comparator.comparing((IColony c) -> c.getDimension().location().toString())
                .thenComparingInt(IColony::getID));
        return out;
    }

    IColony find(ColonyKey key) {
        if (key.dimension() != null) {
            ResourceLocation id = ResourceLocation.tryParse(key.dimension());
            ServerLevel level = id == null ? null : server.getLevel(ResourceKey.create(Registries.DIMENSION, id));
            IServerColonySaveData data = level == null ? null : IServerColonySaveData.getSaveData(level);
            IColony colony = data == null ? null : data.getColony(key.id());
            if (colony == null) {
                throw new ColonyNotFoundException(key.id());
            }
            return colony;
        }
        List<IColony> found = new ArrayList<>();
        for (ServerLevel level : server.getAllLevels()) {
            IServerColonySaveData data = IServerColonySaveData.getSaveData(level);
            IColony colony = data == null ? null : data.getColony(key.id());
            if (colony != null) {
                found.add(colony);
            }
        }
        if (found.isEmpty()) {
            throw new ColonyNotFoundException(key.id());
        }
        if (found.size() > 1) {
            throw ColonyNotFoundException.ambiguous(key.id(),
                    found.stream().map(c -> c.getDimension().location().toString()).toList());
        }
        return found.get(0);
    }

    /** The colony's level, or null when that dimension is not loaded. */
    ServerLevel level(IColony colony) {
        ResourceKey<Level> dim = colony.getDimension();
        return server.getLevel(dim);
    }
}
