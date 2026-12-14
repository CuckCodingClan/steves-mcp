package dev.ccc.stevesmcp.mod.integration.crafting;

import dev.ccc.stevesmcp.core.tool.ToolGroup;
import dev.ccc.stevesmcp.core.tool.crafting.CraftingTools;
import dev.ccc.stevesmcp.mod.Integration;
import net.minecraft.server.MinecraftServer;
import org.jetbrains.annotations.Nullable;

/** {@code check_craft}; always on. AE2 and RS stock is read only when those mods are loaded. */
public final class CraftingIntegration implements Integration {
    @Override
    public @Nullable String requiredModId() {
        return null;
    }

    @Override
    public ToolGroup create(MinecraftServer server) {
        return new CraftingTools(new NeoForgeCraftingReader(server));
    }
}
