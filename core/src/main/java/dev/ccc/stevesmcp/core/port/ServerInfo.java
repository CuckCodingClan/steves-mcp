package dev.ccc.stevesmcp.core.port;

import java.util.List;

/**
 * Snapshot of the server for {@code server_info}.
 *
 * @param integrations mod ids of the optional integrations that are active (empty in M1)
 */
public record ServerInfo(
        String minecraftVersion,
        String neoforgeVersion,
        String modVersion,
        long uptimeSeconds,
        int playerCount,
        int maxPlayers,
        List<DimensionTick> dimensions,
        List<String> integrations) {

    /** Tick speed of one dimension: ticks per second (capped at the tick rate) and milliseconds per tick. */
    public record DimensionTick(String dimension, double tps, double mspt) {
    }

    public ServerInfo {
        dimensions = List.copyOf(dimensions);
        integrations = List.copyOf(integrations);
    }
}
