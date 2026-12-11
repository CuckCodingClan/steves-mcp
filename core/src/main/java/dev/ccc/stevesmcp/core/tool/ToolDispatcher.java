package dev.ccc.stevesmcp.core.tool;

import dev.ccc.stevesmcp.core.GameThread;
import dev.ccc.stevesmcp.core.audit.AuditEntry;
import dev.ccc.stevesmcp.core.audit.AuditLog;
import dev.ccc.stevesmcp.core.port.Skipped;
import io.modelcontextprotocol.json.McpJsonDefaults;
import io.modelcontextprotocol.spec.McpSchema;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeoutException;

/**
 * Runs one tool call: concurrency limit, argument check, the read on the game thread with a timeout, the JSON
 * answer and the audit line. Failures become MCP error results; nothing here throws to the transport.
 */
public final class ToolDispatcher {

    public static final String BUSY = "the server is busy: too many calls at once, try again shortly";

    private final ToolCatalog catalog;
    private final GameThread gameThread;
    private final AuditLog audit;
    private final Duration timeout;
    private final Semaphore inFlight;
    private final Clock clock;

    public ToolDispatcher(ToolCatalog catalog, GameThread gameThread, AuditLog audit, Duration timeout,
                          int maxConcurrentCalls) {
        this(catalog, gameThread, audit, timeout, maxConcurrentCalls, Clock.systemUTC());
    }

    public ToolDispatcher(ToolCatalog catalog, GameThread gameThread, AuditLog audit, Duration timeout,
                          int maxConcurrentCalls, Clock clock) {
        this.catalog = catalog;
        this.gameThread = gameThread;
        this.audit = audit;
        this.timeout = timeout;
        this.inFlight = new Semaphore(maxConcurrentCalls);
        this.clock = clock;
    }

    public McpSchema.CallToolResult call(ToolDescriptor tool, Map<String, Object> arguments) {
        return call(tool, arguments, null, null);
    }

    public McpSchema.CallToolResult call(ToolDescriptor tool, Map<String, Object> arguments, String remote,
                                         String session) {
        Map<String, Object> args = arguments == null ? Map.of() : arguments;
        long start = System.nanoTime();
        if (!inFlight.tryAcquire()) {
            return finish(tool, args, start, AuditEntry.REFUSED, BUSY, true, remote, session);
        }
        try {
            ToolArgs checked = ToolArgs.of(args, tool);
            ToolGroup group = catalog.groupFor(tool.name())
                    .orElseThrow(() -> new IllegalStateException("no tool group for " + tool.name()));
            Map<String, Object> answer = group.needsGameThread(tool.name())
                    ? gameThread.call(() -> run(group, tool, checked), timeout) : run(group, tool, checked);
            String json = McpJsonDefaults.getMapper().writeValueAsString(answer);
            return finish(tool, args, start, AuditEntry.OK, json, false, remote, session);
        } catch (ToolArgException | ToolNotAvailableException e) {
            return finish(tool, args, start, AuditEntry.ERROR, e.getMessage(), true, remote, session);
        } catch (TimeoutException e) {
            return finish(tool, args, start, AuditEntry.TIMEOUT,
                    "the game did not answer within " + timeout.toMillis() + " ms", true, remote, session);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return finish(tool, args, start, AuditEntry.ERROR, "the call was interrupted", true, remote, session);
        } catch (Exception | LinkageError e) {
            String id = java.util.UUID.randomUUID().toString().substring(0, 8);
            System.getLogger(ToolDispatcher.class.getName()).log(System.Logger.Level.WARNING,
                    "Tool " + tool.name() + " failed (id " + id + ")", e);
            return finish(tool, args, start, AuditEntry.ERROR,
                    "internal error, see server log (id " + id + ")", true, remote, session);
        } finally {
            inFlight.release();
        }
    }

    private McpSchema.CallToolResult finish(ToolDescriptor tool, Map<String, Object> args, long startNanos,
                                            String outcome, String text, boolean isError, String remote, String session) {
        long millis = (System.nanoTime() - startNanos) / 1_000_000;
        try {
            audit.append(new AuditEntry(clock.instant(), tool.name(), args, millis, outcome,
                    text.getBytes(StandardCharsets.UTF_8).length, remote, session));
        } catch (RuntimeException e) {
            // An audit failure must not turn a read into an error; JsonlAuditLog already logs it.
        }
        return McpSchema.CallToolResult.builder().addTextContent(text).isError(isError).build();
    }

    /** Runs on the game thread unless the group explicitly opts this tool out. */
    private Map<String, Object> run(ToolGroup group, ToolDescriptor tool, ToolArgs args) {
        Skipped.take(); // start this call at 0
        Map<String, Object> answer = group.call(tool.name(), args);
        int skipped = Skipped.take();
        if (skipped > 0) {
            answer = new LinkedHashMap<>(answer);
            answer.put("skipped", skipped);
        }
        return answer;
    }
}
