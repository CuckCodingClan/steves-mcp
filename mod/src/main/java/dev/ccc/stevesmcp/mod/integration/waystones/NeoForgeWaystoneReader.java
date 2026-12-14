package dev.ccc.stevesmcp.mod.integration.waystones;

import dev.ccc.stevesmcp.core.port.Skipped;
import dev.ccc.stevesmcp.core.port.waystones.WaystoneReader;
import dev.ccc.stevesmcp.core.tool.BlockPosition;
import dev.ccc.stevesmcp.core.tool.ToolNotAvailableException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;
import net.blay09.mods.waystones.api.WaystoneVisibility;
import net.blay09.mods.waystones.core.WaystoneManagerImpl;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Reads the Waystones 21.1.41 server list ({@code WaystoneManagerImpl}, saved data {@code "waystones"} in the
 * overworld) without creating it: {@code DimensionDataStorage.get} with a factory whose constructor refuses, instead
 * of the mod's own {@code WaystoneManagerImpl.get(server)}, which is a get-or-create. Player activation data
 * ({@code PlayerWaystoneManager}) is never touched.
 */
final class NeoForgeWaystoneReader implements WaystoneReader {
    static final String DATA_NAME = "waystones";
    static final int MAX_WAYSTONES = 10_000;
    private static final SavedData.Factory<WaystoneManagerImpl> LOAD_ONLY = new SavedData.Factory<>(
            () -> { throw new IllegalStateException("waystone data must not be created by a read"); },
            WaystoneManagerImpl::read, null);

    private final MinecraftServer server;

    NeoForgeWaystoneReader(MinecraftServer server) {
        this.server = server;
    }

    @Override
    public BlockPosition playerPosition(String player) {
        ServerPlayer online = server.getPlayerList().getPlayerByName(player);
        if (online == null) throw new ToolNotAvailableException("Player is not online; check list_players");
        var p = online.blockPosition();
        return new BlockPosition(online.serverLevel().dimension().location().toString(), p.getX(), p.getY(), p.getZ());
    }

    @Override
    public Snapshot waystones() {
        WaystoneManagerImpl manager = server.overworld().getDataStorage().get(LOAD_ONLY, DATA_NAME);
        if (manager == null) return new Snapshot(List.of(), false);
        List<WaystoneReader.Waystone> out = new ArrayList<>();
        Iterator<net.blay09.mods.waystones.api.Waystone> it = manager.getWaystones().iterator();
        while (it.hasNext()) {
            if (out.size() >= MAX_WAYSTONES) return new Snapshot(out, true);
            net.blay09.mods.waystones.api.Waystone w = it.next();
            try {
                WaystoneReader.Waystone row = map(w);
                if (row != null) out.add(row);
            } catch (RuntimeException | LinkageError e) {
                Skipped.one(e);
            }
        }
        return new Snapshot(out, false);
    }

    /** Null for waystones that are not standing anywhere right now (transient, e.g. picked up). */
    private WaystoneReader.Waystone map(net.blay09.mods.waystones.api.Waystone w) {
        if (!w.isValid() || w.isTransient()) return null;
        boolean global = w.getVisibility() == WaystoneVisibility.GLOBAL;
        var pos = w.getPos();
        return new WaystoneReader.Waystone(w.getWaystoneUid().toString(), w.getName().getString(),
                w.getWaystoneType().toString(), w.getDimension().location().toString(),
                pos.getX(), pos.getY(), pos.getZ(), global, global ? ownerName(w) : null);
    }

    /** The stored owner name, else the name of the owner if online; never the profile cache (it records access). */
    private String ownerName(net.blay09.mods.waystones.api.Waystone w) {
        String stored = w.getOwnerUsername();
        if (stored != null && !stored.isBlank()) return stored;
        UUID uid = w.getOwnerUid();
        if (uid == null) return null;
        ServerPlayer online = server.getPlayerList().getPlayer(uid);
        return online == null ? null : online.getGameProfile().getName();
    }
}
