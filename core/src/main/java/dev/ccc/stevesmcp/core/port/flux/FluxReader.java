package dev.ccc.stevesmcp.core.port.flux;

import dev.ccc.stevesmcp.core.tool.BlockPosition;
import java.util.List;
import java.util.Optional;

/**
 * Read access to Flux Networks' server-side network manager. Never creates a network or its saved data, never
 * returns passwords or member lists (only counts). Methods throw {@code ToolNotAvailableException} when the
 * network manager is not up yet.
 */
public interface FluxReader {

    /** Every network, in any order. */
    List<NetworkSummary> networks();

    /** One network with its connections (at most {@code cap} of them), or empty if the id does not exist. */
    Optional<NetworkDetail> network(int id, int cap);

    /** The network a Flux block at {@code pos} belongs to. Loads no chunk. */
    PositionLookup networkAt(BlockPosition pos);

    /**
     * @param security      {@code public}, {@code encrypted} or {@code private}
     * @param color         0xRRGGBB
     * @param ownerName     the owner's cached player name, null when unknown
     * @param connections   all connections, loaded and unloaded
     * @param storedFe      energy in loaded Flux storages (Flux's own statistic, refreshed every 20 ticks)
     * @param capacityFe    capacity of the loaded Flux storages
     * @param bufferFe      energy in the transfer buffers of loaded plugs, points and controllers
     * @param inputFePerTick  FE/t taken in by plugs, Flux's average over the last second
     * @param outputFePerTick FE/t given out by points, Flux's average over the last second
     * @param countsComplete  false when the per-type counts and capacity stopped at the reader's cap
     */
    record NetworkSummary(int id, String name, int color, String ownerId, String ownerName, String security,
                          int memberCount, int connections, int loadedConnections, int plugs, int points,
                          int storages, int controllers, long storedFe, long capacityFe, long bufferFe,
                          long inputFePerTick, long outputFePerTick, int averageTickMicros,
                          boolean countsComplete) {
    }

    /**
     * One device of a network.
     *
     * @param type             {@code plug}, {@code point}, {@code storage} or {@code controller}
     * @param block            block id, null when the chunk is not loaded
     * @param customName       player-written, empty when none
     * @param limit            the user-set transfer limit in FE/t
     * @param transferLastTick FE moved last tick (plugs: received, points: sent as a negative number, storage:
     *                         added minus removed)
     * @param bufferFe         buffer of a plug/point/controller, or the energy stored in a storage
     * @param capacityFe       storage capacity, null for other types and for unloaded storages
     */
    record Connection(String type, BlockPosition pos, boolean chunkLoaded, String block, String customName,
                      int priority, boolean surge, long limit, boolean limitDisabled, long transferLastTick,
                      long bufferFe, Long capacityFe, boolean forcedLoading) {
    }

    /** @param connectionsRead false when more connections exist than the cap allowed to read */
    record NetworkDetail(NetworkSummary summary, List<Connection> connections, boolean connectionsRead) {

        public NetworkDetail {
            connections = List.copyOf(connections);
        }
    }

    enum Status { FOUND, NOT_LOADED, NOT_FLUX, NOT_CONNECTED }

    /** @param networkId valid only for {@link Status#FOUND} */
    record PositionLookup(Status status, int networkId) {
    }
}
