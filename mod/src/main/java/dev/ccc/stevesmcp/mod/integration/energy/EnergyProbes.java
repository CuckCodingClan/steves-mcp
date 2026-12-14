package dev.ccc.stevesmcp.mod.integration.energy;

import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.neoforged.fml.ModList;

/** Each lambda names an optional-mod probe class; it only runs after the mod check, so nothing loads early. */
final class EnergyProbes {
    private record Entry(String source, String mod, Supplier<EnergyProbe> create) {}
    private static final List<Entry> ALL = List.of(
            new Entry("ae2", "ae2", () -> new dev.ccc.stevesmcp.mod.integration.ae2.Ae2EnergyProbe()),
            new Entry("mekanism", "mekanism",
                    () -> new dev.ccc.stevesmcp.mod.integration.mekanism.MekanismEnergyProbe()));

    record Created(List<EnergyProbe> probes, List<String> failed) {}

    static Created create() {
        var probes = new ArrayList<EnergyProbe>();
        var failed = new ArrayList<String>();
        for (Entry entry : ALL) {
            if (!ModList.get().isLoaded(entry.mod())) continue;
            try {
                probes.add(entry.create().get());
            } catch (Exception | LinkageError e) {
                failed.add(entry.source());
                LogUtils.getLogger().warn("Energy probe for {} is unavailable", entry.mod(), e);
            }
        }
        return new Created(List.copyOf(probes), List.copyOf(failed));
    }
}
