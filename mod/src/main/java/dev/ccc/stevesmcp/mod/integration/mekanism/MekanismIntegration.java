package dev.ccc.stevesmcp.mod.integration.mekanism;

import dev.ccc.stevesmcp.core.tool.ToolGroup;
import dev.ccc.stevesmcp.core.tool.mekanism.MekanismTools;
import dev.ccc.stevesmcp.mod.Integration;
import net.minecraft.server.MinecraftServer;
import org.jetbrains.annotations.Nullable;

/** {@code mek_read_block}, {@code mek_qio_info}, {@code mek_qio_items}; on when Mekanism is loaded. */
public final class MekanismIntegration implements Integration {

    @Override
    public @Nullable String requiredModId() {
        return "mekanism";
    }

    @Override
    public ToolGroup create(MinecraftServer server) {
        return new MekanismTools(new NeoForgeMekanismReader(server));
    }
}
