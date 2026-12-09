package dev.ccc.stevesmcp.mod;

import dev.ccc.stevesmcp.core.port.ModInfo;
import dev.ccc.stevesmcp.core.port.Page;
import dev.ccc.stevesmcp.core.port.ServerInfo;
import dev.ccc.stevesmcp.core.port.ServerReader;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import net.minecraft.SharedConstants;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.fml.ModList;
import net.neoforged.neoforgespi.language.IModInfo;

/** Reads the server for core. Called on the server thread only. */
public final class NeoForgeServerReader implements ServerReader {

    /** Integrations later milestones add. Only ModList is consulted here, never the mod's classes. */
    private static final List<String> INTEGRATION_MOD_IDS = List.of("ae2", "refinedstorage", "minecolonies",
            "ftbteams", "ftbchunks", "ftbquests", "mekanism");

    private final MinecraftServer server;
    private final long startNanos = System.nanoTime();

    public NeoForgeServerReader(MinecraftServer server) {
        this.server = server;
    }

    @Override
    public ServerInfo serverInfo() {
        List<ServerInfo.DimensionTick> dimensions = new ArrayList<>();
        for (ServerLevel level : server.getAllLevels()) {
            long[] times = server.getTickTime(level.dimension());
            double mspt = 0;
            if (times != null && times.length > 0) {
                long sum = 0;
                for (long t : times) {
                    sum += t;
                }
                mspt = (double) sum / times.length / 1_000_000.0;
            }
            double budget = level.tickRateManager().millisecondsPerTick();
            double tps = 1000.0 / Math.max(mspt, budget);
            dimensions.add(new ServerInfo.DimensionTick(level.dimension().location().toString(), tps, mspt));
        }
        dimensions.sort(Comparator.comparing(ServerInfo.DimensionTick::dimension));
        ModList mods = ModList.get();
        List<String> integrations = INTEGRATION_MOD_IDS.stream().filter(mods::isLoaded).toList();
        return new ServerInfo(
                SharedConstants.getCurrentVersion().getName(),
                versionOf("neoforge"),
                versionOf(StevesMcpMod.MOD_ID),
                (System.nanoTime() - startNanos) / 1_000_000_000L,
                server.getPlayerCount(),
                server.getMaxPlayers(),
                dimensions,
                integrations);
    }

    @Override
    public Page<ModInfo> listMods(String search, int offset, int limit) {
        String needle = search == null ? "" : search.strip().toLowerCase(Locale.ROOT);
        List<ModInfo> hits = ModList.get().getMods().stream()
                .filter(mod -> needle.isEmpty() || mod.getModId().toLowerCase(Locale.ROOT).contains(needle)
                        || mod.getDisplayName().toLowerCase(Locale.ROOT).contains(needle))
                .sorted(Comparator.comparing(IModInfo::getModId))
                .map(mod -> new ModInfo(mod.getModId(), mod.getDisplayName(), mod.getVersion().toString()))
                .toList();
        return Page.of(hits, offset, limit);
    }

    private static String versionOf(String modId) {
        return ModList.get().getModContainerById(modId)
                .map(container -> container.getModInfo().getVersion().toString())
                .orElse("unknown");
    }
}
