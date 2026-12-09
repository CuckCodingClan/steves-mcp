package dev.ccc.stevesmcp.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.ccc.stevesmcp.core.audit.AuditLog;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.spec.McpSchema;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class McpCoreHttpTest {

    private static final String INIT = "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"initialize\",\"params\":"
            + "{\"protocolVersion\":\"2025-06-18\",\"capabilities\":{},"
            + "\"clientInfo\":{\"name\":\"t\",\"version\":\"1\"}}}";

    private static int post(int port, String authorization, String origin) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/mcp"))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json, text/event-stream")
                .POST(HttpRequest.BodyPublishers.ofString(INIT));
        if (authorization != null) {
            request.header("Authorization", authorization);
        }
        if (origin != null) {
            request.header("Origin", origin);
        }
        return HttpClient.newHttpClient().send(request.build(), HttpResponse.BodyHandlers.discarding()).statusCode();
    }

    @Test
    void missingTokenIs401() throws Exception {
        try (McpCore core = TestSupport.core()) {
            assertEquals(401, post(core.port(), null, null));
        }
    }

    @Test
    void wrongTokenIs401() throws Exception {
        try (McpCore core = TestSupport.core()) {
            assertEquals(401, post(core.port(), "Bearer wrong-token-0123456789", null));
            assertEquals(401, post(core.port(), "Basic " + TestSupport.TOKEN, null));
            assertEquals(401, post(core.port(), "Bearer " + TestSupport.TOKEN + "x", null));
        }
    }

    @Test
    void correctTokenIsAccepted() throws Exception {
        try (McpCore core = TestSupport.core()) {
            assertEquals(200, post(core.port(), "Bearer " + TestSupport.TOKEN, null));
        }
    }

    @Test
    void browserOriginIsRefusedEvenWithTheRightToken() throws Exception {
        try (McpCore core = TestSupport.core()) {
            assertEquals(403, post(core.port(), "Bearer " + TestSupport.TOKEN, "http://evil.example"));
        }
    }

    @Test
    void roundTripInitializeListCallServerInfo() throws Exception {
        try (McpCore core = TestSupport.core();
             McpSyncClient client = TestSupport.client(core.port(), TestSupport.TOKEN)) {
            McpSchema.InitializeResult init = client.initialize();
            assertEquals("stevesmcp", init.serverInfo().name());

            List<String> names = client.listTools().tools().stream().map(McpSchema.Tool::name).toList();
            assertEquals(List.of("server_info", "list_mods"), names);

            McpSchema.CallToolResult info = client.callTool(new McpSchema.CallToolRequest("server_info", Map.of()));
            assertFalse(Boolean.TRUE.equals(info.isError()));
            String text = ((McpSchema.TextContent) info.content().get(0)).text();
            assertTrue(text.contains("\"minecraft_version\":\"1.21.1\""), text);
            assertTrue(text.contains("\"uptime_seconds\":42"), text);
            assertTrue(text.contains("minecraft:overworld"), text);

            McpSchema.CallToolResult mods = client.callTool(
                    new McpSchema.CallToolRequest("list_mods", Map.of("search", "ae", "limit", 1)));
            String modsText = ((McpSchema.TextContent) mods.content().get(0)).text();
            assertTrue(modsText.contains("\"untrusted\":true"), modsText);
            assertTrue(modsText.contains("\"ae2\""), modsText);
        }
    }

    @Test
    void unknownArgumentsGiveAnErrorResult() throws Exception {
        try (McpCore core = TestSupport.core();
             McpSyncClient client = TestSupport.client(core.port(), TestSupport.TOKEN)) {
            client.initialize();
            McpSchema.CallToolResult result = client.callTool(
                    new McpSchema.CallToolRequest("list_mods", Map.of("bogus", 1)));
            assertTrue(Boolean.TRUE.equals(result.isError()));
            String text = ((McpSchema.TextContent) result.content().get(0)).text();
            // The SDK's schema check (additionalProperties: false) or our own ToolArgs check may answer first.
            assertTrue(text.contains("unknown argument") || text.contains("'bogus' is not defined"), text);
        }
    }

    @Test
    void toolsListRespectsDisabledTools() throws Exception {
        try (McpCore core = TestSupport.core(TestSupport.groups(), TestSupport.DIRECT, AuditLog.NONE,
                TestSupport.config(List.of("list_mods"), 8, 2000));
             McpSyncClient client = TestSupport.client(core.port(), TestSupport.TOKEN)) {
            client.initialize();
            assertEquals(List.of("server_info"),
                    client.listTools().tools().stream().map(McpSchema.Tool::name).toList());
        }
    }

    @Test
    void toolsListIsEmptyWithoutGroups() throws Exception {
        try (McpCore core = TestSupport.core(List.<dev.ccc.stevesmcp.core.tool.ToolGroup>of(),
                TestSupport.DIRECT, AuditLog.NONE, TestSupport.config(List.of(), 8, 2000));
             McpSyncClient client = TestSupport.client(core.port(), TestSupport.TOKEN)) {
            client.initialize();
            assertTrue(client.listTools().tools().isEmpty());
        }
    }

    @Test
    void calledWithoutTokenTheClientCannotInitialize() throws Exception {
        try (McpCore core = TestSupport.core();
             McpSyncClient client = TestSupport.client(core.port(), null)) {
            assertThrows(RuntimeException.class, client::initialize);
        }
    }

    @Test
    void notAvailableBecomesAnErrorResultWithItsMessage() throws Exception {
        dev.ccc.stevesmcp.core.tool.ToolGroup group = new ThrowingGroup();
        try (McpCore core = TestSupport.core(List.of(group), TestSupport.DIRECT, AuditLog.NONE,
                TestSupport.config(List.of(), 8, 2000));
             McpSyncClient client = TestSupport.client(core.port(), TestSupport.TOKEN)) {
            client.initialize();
            McpSchema.CallToolResult result = client.callTool(new McpSchema.CallToolRequest("probe", Map.of()));
            assertTrue(Boolean.TRUE.equals(result.isError()));
            assertEquals("no AE2 network at that position", ((McpSchema.TextContent) result.content().get(0)).text());
        }
    }
}
