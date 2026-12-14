package dev.ccc.stevesmcp.mod.integration.energy;

import dev.ccc.stevesmcp.core.tool.ToolGroup;
import dev.ccc.stevesmcp.core.tool.energy.EnergyTools;
import dev.ccc.stevesmcp.mod.Integration;
import net.minecraft.server.MinecraftServer;

/** {@code energy_overview}; always on. Mekanism and AE2 are read through optional probes. */
public final class EnergyIntegration implements Integration {
    public String requiredModId() { return null; }

    public ToolGroup create(MinecraftServer server) {
        return new EnergyTools(new EnergyScanEngine(server, EnergyProbes.create()));
    }
}
