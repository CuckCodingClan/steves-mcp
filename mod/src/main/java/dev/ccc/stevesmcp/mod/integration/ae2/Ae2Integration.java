package dev.ccc.stevesmcp.mod.integration.ae2;

import dev.ccc.stevesmcp.core.tool.ToolGroup;
import dev.ccc.stevesmcp.core.tool.ae2.Ae2Tools;
import dev.ccc.stevesmcp.mod.Integration;
import net.minecraft.server.MinecraftServer;
import org.jetbrains.annotations.Nullable;

/** Applied Energistics 2 tools ({@code ae2_*}). Only active when the {@code ae2} mod is loaded. */
public final class Ae2Integration implements Integration {

    @Override
    public @Nullable String requiredModId() {
        return "ae2";
    }

    @Override
    public ToolGroup create(MinecraftServer server) {
        return new Ae2Tools(new Ae2NetworkReader(server));
    }
}
