package dev.ccc.stevesmcp.mod;

import com.mojang.logging.LogUtils;
import dev.ccc.stevesmcp.core.McpService;
import dev.ccc.stevesmcp.core.McpVersion;
import dev.ccc.stevesmcp.core.config.ConfigLoader;
import dev.ccc.stevesmcp.core.config.McpConfig;
import net.minecraft.server.MinecraftServer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import org.slf4j.Logger;

/**
 * Starts the MCP server when the game server has started and stops it when the game server stops. Keep this
 * class thin: the logic lives in {@code core}.
 *
 * <p>It also loads in a game client, where the events fire for the integrated server. A failure to start (port in
 * use, bad config) is logged and never crashes the game.
 */
@Mod(StevesMcpMod.MOD_ID)
public final class StevesMcpMod {

    public static final String MOD_ID = "stevesmcp";
    private static final Logger LOGGER = LogUtils.getLogger();

    private McpService service;

    public StevesMcpMod() {
        NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, event -> start(event.getServer()));
        NeoForge.EVENT_BUS.addListener(ServerStoppingEvent.class, event -> stop());
    }

    private synchronized void start(MinecraftServer server) {
        stop();
        try {
            var configDir = FMLPaths.CONFIGDIR.get().resolve(MOD_ID);
            McpConfig config = ConfigLoader.loadConfig(configDir.resolve(ConfigLoader.CONFIG_FILE));
            if (!config.shouldStart(server.isDedicatedServer())) {
                return;
            }
            service = McpService.start(config, configDir, FMLPaths.GAMEDIR.get().resolve("logs"),
                    Integrations.createAll(server),
                    new NeoForgeGameThread(server), McpVersion.current());
        } catch (Exception | LinkageError e) {
            LOGGER.error("Steve's MCP could not start; the game continues without it", e);
        }
    }

    private synchronized void stop() {
        if (service == null) {
            return;
        }
        try {
            service.close();
        } catch (Exception e) {
            LOGGER.warn("Steve's MCP did not stop cleanly", e);
        } finally {
            service = null;
        }
    }
}
