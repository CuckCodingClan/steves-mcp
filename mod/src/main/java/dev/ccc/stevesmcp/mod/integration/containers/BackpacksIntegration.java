package dev.ccc.stevesmcp.mod.integration.containers;

import dev.ccc.stevesmcp.core.tool.ToolGroup;
import dev.ccc.stevesmcp.core.tool.containers.BackpackTools;
import dev.ccc.stevesmcp.mod.Integration;
import net.minecraft.server.MinecraftServer;
import org.jetbrains.annotations.Nullable;

/** {@code read_backpack}; on when Sophisticated Backpacks is loaded. */
public final class BackpacksIntegration implements Integration {

    @Override
    public @Nullable String requiredModId() {
        return "sophisticatedbackpacks";
    }

    @Override
    public ToolGroup create(MinecraftServer server) {
        return new BackpackTools(new SophisticatedBackpackReader(server));
    }
}
