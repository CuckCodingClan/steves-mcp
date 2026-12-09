package dev.ccc.stevesmcp.mod.gametest;

import dev.ccc.stevesmcp.core.McpService;
import dev.ccc.stevesmcp.core.audit.AuditLog;
import dev.ccc.stevesmcp.core.config.McpConfig;
import dev.ccc.stevesmcp.core.port.Readers;
import dev.ccc.stevesmcp.mod.NeoForgeGameThread;
import dev.ccc.stevesmcp.mod.NeoForgeServerReader;
import dev.ccc.stevesmcp.mod.StevesMcpMod;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Full path over HTTP: starts the core on a free port with a known token inside the test server, then runs
 * initialize, tools/list and tools/call (server_info, list_mods) with java.net.http on a separate thread. The
 * server thread never waits for the HTTP call; the test polls the future each tick.
 *
 * <p>The template {@code stevesmcp:empty} is {@code data/stevesmcp/structure/empty.nbt} (a 1x1x1 air structure);
 * {@link PrefixGameTestTemplate} switches off the class-name prefix so the name is just {@code empty}.
 */
@GameTestHolder(StevesMcpMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class McpHttpGameTests {

    private static final String TOKEN = "gametest-token-0123456789abcdef";
    private static final String PROTOCOL = "2025-06-18";

    private McpHttpGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 600)
    public static void mcpOverHttp(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        McpConfig config = new McpConfig("127.0.0.1", 0, "/mcp", List.of(), 5000, 8, List.of());
        Readers readers = Readers.builder().server(new NeoForgeServerReader(server)).build();
        McpService service;
        try {
            service = McpService.start(config, TOKEN, AuditLog.NONE, readers, new NeoForgeGameThread(server),
                    "gametest");
        } catch (Exception e) {
            helper.fail("could not start the MCP core: " + e);
            return;
        }
        int port = service.port();
        CompletableFuture<String[]> done = CompletableFuture.supplyAsync(() -> {
            try {
                return exchange(port);
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
        // The GameTest server does not wait between ticks, so ticks are no clock. Wait on the server thread with
        // managedBlock instead: it keeps running queued server tasks (which the tool calls need) until the exchange
        // is done or 30 seconds have passed.
        long deadline = System.nanoTime() + Duration.ofSeconds(30).toNanos();
        server.managedBlock(() -> done.isDone() || System.nanoTime() > deadline);
        check(helper, service, done);
    }

    private static void check(GameTestHelper helper, McpService service, CompletableFuture<String[]> done) {
        if (!done.isDone()) {
            closeQuietly(service);
            helper.fail("no HTTP answer within 30 seconds");
            return;
        }
        closeQuietly(service);
        if (done.isCompletedExceptionally()) {
            String cause;
            try {
                done.join();
                cause = "?";
            } catch (Exception e) {
                cause = String.valueOf(e.getCause() != null ? e.getCause() : e);
            }
            helper.fail("the HTTP exchange failed: " + cause);
            return;
        }
        String[] answers = done.join();
        helper.assertTrue(answers[0].equals("tools/list-ok"), "tools/list lacks server_info or list_mods: "
                + answers[0]);
        helper.assertTrue(answers[1].contains("minecraft_version") && answers[1].contains("1.21.1"),
                "server_info did not report 1.21.1: " + answers[1]);
        helper.assertTrue(answers[2].contains("stevesmcp"), "list_mods does not include stevesmcp: "
                + answers[2]);
        helper.succeed();
    }

    private static void closeQuietly(McpService service) {
        try {
            service.close();
        } catch (Exception ignored) {
            // the test is over
        }
    }

    /** Runs on a worker thread. Returns [tools/list marker, server_info body, list_mods body]. */
    private static String[] exchange(int port) throws Exception {
        HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
        String url = "http://127.0.0.1:" + port + "/mcp";

        HttpResponse<String> init = post(http, url, null, "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"initialize\","
                + "\"params\":{\"protocolVersion\":\"" + PROTOCOL + "\",\"capabilities\":{},"
                + "\"clientInfo\":{\"name\":\"gametest\",\"version\":\"1\"}}}");
        if (init.statusCode() != 200) {
            throw new IllegalStateException("initialize answered " + init.statusCode());
        }
        String session = init.headers().firstValue("Mcp-Session-Id").orElse(null);
        post(http, url, session, "{\"jsonrpc\":\"2.0\",\"method\":\"notifications/initialized\"}");

        String list = post(http, url, session, "{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"tools/list\"}").body();
        String marker = list.contains("server_info") && list.contains("list_mods") ? "tools/list-ok" : list;

        String info = post(http, url, session, "{\"jsonrpc\":\"2.0\",\"id\":3,\"method\":\"tools/call\","
                + "\"params\":{\"name\":\"server_info\",\"arguments\":{}}}").body();
        String mods = post(http, url, session, "{\"jsonrpc\":\"2.0\",\"id\":4,\"method\":\"tools/call\","
                + "\"params\":{\"name\":\"list_mods\",\"arguments\":{\"search\":\"stevesmcp\"}}}").body();
        return new String[] {marker, info, mods};
    }

    private static HttpResponse<String> post(HttpClient http, String url, String session, String body)
            throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(15))
                .header("Authorization", "Bearer " + TOKEN)
                .header("Content-Type", "application/json")
                .header("Accept", "application/json, text/event-stream")
                .POST(HttpRequest.BodyPublishers.ofString(body));
        if (session != null) {
            request.header("Mcp-Session-Id", session).header("MCP-Protocol-Version", PROTOCOL);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
