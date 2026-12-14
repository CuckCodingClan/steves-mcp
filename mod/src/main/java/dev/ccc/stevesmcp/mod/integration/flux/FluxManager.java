package dev.ccc.stevesmcp.mod.integration.flux;

import dev.ccc.stevesmcp.core.tool.ToolNotAvailableException;
import java.lang.reflect.Field;
import java.util.Collection;
import net.minecraft.server.MinecraftServer;
import sonar.fluxnetworks.common.connection.FluxNetwork;
import sonar.fluxnetworks.common.connection.FluxNetworkData;

/**
 * Access to Flux Networks' network manager without creating it. {@code FluxNetworkData.getInstance()} is a
 * get-or-create on the overworld's saved data, so this class first reads the private static {@code data} field
 * (Flux Networks 8.0.0) and only then uses the static getters, which return the existing instance.
 */
final class FluxManager {

    private static final Field DATA = dataField();

    private FluxManager() {
    }

    private static Field dataField() {
        try {
            Field f = FluxNetworkData.class.getDeclaredField("data");
            f.setAccessible(true);
            return f;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /**
     * True when the manager already exists. If the field cannot be read (a renamed field in a later Flux version),
     * falls back to "exists once the server has ticked": Flux's own server tick handler creates it on the first
     * tick, so the getter creates nothing after that.
     */
    static boolean ready(MinecraftServer server) {
        if (DATA != null) {
            try {
                return DATA.get(null) != null;
            } catch (ReflectiveOperationException | RuntimeException e) {
                // fall through
            }
        }
        return server.getTickCount() > 0;
    }

    private static void requireReady(MinecraftServer server) {
        if (!ready(server)) {
            throw new ToolNotAvailableException("Flux Networks has not loaded its networks yet; try again in a "
                    + "few seconds");
        }
    }

    static Collection<FluxNetwork> networks(MinecraftServer server) {
        requireReady(server);
        return FluxNetworkData.getAllNetworks();
    }

    /** The network, or null when the id does not exist. */
    static FluxNetwork network(MinecraftServer server, int id) {
        requireReady(server);
        FluxNetwork network = FluxNetworkData.getNetwork(id);
        return network.isValid() ? network : null;
    }
}
