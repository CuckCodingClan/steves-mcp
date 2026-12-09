package dev.ccc.stevesmcp.mod;

import dev.ccc.stevesmcp.core.tool.ToolGroup;
import net.minecraft.server.MinecraftServer;
import org.jetbrains.annotations.Nullable;

/**
 * Something that may contribute a {@link ToolGroup}.
 *
 * <p><b>Class-loading rule.</b> An integration for an optional mod must not mention that mod's classes anywhere
 * except inside {@link #create} or in classes that only {@link #create} reaches: no fields, parameters, return types,
 * supertypes, static initialisers or imports used by anything else in the integration class. The reader and the
 * {@link ToolGroup} you build there may reference the mod freely, because they are only loaded once
 * {@link #requiredModId} is known to be loaded. {@link Integrations} lists integrations through
 * {@code Supplier}s and calls {@link #create} only after the {@code ModList} check, so a missing mod never causes a
 * {@code NoClassDefFoundError}.
 */
public interface Integration {

    /** Mod id that must be loaded, or null for always-on groups. */
    @Nullable String requiredModId();

    /** Only called when requiredModId is loaded. Must not be reached otherwise (class loading!). */
    ToolGroup create(MinecraftServer server);
}
