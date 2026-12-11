package dev.ccc.stevesmcp.mod.storage;

import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import net.minecraft.server.MinecraftServer;
import net.neoforged.fml.ModList;

/**
 * Each lambda body is the only place that names an optional-mod probe class. HotSpot resolves it when the
 * lambda runs, which only happens after the mod check, so the probe (and the mod classes it imports) is not
 * loaded when its mod is absent. The return type of every lambda is the mod-free StorageProbe interface.
 */
public final class StorageProbes {
    private record Entry(String kind, String mod, Function<MinecraftServer, StorageProbe> create) {}
    private static final List<Entry> ALL = List.of(
            new Entry("ae2", "ae2", server -> new dev.ccc.stevesmcp.mod.integration.ae2.Ae2StorageProbe()),
            new Entry("controller", "functionalstorage", server -> new DrawerControllerProbe(true)),
            new Entry("qio", "mekanism", server -> new dev.ccc.stevesmcp.mod.integration.mekanism.QioStorageProbe()),
            new Entry("rs", "refinedstorage", server -> new dev.ccc.stevesmcp.mod.integration.refinedstorage.RsStorageProbe(server)),
            new Entry("controller", "sophisticatedstorage", server -> new DrawerControllerProbe(false)));

    public record Created(List<StorageProbe> probes, List<String> failed) {}

    public static Created create(MinecraftServer server) {
        var probes = new ArrayList<StorageProbe>();
        var failed = new ArrayList<String>();
        for (Entry entry : ALL) {
            if (!ModList.get().isLoaded(entry.mod())) continue;
            try {
                probes.add(entry.create().apply(server));
            } catch (Exception | LinkageError e) {
                failed.add(entry.kind());
                LogUtils.getLogger().warn("Storage probe for {} is unavailable", entry.mod(), e);
            }
        }
        return new Created(List.copyOf(probes), List.copyOf(failed));
    }
}
