package dev.ccc.stevesmcp.mod.integration.flux;

import dev.ccc.stevesmcp.core.tool.ToolGroup;
import dev.ccc.stevesmcp.core.tool.flux.FluxTools;
import dev.ccc.stevesmcp.mod.Integration;
import net.minecraft.server.MinecraftServer;
import org.jetbrains.annotations.Nullable;

/** {@code flux_list_networks}, {@code flux_network_info}; on when Flux Networks is loaded. */
public final class FluxIntegration implements Integration {

    @Override
    public @Nullable String requiredModId() {
        return "fluxnetworks";
    }

    @Override
    public ToolGroup create(MinecraftServer server) {
        return new FluxTools(new NeoForgeFluxReader(server));
    }
}
