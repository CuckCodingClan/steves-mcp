package dev.ccc.stevesmcp.core;

import dev.ccc.stevesmcp.core.audit.JsonlAuditLog;
import dev.ccc.stevesmcp.core.config.ConfigLoader;
import dev.ccc.stevesmcp.core.config.McpConfig;
import dev.ccc.stevesmcp.core.tool.ToolGroup;

import java.nio.file.Path;
import java.util.List;

/**
 * What the mod calls: load config and token from {@code <configDir>/stevesmcp/}, open the audit log in
 * {@code <logsDir>/stevesmcp-audit.jsonl}, start the server. Close it when the game server stops.
 */
public final class McpService implements AutoCloseable {

    private static final System.Logger LOG = System.getLogger(McpService.class.getName());

    private final McpCore core;
    private final McpConfig config;

    private McpService(McpCore core, McpConfig config) {
        this.core = core;
        this.config = config;
    }

    /** @throws dev.ccc.stevesmcp.core.config.ConfigException if the config is invalid */
    public static McpService start(Path configDir, Path logsDir, List<ToolGroup> groups, GameThread gameThread,
                                   String modVersion) throws Exception {
        Path dir = configDir.resolve("stevesmcp");
        return start(ConfigLoader.loadConfig(dir.resolve(ConfigLoader.CONFIG_FILE)), dir, logsDir,
                groups, gameThread, modVersion);
    }

    /** Starts with already loaded config, so the mod can decide whether to start before loading the token. */
    public static McpService start(McpConfig config, Path configDir, Path logsDir, List<ToolGroup> groups,
                                   GameThread gameThread, String modVersion) throws Exception {
        return start(config, ConfigLoader.loadToken(configDir.resolve(ConfigLoader.TOKEN_FILE)),
                new JsonlAuditLog(logsDir.resolve("stevesmcp-audit.jsonl")), groups, gameThread, modVersion);
    }

    /** Starts with explicit settings (tests, ephemeral port). */
    public static McpService start(McpConfig config, String token, dev.ccc.stevesmcp.core.audit.AuditLog audit,
                                   List<ToolGroup> groups, GameThread gameThread, String modVersion) throws Exception {
        McpCore core = new McpCore(config, token, groups, gameThread, audit, modVersion);
        try {
            core.start();
        } catch (Exception e) {
            core.close();
            throw e;
        }
        LOG.log(System.Logger.Level.INFO, () -> "Steve's MCP listening on " + config.bind() + ":" + core.port()
                + config.path() + ", " + core.catalog().tools().size() + " tools, read-only");
        return new McpService(core, config);
    }

    public int port() {
        return core.port();
    }

    public McpConfig config() {
        return config;
    }

    public McpCore core() {
        return core;
    }

    @Override
    public void close() throws Exception {
        core.close();
    }
}
