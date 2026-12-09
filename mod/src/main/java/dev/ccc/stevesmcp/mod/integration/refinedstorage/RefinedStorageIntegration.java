package dev.ccc.stevesmcp.mod.integration.refinedstorage;

import dev.ccc.stevesmcp.core.tool.ToolGroup;
import dev.ccc.stevesmcp.core.tool.refinedstorage.RsTools;
import dev.ccc.stevesmcp.mod.Integration;
import net.minecraft.server.MinecraftServer;
import org.jetbrains.annotations.Nullable;

/** Refined Storage 2 tools; active only when {@code refinedstorage} is loaded. */
public final class RefinedStorageIntegration implements Integration {

    public static final String MOD_ID = "refinedstorage";

    @Override
    public @Nullable String requiredModId() {
        return MOD_ID;
    }

    @Override
    public ToolGroup create(MinecraftServer server) {
        return new RsTools(new RsNetworkReader(server));
    }
}
