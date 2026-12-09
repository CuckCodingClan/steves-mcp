package dev.ccc.stevesmcp.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.ccc.stevesmcp.core.audit.AuditEntry;
import dev.ccc.stevesmcp.core.audit.AuditLog;
import dev.ccc.stevesmcp.core.audit.JsonlAuditLog;
import dev.ccc.stevesmcp.core.tool.server.ServerTools;
import dev.ccc.stevesmcp.core.tool.ToolDispatcher;
import io.modelcontextprotocol.json.McpJsonDefaults;
import io.modelcontextprotocol.json.TypeRef;
import io.modelcontextprotocol.spec.McpSchema;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ToolDispatcherTest {

    private static String text(McpSchema.CallToolResult result) {
        return ((McpSchema.TextContent) result.content().get(0)).text();
    }

    /** Runs tasks on a separate thread and waits with CallAwaiter, like the mod's game thread does. */
    private static GameThread executorThread(ExecutorService executor) {
        return new GameThread() {
            @Override
            public <T> T call(Callable<T> task, Duration timeout) throws Exception {
                Future<T> future = executor.submit(task);
                return CallAwaiter.await(future, timeout);
            }
        };
    }

    @Test
    void auditLogWritesOneValidJsonLinePerCall(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("logs/stevesmcp-audit.jsonl");
        ToolDispatcher dispatcher = new ToolDispatcher(TestSupport.catalog(TestSupport.groups().get(0)), TestSupport.DIRECT,
                new JsonlAuditLog(file), Duration.ofSeconds(2), 8);
        dispatcher.call(ServerTools.SERVER_INFO, Map.of());
        dispatcher.call(ServerTools.LIST_MODS, Map.of("search", "ae"));
        dispatcher.call(ServerTools.LIST_MODS, Map.of("bogus", 1));

        List<String> lines = Files.readAllLines(file);
        assertEquals(3, lines.size());
        List<Map<String, Object>> parsed = new ArrayList<>();
        for (String line : lines) {
            parsed.add(McpJsonDefaults.getMapper().readValue(line, new TypeRef<Map<String, Object>>() {
            }));
        }
        for (Map<String, Object> line : parsed) {
            for (String key : List.of("time", "tool", "args", "duration_ms", "outcome", "result_bytes")) {
                assertTrue(line.containsKey(key), key);
            }
        }
        assertEquals("server_info", parsed.get(0).get("tool"));
        assertEquals("ok", parsed.get(0).get("outcome"));
        assertTrue(((Number) parsed.get(0).get("result_bytes")).intValue() > 0);
        assertEquals(Map.of("search", "ae"), parsed.get(1).get("args"));
        assertEquals("error", parsed.get(2).get("outcome"));
    }

    @Test
    void anExtraConcurrentCallIsRefusedImmediately() throws Exception {
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        GameThread blocking = new GameThread() {
            @Override
            public <T> T call(Callable<T> task, Duration timeout) throws Exception {
                started.countDown();
                release.await(10, TimeUnit.SECONDS);
                return task.call();
            }
        };
        List<AuditEntry> entries = new CopyOnWriteArrayList<>();
        AuditLog audit = entries::add;
        ToolDispatcher dispatcher = new ToolDispatcher(TestSupport.catalog(TestSupport.groups().get(0)), blocking, audit,
                Duration.ofSeconds(5), 1);
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            Future<McpSchema.CallToolResult> first = pool.submit(() -> dispatcher.call(ServerTools.SERVER_INFO, Map.of()));
            assertTrue(started.await(5, TimeUnit.SECONDS));

            long begin = System.nanoTime();
            McpSchema.CallToolResult second = dispatcher.call(ServerTools.SERVER_INFO, Map.of());
            assertTrue(Duration.ofNanos(System.nanoTime() - begin).toMillis() < 1000, "refused without waiting");
            assertTrue(Boolean.TRUE.equals(second.isError()));
            assertEquals(ToolDispatcher.BUSY, text(second));

            release.countDown();
            assertFalse(Boolean.TRUE.equals(first.get(5, TimeUnit.SECONDS).isError()));
            assertEquals(List.of("refused", "ok"), entries.stream().map(AuditEntry::outcome).toList());
        } finally {
            release.countDown();
            pool.shutdownNow();
        }
    }

    @Test
    void aCallThatTimesOutReturnsAnErrorInsteadOfHanging() throws Exception {
        CountDownLatch never = new CountDownLatch(1);
        ExecutorService executor = Executors.newCachedThreadPool(r -> {
            Thread t = new Thread(r);
            t.setDaemon(true);
            return t;
        });
        ServerTools slow = new ServerTools(new FakeServerReader() {
            @Override
            public dev.ccc.stevesmcp.core.port.ServerInfo serverInfo() {
                try {
                    never.await(30, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return super.serverInfo();
            }
        });
        List<AuditEntry> entries = new CopyOnWriteArrayList<>();
        try {
            ToolDispatcher dispatcher = new ToolDispatcher(TestSupport.catalog(slow), executorThread(executor), entries::add,
                    Duration.ofMillis(200), 8);
            long begin = System.nanoTime();
            McpSchema.CallToolResult result = dispatcher.call(ServerTools.SERVER_INFO, Map.of());
            assertTrue(Duration.ofNanos(System.nanoTime() - begin).toSeconds() < 5);
            assertTrue(Boolean.TRUE.equals(result.isError()));
            assertTrue(text(result).contains("did not answer within 200 ms"), text(result));
            assertEquals("timeout", entries.get(0).outcome());
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void aTimedOutCallOverHttpIsAnMcpErrorNotAHang() throws Exception {
        ExecutorService executor = Executors.newCachedThreadPool(r -> {
            Thread t = new Thread(r);
            t.setDaemon(true);
            return t;
        });
        GameThread neverAnswers = new GameThread() {
            @Override
            public <T> T call(Callable<T> task, Duration timeout) throws Exception {
                return CallAwaiter.await(new java.util.concurrent.CompletableFuture<T>(), timeout);
            }
        };
        try (McpCore core = TestSupport.core(TestSupport.groups(), neverAnswers, AuditLog.NONE,
                TestSupport.config(List.of(), 8, 200));
             io.modelcontextprotocol.client.McpSyncClient client = TestSupport.client(core.port(), TestSupport.TOKEN)) {
            client.initialize();
            McpSchema.CallToolResult result = client.callTool(new McpSchema.CallToolRequest("server_info", Map.of()));
            assertTrue(Boolean.TRUE.equals(result.isError()));
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void notAvailableIsAnErrorResultWithItsMessageAndAnErrorAuditLine() {
        List<AuditEntry> entries = new CopyOnWriteArrayList<>();
        ToolDispatcher dispatcher = new ToolDispatcher(TestSupport.catalog(new ThrowingGroup()),
                TestSupport.DIRECT, entries::add, Duration.ofSeconds(2), 8);
        McpSchema.CallToolResult result = dispatcher.call(ThrowingGroup.PROBE, Map.of());
        assertTrue(Boolean.TRUE.equals(result.isError()));
        assertEquals("no AE2 network at that position", text(result));
        assertEquals("error", entries.get(0).outcome());
    }
}
