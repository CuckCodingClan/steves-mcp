package dev.ccc.stevesmcp.mod.integration.colonies;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.savedata.IServerColonySaveData;
import dev.ccc.stevesmcp.core.port.Skipped;
import dev.ccc.stevesmcp.core.port.world.OwnershipProvider;
import dev.ccc.stevesmcp.core.tool.BlockPosition;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

/**
 * The MineColonies colony owning the chunk at a position. Uses the "get" save-data lookup (never creates data) and
 * only asks {@code isCoordInColony} for loaded chunks, because that call fetches the chunk. Only reachable behind
 * {@code ModList.isLoaded("minecolonies")}.
 */
public final class ColonyOwnership implements OwnershipProvider {

    private final MinecraftServer server;

    public ColonyOwnership(MinecraftServer server) {
        this.server = server;
    }

    @Override
    public Optional<Map<String, Object>> at(BlockPosition pos) {
        ResourceLocation id = ResourceLocation.tryParse(pos.dimension());
        ServerLevel level = id == null ? null : server.getLevel(ResourceKey.create(Registries.DIMENSION, id));
        if (level == null || !level.hasChunk(pos.x() >> 4, pos.z() >> 4)) {
            return Optional.empty();
        }
        IServerColonySaveData data = IServerColonySaveData.getSaveData(level);
        if (data == null) {
            return Optional.empty();
        }
        BlockPos bp = new BlockPos(pos.x(), pos.y(), pos.z());
        for (IColony colony : data.getColonies()) {
            try {
                if (colony.isCoordInColony(level, bp)) {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", colony.getID());
                    m.put("name", colony.getName());
                    m.put("owner", colony.getPermissions().getOwnerName());
                    Map<String, Object> out = new LinkedHashMap<>();
                    out.put("colony", m);
                    return Optional.of(out);
                }
            } catch (RuntimeException | LinkageError e) {
                Skipped.one(e);
            }
        }
        return Optional.empty();
    }
}
