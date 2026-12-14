package dev.ccc.stevesmcp.mod.integration.world;

import dev.ccc.stevesmcp.core.port.world.EventBuffer;
import dev.ccc.stevesmcp.core.port.world.OwnershipProvider;
import dev.ccc.stevesmcp.mod.integration.colonies.ColonyOwnership;
import dev.ccc.stevesmcp.mod.integration.ftb.FtbOwnership;
import java.util.ArrayList;
import java.util.List;
import net.neoforged.fml.ModList;
import dev.ccc.stevesmcp.core.tool.ToolGroup;
import dev.ccc.stevesmcp.core.tool.world.LogTail;
import dev.ccc.stevesmcp.core.tool.world.WorldTools;
import dev.ccc.stevesmcp.mod.Integration;
import java.nio.file.Path;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.ServerChatEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.AdvancementEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import org.jetbrains.annotations.Nullable;

/** Players, registries, world state, blocks, entities, log, events and recipes; always on. */
public final class WorldIntegration implements Integration {

    /** Listeners are registered once per JVM; the buffer they feed is replaced at each server start. */
    private static volatile EventBuffer current = new EventBuffer();
    private static boolean registered;
    private static MinecraftServer recipeServer;
    private static RecipeIndex recipes;

    @Override
    public @Nullable String requiredModId() {
        return null;
    }

    @Override
    public ToolGroup create(MinecraftServer server) {
        EventBuffer buffer = new EventBuffer();
        current = buffer;
        registerListeners();
        Path log = FMLPaths.GAMEDIR.get().resolve("logs").resolve("latest.log");
        // Production creation is called from ServerStartedEvent, after recipes and tags are ready.
        if (recipeServer != server) {
            RecipeIndex index = new RecipeIndex();
            index.rebuild(server);
            recipes = index;
            recipeServer = server;
        }
        List<OwnershipProvider> owners = new ArrayList<>();
        // Provider classes touch the optional mods' APIs: only loaded behind these checks.
        if (ModList.get().isLoaded("ftbchunks")) {
            owners.add(new FtbOwnership(server));
        }
        if (ModList.get().isLoaded("minecolonies")) {
            owners.add(new ColonyOwnership(server));
        }
        return new WorldTools(new NeoForgeWorldReader(server, recipes, owners), buffer, new LogTail(log));
    }

    /** Recipes that make {@code item}, from the same snapshot as get_recipes (check_craft). Server thread. */
    public static dev.ccc.stevesmcp.core.port.world.WorldReader.RecipePage findRecipes(MinecraftServer server,
                                                                                       String item, int limit) {
        if (recipeServer != server || recipes == null) {
            RecipeIndex index = new RecipeIndex();
            index.rebuild(server);
            recipes = index;
            recipeServer = server;
        }
        return recipes.find(item, null, 0, limit);
    }

    private static synchronized void registerListeners() {
        if (registered) {
            return;
        }
        registered = true;
        NeoForge.EVENT_BUS.addListener(WorldIntegration::onChat);
        NeoForge.EVENT_BUS.addListener(WorldIntegration::onJoin);
        NeoForge.EVENT_BUS.addListener(WorldIntegration::onLeave);
        NeoForge.EVENT_BUS.addListener(WorldIntegration::onDeath);
        NeoForge.EVENT_BUS.addListener(WorldIntegration::onAdvancement);
        NeoForge.EVENT_BUS.addListener(WorldIntegration::onDatapackSync);
        NeoForge.EVENT_BUS.addListener(WorldIntegration::onStopped);
    }

    private static void onDatapackSync(OnDatapackSyncEvent event) {
        // In NeoForge 21.1 this also fires for individual player joins. Null means the post-reload
        // broadcast: PlayerList.reloadResources posts it after MinecraftServer installs the new resources.
        if (event.getPlayer() == null && event.getPlayerList().getServer() == recipeServer) {
            recipes.rebuild(recipeServer);
        }
    }

    private static void onStopped(ServerStoppedEvent event) {
        if (event.getServer() == recipeServer) {
            recipeServer = null;
            recipes = null;
        }
    }

    private static void onChat(ServerChatEvent event) {
        current.publish("chat", event.getPlayer().getGameProfile().getName(), event.getRawText());
    }

    private static void onJoin(PlayerEvent.PlayerLoggedInEvent event) {
        current.publish("join", event.getEntity().getGameProfile().getName(), "");
    }

    private static void onLeave(PlayerEvent.PlayerLoggedOutEvent event) {
        current.publish("leave", event.getEntity().getGameProfile().getName(), "");
    }

    private static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            current.publish("death", player.getGameProfile().getName(),
                    event.getSource().getLocalizedDeathMessage(player).getString());
        }
    }

    private static void onAdvancement(AdvancementEvent.AdvancementEarnEvent event) {
        String id = event.getAdvancement().id().toString();
        if (event.getEntity() instanceof ServerPlayer player && !id.startsWith("minecraft:recipes/")) {
            current.publish("advancement", player.getGameProfile().getName(), id);
        }
    }
}
