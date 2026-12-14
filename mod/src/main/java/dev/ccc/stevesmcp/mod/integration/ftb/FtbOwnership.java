package dev.ccc.stevesmcp.mod.integration.ftb;

import dev.ccc.stevesmcp.core.port.ftb.FtbChunksReader.ChunkClaim;
import dev.ccc.stevesmcp.core.port.world.OwnershipProvider;
import dev.ccc.stevesmcp.core.tool.BlockPosition;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.server.MinecraftServer;

/**
 * FTB Chunks claim of the chunk at a position, through {@link FtbChunksData#claimAt} (a map lookup; nothing is loaded
 * or created). Only reachable behind {@code ModList.isLoaded("ftbchunks")}.
 */
public final class FtbOwnership implements OwnershipProvider {

    private final FtbChunksData data;

    public FtbOwnership(MinecraftServer server) {
        this.data = new FtbChunksData(server);
    }

    @Override
    public Optional<Map<String, Object>> at(BlockPosition pos) {
        ChunkClaim claim = data.claimAt(pos.dimension(), pos.x() >> 4, pos.z() >> 4);
        if (!claim.claimed()) {
            return Optional.empty();
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("team", claim.team() == null ? null : claim.team().name());
        m.put("team_id", claim.team() == null ? null : claim.team().id());
        m.put("force_loaded", claim.forceLoaded());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("claim", m);
        return Optional.of(out);
    }
}
