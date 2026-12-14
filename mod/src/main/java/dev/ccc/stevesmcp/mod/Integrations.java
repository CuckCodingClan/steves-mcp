package dev.ccc.stevesmcp.mod;

import com.mojang.logging.LogUtils;
import dev.ccc.stevesmcp.core.tool.ToolGroup;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.server.MinecraftServer;
import net.neoforged.fml.ModList;
import org.slf4j.Logger;

/** The registry of tool groups. To add a group, add one line to {@link #ALL}. */
public final class Integrations {

    private static final Logger LOGGER = LogUtils.getLogger();

    /**
     * One line per group, keep alphabetical (by group). Write {@code Foo::new} where {@code Foo} implements
     * {@link Integration}; the supplier keeps the integration class from being instantiated before its mod check.
     */
    public static final List<Supplier<Integration>> ALL = List.of(
            dev.ccc.stevesmcp.mod.integration.ae2.Ae2Integration::new,
            dev.ccc.stevesmcp.mod.integration.containers.BackpacksIntegration::new,
            dev.ccc.stevesmcp.mod.integration.colonies.ColoniesIntegration::new,
            dev.ccc.stevesmcp.mod.integration.containers.ContainersIntegration::new,
            dev.ccc.stevesmcp.mod.integration.crafting.CraftingIntegration::new,
            dev.ccc.stevesmcp.mod.integration.energy.EnergyIntegration::new,
            dev.ccc.stevesmcp.mod.integration.flux.FluxIntegration::new,
            dev.ccc.stevesmcp.mod.integration.ftb.FtbChunksIntegration::new,
            dev.ccc.stevesmcp.mod.integration.ftb.FtbQuestsIntegration::new,
            dev.ccc.stevesmcp.mod.integration.ftb.FtbTeamsIntegration::new,
            dev.ccc.stevesmcp.mod.integration.mekanism.MekanismIntegration::new,
            dev.ccc.stevesmcp.mod.integration.performance.PerformanceIntegration::new,
            dev.ccc.stevesmcp.mod.integration.refinedstorage.RefinedStorageIntegration::new,
            ServerIntegration::new,
            dev.ccc.stevesmcp.mod.integration.storage.StorageSearchIntegration::new,
            dev.ccc.stevesmcp.mod.integration.waystones.WaystonesIntegration::new,
            dev.ccc.stevesmcp.mod.integration.world.WorldIntegration::new
    );

    /** Mod ids of the integrations created by the last {@link #createAll}; read by {@code server_info}. */
    private static volatile List<String> activeModIds = List.of();

    private Integrations() {
    }

    /**
     * Mod ids of the optional integrations that are active. Empty until {@link #createAll} has run. Always-on
     * groups have no mod id and are not listed.
     */
    public static List<String> activeModIds() {
        return activeModIds;
    }

    /**
     * Creates the tool groups of every integration whose mod is loaded. An integration that fails (exception or
     * linkage error) is logged and skipped; the others still load.
     */
    public static List<ToolGroup> createAll(MinecraftServer server) {
        return createAll(server, ALL, ModList.get()::isLoaded);
    }

    static List<ToolGroup> createAll(MinecraftServer server, List<Supplier<Integration>> all,
                                     java.util.function.Predicate<String> isLoaded) {
        List<ToolGroup> groups = new ArrayList<>();
        List<String> modIds = new ArrayList<>();
        for (Supplier<Integration> supplier : all) {
            String modId = null;
            try {
                Integration integration = supplier.get();
                modId = integration.requiredModId();
                if (modId != null && !isLoaded.test(modId)) {
                    continue;
                }
                groups.add(integration.create(server));
                if (modId != null) {
                    modIds.add(modId);
                }
            } catch (Exception | LinkageError e) {
                LOGGER.error("Steve's MCP integration {} failed and is skipped",
                        modId == null ? "(always-on)" : modId, e);
            }
        }
        activeModIds = List.copyOf(modIds);
        return List.copyOf(groups);
    }
}
