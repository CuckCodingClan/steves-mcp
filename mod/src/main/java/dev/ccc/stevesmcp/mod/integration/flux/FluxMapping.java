package dev.ccc.stevesmcp.mod.integration.flux;

import dev.ccc.stevesmcp.core.port.Skipped;
import dev.ccc.stevesmcp.core.port.flux.FluxReader.Connection;
import dev.ccc.stevesmcp.core.port.flux.FluxReader.NetworkSummary;
import dev.ccc.stevesmcp.core.tool.BlockPosition;
import dev.ccc.stevesmcp.mod.Ids;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import sonar.fluxnetworks.api.device.IFluxDevice;
import sonar.fluxnetworks.api.network.NetworkMember;
import sonar.fluxnetworks.common.connection.FluxNetwork;
import sonar.fluxnetworks.common.connection.NetworkStatistics;
import sonar.fluxnetworks.common.device.TileFluxDevice;

/** Maps Flux Networks objects to the port records. Reads getters only. */
final class FluxMapping {

    /** At most this many loaded storages are summed for one network's capacity. */
    static final int STORAGE_CAP = 1000;

    private FluxMapping() {
    }

    static NetworkSummary summary(FluxNetwork n) {
        NetworkStatistics stats = n.getStatistics();
        String ownerId = n.getOwnerUUID().toString();
        NetworkMember owner = n.getMemberByUUID(n.getOwnerUUID());
        String ownerName = owner == null ? null : owner.getCachedName();
        long capacity = 0;
        int seen = 0;
        boolean complete = true;
        List<TileFluxDevice> storages = n.getLogicalDevices(FluxNetwork.STORAGE);
        for (TileFluxDevice storage : storages) {
            if (seen++ >= STORAGE_CAP) {
                complete = false;
                break;
            }
            try {
                capacity = saturatedAdd(capacity, storage.getMaxTransferLimit());
            } catch (RuntimeException | LinkageError e) {
                Skipped.one(e);
            }
        }
        return new NetworkSummary(n.getNetworkID(), n.getNetworkName(), n.getNetworkColor(), ownerId, ownerName,
                n.getSecurityLevel().name().toLowerCase(Locale.ROOT), n.getAllMembers().size(),
                n.getAllConnections().size(), stats.getConnectionCount(), stats.fluxPlugCount,
                stats.fluxPointCount, stats.fluxStorageCount, stats.fluxControllerCount, stats.totalEnergy,
                capacity, stats.totalBuffer, stats.energyInput, stats.energyOutput, stats.averageTickMicro,
                complete);
    }

    static Connection connection(IFluxDevice d) {
        GlobalPos gp = d.getGlobalPos();
        BlockPosition pos = new BlockPosition(gp.dimension().location().toString(), gp.pos().getX(),
                gp.pos().getY(), gp.pos().getZ());
        String type = d.getDeviceType().name().toLowerCase(Locale.ROOT);
        boolean loaded = d.isChunkLoaded();
        String block = null;
        Long capacity = null;
        // Only a live block entity answers these; Flux's phantom (unloaded) devices throw on getMaxTransferLimit.
        if (loaded && d instanceof TileFluxDevice tile) {
            block = Ids.id(BuiltInRegistries.BLOCK, tile.getBlockState().getBlock());
            if (d.getDeviceType().isStorage()) {
                capacity = tile.getMaxTransferLimit();
            }
        }
        String name = d.getCustomName();
        return new Connection(type, pos, loaded, block, name == null ? "" : name, d.getRawPriority(),
                d.getSurgeMode(), d.getRawLimit(), d.getDisableLimit(), d.getTransferChange(),
                d.getTransferBuffer(), capacity, d.isForcedLoading());
    }

    private static long saturatedAdd(long a, long b) {
        long r = a + b;
        return ((a ^ r) & (b ^ r)) < 0 ? Long.MAX_VALUE : r;
    }
}
