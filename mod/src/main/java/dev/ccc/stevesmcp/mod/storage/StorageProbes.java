package dev.ccc.stevesmcp.mod.storage;

import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.server.MinecraftServer;
import net.neoforged.fml.ModList;

/** Lambdas defer optional probe class resolution until after the mod check. */
public final class StorageProbes {
    private record Entry(String kind, String mod, Supplier<StorageProbe> create) {}
    private static final List<Entry> ALL = List.of(
            new Entry("ae2", "ae2", () -> new dev.ccc.stevesmcp.mod.integration.ae2.Ae2StorageProbe()),
            new Entry("controller", "functionalstorage", () -> new DrawerControllerProbe(true)),
            new Entry("qio", "mekanism", () -> new dev.ccc.stevesmcp.mod.integration.mekanism.QioStorageProbe()),
            new Entry("rs", "refinedstorage", () -> new dev.ccc.stevesmcp.mod.integration.refinedstorage.RsStorageProbe()),
            new Entry("controller", "sophisticatedstorage", () -> new DrawerControllerProbe(false)));

    public record Created(List<StorageProbe> probes, List<String> failed) {}

    public static Created create(MinecraftServer server) {
        var probes = new ArrayList<StorageProbe>();
        var failed = new ArrayList<String>();
        for (Entry entry : ALL) {
            if (!ModList.get().isLoaded(entry.mod())) continue;
            try {
                probes.add(entry.create().get());
            } catch (Exception | LinkageError e) {
                failed.add(entry.kind());
                LogUtils.getLogger().warn("Storage probe for {} is unavailable", entry.mod(), e);
            }
        }
        return new Created(List.copyOf(probes), List.copyOf(failed));
    }
}
