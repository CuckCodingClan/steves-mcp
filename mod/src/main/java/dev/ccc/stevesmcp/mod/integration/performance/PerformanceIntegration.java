package dev.ccc.stevesmcp.mod.integration.performance;

import dev.ccc.stevesmcp.core.tool.ToolGroup;
import dev.ccc.stevesmcp.core.tool.performance.PerformanceTools;
import dev.ccc.stevesmcp.mod.Integration;
import net.minecraft.server.MinecraftServer;
import org.jetbrains.annotations.Nullable;

/** {@code tick_report}; always on. The spark section appears when spark is loaded. */
public final class PerformanceIntegration implements Integration {

    @Override
    public @Nullable String requiredModId() {
        return null;
    }

    @Override
    public ToolGroup create(MinecraftServer server) {
        return new PerformanceTools(new NeoForgePerformanceReader(server));
    }
}
