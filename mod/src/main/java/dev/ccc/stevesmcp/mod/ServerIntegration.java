package dev.ccc.stevesmcp.mod;

import dev.ccc.stevesmcp.core.tool.ToolGroup;
import dev.ccc.stevesmcp.core.tool.server.ServerTools;
import net.minecraft.server.MinecraftServer;
import org.jetbrains.annotations.Nullable;

/** {@code server_info} and {@code list_mods}; always on. */
public final class ServerIntegration implements Integration {

    @Override
    public @Nullable String requiredModId() {
        return null;
    }

    @Override
    public ToolGroup create(MinecraftServer server) {
        return new ServerTools(new NeoForgeServerReader(server));
    }
}
