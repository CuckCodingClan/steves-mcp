package dev.ccc.stevesmcp.mod.integration.flux;

import dev.ccc.stevesmcp.core.port.Skipped;
import dev.ccc.stevesmcp.core.port.flux.FluxReader;
import dev.ccc.stevesmcp.core.tool.BlockPosition;
import dev.ccc.stevesmcp.core.tool.ToolNotAvailableException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import sonar.fluxnetworks.api.device.IFluxDevice;
import sonar.fluxnetworks.common.connection.FluxNetwork;
import sonar.fluxnetworks.common.device.TileFluxDevice;

/**
 * Reads Flux Networks on the server thread: networks from the existing network manager (never created, see
 * {@link FluxManager}), blocks only in loaded chunks. Passwords and member lists are never read.
 */
final class NeoForgeFluxReader implements FluxReader {

    private final MinecraftServer server;

    NeoForgeFluxReader(MinecraftServer server) {
        this.server = Objects.requireNonNull(server, "server");
    }

    @Override
    public List<NetworkSummary> networks() {
        List<NetworkSummary> out = new ArrayList<>();
        for (FluxNetwork n : FluxManager.networks(server)) {
            try {
                if (n.isValid()) {
                    out.add(FluxMapping.summary(n));
                }
            } catch (RuntimeException | LinkageError e) {
                Skipped.one(e);
            }
        }
        return out;
    }

    @Override
    public Optional<NetworkDetail> network(int id, int cap) {
        FluxNetwork n = FluxManager.network(server, id);
        if (n == null) {
            return Optional.empty();
        }
        List<Connection> connections = new ArrayList<>();
        boolean complete = true;
        int seen = 0;
        for (IFluxDevice d : n.getAllConnections()) {
            if (seen++ >= cap) {
                complete = false;
                break;
            }
            try {
                connections.add(FluxMapping.connection(d));
            } catch (RuntimeException | LinkageError e) {
                Skipped.one(e);
            }
        }
        return Optional.of(new NetworkDetail(FluxMapping.summary(n), connections, complete));
    }

    @Override
    public PositionLookup networkAt(BlockPosition pos) {
        ServerLevel level = level(pos);
        BlockPos bp = new BlockPos(pos.x(), pos.y(), pos.z());
        if (!level.isLoaded(bp)) {
            return new PositionLookup(Status.NOT_LOADED, -1);
        }
        BlockEntity be = level.getBlockEntity(bp);
        if (!(be instanceof TileFluxDevice device)) {
            return new PositionLookup(Status.NOT_FLUX, -1);
        }
        int id = device.getNetworkID();
        if (id <= 0 || FluxManager.network(server, id) == null) {
            return new PositionLookup(Status.NOT_CONNECTED, -1);
        }
        return new PositionLookup(Status.FOUND, id);
    }

    private ServerLevel level(BlockPosition pos) {
        ResourceLocation id = ResourceLocation.tryParse(pos.dimension());
        ServerLevel level = id == null ? null : server.getLevel(ResourceKey.create(Registries.DIMENSION, id));
        if (level == null) {
            throw new ToolNotAvailableException("unknown dimension: " + pos.dimension());
        }
        return level;
    }
}
