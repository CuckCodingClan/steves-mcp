package dev.ccc.stevesmcp.mod.integration.waystones;

import dev.ccc.stevesmcp.core.tool.ToolGroup;
import dev.ccc.stevesmcp.core.tool.waystones.WaystoneTools;
import dev.ccc.stevesmcp.mod.Integration;
import net.minecraft.server.MinecraftServer;

/** {@code list_waystones}, {@code nearest_waystone}; present when Waystones is loaded. */
public final class WaystonesIntegration implements Integration {
    public static final String MOD_ID = "waystones";

    @Override
    public String requiredModId() {
        return MOD_ID;
    }

    @Override
    public ToolGroup create(MinecraftServer server) {
        return new WaystoneTools(new NeoForgeWaystoneReader(server));
    }
}
