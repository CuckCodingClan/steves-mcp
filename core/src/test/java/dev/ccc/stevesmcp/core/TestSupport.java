package dev.ccc.stevesmcp.core;

import dev.ccc.stevesmcp.core.audit.AuditLog;
import dev.ccc.stevesmcp.core.config.McpConfig;
import dev.ccc.stevesmcp.core.tool.ToolCatalog;
import dev.ccc.stevesmcp.core.tool.ToolGroup;
import dev.ccc.stevesmcp.core.tool.server.ServerTools;
import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;

import java.net.http.HttpRequest;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.Callable;

/** Builds cores and clients for tests. */
final class TestSupport {

    static final String TOKEN = "test-token-0123456789abcdef-01234567";

    /** Runs the task on the calling thread. */
    static final GameThread DIRECT = new GameThread() {
        @Override
        public <T> T call(Callable<T> task, Duration timeout) throws Exception {
            return task.call();
        }
    };

    private TestSupport() {
    }

    static McpConfig config(List<String> disabled, int maxConcurrent, int timeoutMs) {
        return new McpConfig("127.0.0.1", 0, "/mcp", List.of(), timeoutMs, maxConcurrent, disabled);
    }

    static List<ToolGroup> groups() {
        return List.of(new ServerTools(new FakeServerReader()));
    }

    static ToolCatalog catalog(ToolGroup... groups) {
        return ToolCatalog.available(List.of(groups), java.util.Set.of());
    }

    static McpCore core(List<ToolGroup> groups, GameThread thread, AuditLog audit, McpConfig config) throws Exception {
        McpCore core = new McpCore(config, TOKEN, groups, thread, audit, "test");
        core.start();
        return core;
    }

    static McpCore core() throws Exception {
        return core(groups(), DIRECT, AuditLog.NONE, config(List.of(), 8, 2000));
    }

    static McpSyncClient client(int port, String token) {
        HttpRequest.Builder request = HttpRequest.newBuilder();
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        return McpClient.sync(HttpClientStreamableHttpTransport.builder("http://127.0.0.1:" + port)
                .endpoint("/mcp")
                .requestBuilder(request)
                .build())
                .requestTimeout(Duration.ofSeconds(10))
                .build();
    }
}
