package dev.ccc.stevesmcp.mod.integration.colonies;

import dev.ccc.stevesmcp.core.tool.ToolGroup;
import dev.ccc.stevesmcp.core.tool.colonies.ColoniesTools;
import dev.ccc.stevesmcp.mod.Integration;
import net.minecraft.server.MinecraftServer;
import org.jetbrains.annotations.Nullable;

/** The MineColonies tools; on only when {@code minecolonies} is loaded. No MineColonies types in this class. */
public final class ColoniesIntegration implements Integration {

    @Override
    public @Nullable String requiredModId() {
        return "minecolonies";
    }

    @Override
    public ToolGroup create(MinecraftServer server) {
        return new ColoniesTools(new MineColoniesReader(server));
    }
}
