package dev.ccc.stevesmcp.mod.integration.ftb;

import dev.ccc.stevesmcp.core.tool.ToolGroup;
import dev.ccc.stevesmcp.core.tool.ftb.FtbChunksTools;
import dev.ccc.stevesmcp.mod.Integration;
import net.minecraft.server.MinecraftServer;
import org.jetbrains.annotations.Nullable;

/** {@code ftb_claim_at}, {@code ftb_team_claims}. Needs FTB Chunks (and with it FTB Teams). */
public final class FtbChunksIntegration implements Integration {

    @Override
    public @Nullable String requiredModId() {
        return "ftbchunks";
    }

    @Override
    public ToolGroup create(MinecraftServer server) {
        return new FtbChunksTools(new FtbChunksData(server));
    }
}
