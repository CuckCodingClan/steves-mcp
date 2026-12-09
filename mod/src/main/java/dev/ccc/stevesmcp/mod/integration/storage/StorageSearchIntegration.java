package dev.ccc.stevesmcp.mod.integration.storage;

import dev.ccc.stevesmcp.core.tool.ToolGroup;
import dev.ccc.stevesmcp.core.tool.storage.StorageTools;
import dev.ccc.stevesmcp.mod.Integration;
import dev.ccc.stevesmcp.mod.storage.StorageProbes;
import net.minecraft.server.MinecraftServer;

public final class StorageSearchIntegration implements Integration {
    public String requiredModId() { return null; }
    public ToolGroup create(MinecraftServer server) {
        return new StorageTools(new StorageSearchEngine(server, StorageProbes.create(server)));
    }
}
