package dev.ccc.stevesmcp.mod.integration.containers;

import dev.ccc.stevesmcp.core.tool.ToolGroup;
import dev.ccc.stevesmcp.core.tool.containers.ContainersTools;
import dev.ccc.stevesmcp.mod.Integration;
import net.minecraft.server.MinecraftServer;
import org.jetbrains.annotations.Nullable;

/** {@code read_container}, {@code find_containers}, {@code find_item}; always on, capabilities only. */
public final class ContainersIntegration implements Integration {

    @Override
    public @Nullable String requiredModId() {
        return null;
    }

    @Override
    public ToolGroup create(MinecraftServer server) {
        return new ContainersTools(new NeoForgeContainerReader(server));
    }
}
