package dev.ccc.stevesmcp.mod.integration.ftb;

import dev.ccc.stevesmcp.core.tool.ToolGroup;
import dev.ccc.stevesmcp.core.tool.ftb.FtbTeamsTools;
import dev.ccc.stevesmcp.mod.Integration;
import net.minecraft.server.MinecraftServer;
import org.jetbrains.annotations.Nullable;

/** {@code ftb_list_teams}, {@code ftb_team}. Needs FTB Teams. */
public final class FtbTeamsIntegration implements Integration {

    @Override
    public @Nullable String requiredModId() {
        return "ftbteams";
    }

    @Override
    public ToolGroup create(MinecraftServer server) {
        return new FtbTeamsTools(new FtbTeamsData());
    }
}
