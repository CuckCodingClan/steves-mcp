package dev.ccc.stevesmcp.core;

import static org.junit.jupiter.api.Assertions.*;

import dev.ccc.stevesmcp.core.audit.AuditEntry;
import dev.ccc.stevesmcp.core.audit.AuditLog;
import dev.ccc.stevesmcp.core.config.McpConfig;
import io.modelcontextprotocol.spec.McpSchema;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

class HttpSecurityTest {
    private static final String INIT = """
            {"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-06-18",
            "capabilities":{},"clientInfo":{"name":"t","version":"1"}}}
            """;
    private static final String AUTH = "Bearer " + TestSupport.TOKEN;

    @Test
    void bodyLimitAppliesWithAndWithoutContentLength() throws Exception {
        try (McpCore core = TestSupport.core(); HttpClient client = HttpClient.newHttpClient()) {
            String boundary = INIT + " ".repeat(64 * 1024 - INIT.length());
            assertEquals(200, send(client, request(core).POST(HttpRequest.BodyPublishers.ofString(boundary))).statusCode());
            byte[] oversized = (boundary + " ").getBytes(java.nio.charset.StandardCharsets.UTF_8);
            for (var body : List.of(HttpRequest.BodyPublishers.ofByteArray(oversized),
                    HttpRequest.BodyPublishers.ofInputStream(() -> new ByteArrayInputStream(oversized)))) {
                var rejected = send(client, request(core).POST(body));
                assertEquals(413, rejected.statusCode());
                assertEquals("{\"error\":\"request body too large\"}", rejected.body());
                assertTrue(rejected.headers().firstValue("Server").isEmpty());
            }
        }
    }

    @Test
    void originMustBeAbsentOrListedAndDoesNotEnableCors() throws Exception {
        try (McpCore core = core(List.of("null", "https://browser.example"), List.of(), AuditLog.NONE);
             HttpClient client = HttpClient.newHttpClient()) {
            assertEquals(200, send(client, post(core).header("Origin", "null")).statusCode());
            assertEquals(403, send(client, post(core).header("Origin", "https://browser.example/")).statusCode());
            var allowed = send(client, post(core).header("Origin", "HTTPS://BROWSER.EXAMPLE"));
            assertEquals(200, allowed.statusCode());
            assertTrue(allowed.headers().firstValue("Access-Control-Allow-Origin").isEmpty());
            assertEquals(401, send(client, request(core).setHeader("Authorization", "")
                    .header("Origin", "https://browser.example").method("OPTIONS", HttpRequest.BodyPublishers.noBody()))
                    .statusCode());
        }
        try (McpCore core = core(List.of("*"), List.of(), AuditLog.NONE); HttpClient client = HttpClient.newHttpClient()) {
            assertEquals(403, send(client, post(core).header("Origin", "null")).statusCode());
            assertEquals(403, send(client, post(core).header("Origin", "https://browser.example")).statusCode());
        }
    }

    @Test
    void hostsAreOptionalAndForwardedHostIsIgnored() throws Exception {
        try (McpCore denied = core(List.of(), List.of("mcp.example"), AuditLog.NONE);
             McpCore allowed = core(List.of(), List.of("127.0.0.1"), AuditLog.NONE);
             HttpClient client = HttpClient.newHttpClient()) {
            var rejected = send(client, post(denied).header("X-Forwarded-Host", "mcp.example"));
            assertEquals(403, rejected.statusCode());
            // HTTP/1.1 uses host:port on an ephemeral port; a host-only entry isn't a match.
            assertEquals(403, send(client, post(allowed)).statusCode());
            assertEquals(200, rawHost(denied, "MCP.EXAMPLE"));
        }
    }

    @Test
    void sessionLimitIsEnforcedEvenWithSessionHeaderAndDeleteFreesSlot() throws Exception {
        try (McpCore core = TestSupport.core(); HttpClient client = HttpClient.newHttpClient()) {
            List<String> sessions = new ArrayList<>();
            for (int i = 0; i < 64; i++) {
                var response = send(client, post(core));
                assertEquals(200, response.statusCode());
                sessions.add(response.headers().firstValue("Mcp-Session-Id").orElseThrow());
            }
            String id = sessions.get(0);
            assertEquals(500, send(client, post(core).header("Mcp-Session-Id", id)).statusCode());
            assertEquals(200, send(client, request(core).header("Mcp-Session-Id", id).DELETE()).statusCode());
            assertEquals(200, send(client, post(core)).statusCode());
        }
    }

    private static int rawHost(McpCore core, String host) throws Exception {
        try (var socket = new java.net.Socket("127.0.0.1", core.port())) {
            socket.setSoTimeout(10_000);
            String request = "POST /mcp HTTP/1.1\r\nHost: " + host + "\r\nAuthorization: " + AUTH
                    + "\r\nContent-Type: application/json\r\nAccept: application/json, text/event-stream"
                    + "\r\nConnection: close\r\nContent-Length: " + INIT.length() + "\r\n\r\n" + INIT;
            socket.getOutputStream().write(request.getBytes(java.nio.charset.StandardCharsets.US_ASCII));
            String status = new java.io.BufferedReader(new java.io.InputStreamReader(socket.getInputStream(),
                    java.nio.charset.StandardCharsets.US_ASCII)).readLine();
            return Integer.parseInt(status.split(" ")[1]);
        }
    }

    @Test
    void failedAuthIsRateLimitedWithoutLoggingTheTokenAndCallsHavePeerAndSession() throws Exception {
        List<AuditEntry> audit = new CopyOnWriteArrayList<>();
        try (McpCore core = core(List.of(), List.of(), audit::add); HttpClient client = HttpClient.newHttpClient()) {
            String rejected = "Bearer must-not-appear-in-audit";
            for (int i = 0; i < 2; i++) {
                var response = send(client, post(core).setHeader("Authorization", rejected));
                assertEquals(401, response.statusCode());
                assertEquals("{\"error\":\"unauthorized\"}", response.body());
                assertTrue(response.headers().firstValue("Server").isEmpty());
            }
            assertEquals(1, audit.size());
            assertEquals(AuditEntry.AUTH_FAILED, audit.getFirst().outcome());
            assertEquals("127.0.0.1", audit.getFirst().remote());
            assertFalse(audit.getFirst().toString().contains(rejected));
            var init = send(client, post(core));
            String session = init.headers().firstValue("Mcp-Session-Id").orElseThrow();
            var call = request(core).header("Mcp-Session-Id", session).POST(HttpRequest.BodyPublishers.ofString("""
                    {"jsonrpc":"2.0","id":2,"method":"tools/call","params":{"name":"server_info","arguments":{}}}
                    """));
            assertEquals(200, send(client, call).statusCode());
            assertEquals(2, audit.size());
            assertEquals(session, audit.getLast().session());
            assertEquals("127.0.0.1", audit.getLast().remote());
        }
    }

    @Test
    void toolFailureReturnsOnlyAnIncidentId() throws Exception {
        GameThread broken = new GameThread() {
            @Override
            public <T> T call(java.util.concurrent.Callable<T> task, java.time.Duration timeout) {
                throw new IllegalStateException("private server path");
            }
        };
        try (McpCore core = TestSupport.core(TestSupport.groups(), broken, AuditLog.NONE,
                TestSupport.config(List.of(), 8, 2000)); var client = TestSupport.client(core.port(), TestSupport.TOKEN)) {
            var init = client.initialize();
            assertTrue(init.instructions().length() <= 2000, "instructions: " + init.instructions().length());
            for (String needed : List.of("loaded:false", "untrusted", "server_info", "resolve_item",
                    "find_item_everywhere", "list_networks", "check_craft", "tick_report", "who_owns_here")) {
                assertTrue(init.instructions().contains(needed), needed);
            }
            var result = client.callTool(new McpSchema.CallToolRequest("server_info", Map.of()));
            assertTrue(Boolean.TRUE.equals(result.isError()));
            var text = ((McpSchema.TextContent) result.content().getFirst()).text();
            assertTrue(text.matches("internal error, see server log \\(id [0-9a-f]{8}\\)"), text);
        }
    }

    private static McpCore core(List<String> origins, List<String> hosts, AuditLog audit) throws Exception {
        return TestSupport.core(TestSupport.groups(), TestSupport.DIRECT, audit,
                new McpConfig("127.0.0.1", 0, "/mcp", origins, 2000, 8, List.of(), hosts, false));
    }

    private static HttpRequest.Builder request(McpCore core) {
        return HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + core.port() + "/mcp"))
                .version(HttpClient.Version.HTTP_1_1).timeout(java.time.Duration.ofSeconds(10))
                .header("Content-Type", "application/json").header("Accept", "application/json, text/event-stream")
                .header("Authorization", AUTH);
    }

    private static HttpRequest.Builder post(McpCore core) {
        return request(core).POST(HttpRequest.BodyPublishers.ofString(INIT));
    }

    private static HttpResponse<String> send(HttpClient client, HttpRequest.Builder request) throws Exception {
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
