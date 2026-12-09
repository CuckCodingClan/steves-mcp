package dev.ccc.stevesmcp.core.tool;

import dev.ccc.stevesmcp.core.GameThread;
import dev.ccc.stevesmcp.core.audit.AuditEntry;
import dev.ccc.stevesmcp.core.audit.AuditLog;
import dev.ccc.stevesmcp.core.port.ModInfo;
import dev.ccc.stevesmcp.core.port.Page;
import dev.ccc.stevesmcp.core.port.Readers;
import dev.ccc.stevesmcp.core.port.ServerInfo;
import dev.ccc.stevesmcp.core.port.ServerReader;
import dev.ccc.stevesmcp.core.text.UntrustedText;
import io.modelcontextprotocol.json.McpJsonDefaults;
import io.modelcontextprotocol.spec.McpSchema;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeoutException;

/**
 * Runs one tool call: concurrency limit, argument check, the read on the game thread with a timeout, the JSON
 * answer and the audit line. Failures become MCP error results; nothing here throws to the transport.
 */
public final class ToolDispatcher {

    public static final String BUSY = "the server is busy: too many calls at once, try again shortly";

    private static final int MAX_NAME_LENGTH = 100;

    private final Readers readers;
    private final GameThread gameThread;
    private final AuditLog audit;
    private final Duration timeout;
    private final Semaphore inFlight;
    private final Clock clock;

    public ToolDispatcher(Readers readers, GameThread gameThread, AuditLog audit, Duration timeout,
                          int maxConcurrentCalls) {
        this(readers, gameThread, audit, timeout, maxConcurrentCalls, Clock.systemUTC());
    }

    public ToolDispatcher(Readers readers, GameThread gameThread, AuditLog audit, Duration timeout,
                          int maxConcurrentCalls, Clock clock) {
        this.readers = readers;
        this.gameThread = gameThread;
        this.audit = audit;
        this.timeout = timeout;
        this.inFlight = new Semaphore(maxConcurrentCalls);
        this.clock = clock;
    }

    public McpSchema.CallToolResult call(ToolDescriptor tool, Map<String, Object> arguments) {
        Map<String, Object> args = arguments == null ? Map.of() : arguments;
        long start = System.nanoTime();
        if (!inFlight.tryAcquire()) {
            return finish(tool, args, start, AuditEntry.REFUSED, BUSY, true);
        }
        try {
            ToolArgs checked = ToolArgs.of(args, tool);
            Map<String, Object> answer = gameThread.call(() -> run(tool, checked), timeout);
            String json = McpJsonDefaults.getMapper().writeValueAsString(answer);
            return finish(tool, args, start, AuditEntry.OK, json, false);
        } catch (ToolArgException e) {
            return finish(tool, args, start, AuditEntry.ERROR, e.getMessage(), true);
        } catch (TimeoutException e) {
            return finish(tool, args, start, AuditEntry.TIMEOUT,
                    "the game did not answer within " + timeout.toMillis() + " ms", true);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return finish(tool, args, start, AuditEntry.ERROR, "the call was interrupted", true);
        } catch (Exception e) {
            return finish(tool, args, start, AuditEntry.ERROR,
                    "tool failed: " + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()), true);
        } finally {
            inFlight.release();
        }
    }

    private McpSchema.CallToolResult finish(ToolDescriptor tool, Map<String, Object> args, long startNanos,
                                            String outcome, String text, boolean isError) {
        long millis = (System.nanoTime() - startNanos) / 1_000_000;
        try {
            audit.append(new AuditEntry(clock.instant(), tool.name(), args, millis, outcome,
                    text.getBytes(StandardCharsets.UTF_8).length));
        } catch (RuntimeException e) {
            // An audit failure must not turn a read into an error; JsonlAuditLog already logs it.
        }
        return McpSchema.CallToolResult.builder().addTextContent(text).isError(isError).build();
    }

    /** Runs on the game thread. */
    private Map<String, Object> run(ToolDescriptor tool, ToolArgs args) {
        return switch (tool.name()) {
            case "server_info" -> serverInfo(server());
            case "list_mods" -> listMods(server(), args);
            default -> throw new IllegalStateException("no handler for tool " + tool.name());
        };
    }

    private ServerReader server() {
        return readers.server().orElseThrow(() -> new IllegalStateException("no server reader registered"));
    }

    static Map<String, Object> serverInfo(ServerReader reader) {
        ServerInfo info = reader.serverInfo();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("minecraft_version", info.minecraftVersion());
        out.put("neoforge_version", info.neoforgeVersion());
        out.put("mod_version", info.modVersion());
        out.put("uptime_seconds", info.uptimeSeconds());
        out.put("player_count", info.playerCount());
        out.put("max_players", info.maxPlayers());
        List<Map<String, Object>> dims = new ArrayList<>();
        for (ServerInfo.DimensionTick d : info.dimensions()) {
            Map<String, Object> dim = new LinkedHashMap<>();
            dim.put("dimension", d.dimension());
            dim.put("tps", round(d.tps()));
            dim.put("mspt", round(d.mspt()));
            dims.add(dim);
        }
        out.put("dimensions", dims);
        out.put("integrations", info.integrations());
        return out;
    }

    static Map<String, Object> listMods(ServerReader reader, ToolArgs args) {
        String search = args.optionalString("search", "", 64).strip().toLowerCase(Locale.ROOT);
        int offset = args.optionalInt("offset", 0, 0, Integer.MAX_VALUE);
        int limit = args.optionalInt("limit", ToolCatalog.DEFAULT_LIMIT, 1, ToolCatalog.MAX_LIMIT);
        Page<ModInfo> page = reader.listMods(search, offset, limit);
        List<Map<String, Object>> items = new ArrayList<>();
        for (ModInfo mod : page.items()) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", mod.id());
            item.put("name", UntrustedText.clean(mod.name(), MAX_NAME_LENGTH));
            item.put("version", UntrustedText.clean(mod.version(), MAX_NAME_LENGTH));
            items.add(item);
        }
        return pageAnswer(items, page);
    }

    /** The common page shape: items, total, offset, has_more. Mod names are player-controllable text. */
    static Map<String, Object> pageAnswer(List<Map<String, Object>> items, Page<?> page) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("items", items);
        out.put("total", page.total());
        out.put("offset", page.offset());
        out.put("has_more", page.hasMore());
        out.put("untrusted", true);
        return out;
    }

    private static double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
