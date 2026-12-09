// Adapted from aomarai/minecraft-mcp (MIT), core/.../McpCore.java
package dev.ccc.stevesmcp.core;

import dev.ccc.stevesmcp.core.audit.AuditLog;
import dev.ccc.stevesmcp.core.config.McpConfig;
import dev.ccc.stevesmcp.core.http.BearerAuthFilter;
import dev.ccc.stevesmcp.core.http.BoundedSessions;
import dev.ccc.stevesmcp.core.http.DaemonSchedulers;
import dev.ccc.stevesmcp.core.http.JsonHttpErrors;
import dev.ccc.stevesmcp.core.http.ServerInstructions;
import dev.ccc.stevesmcp.core.tool.SafeSchemaValidator;
import dev.ccc.stevesmcp.core.tool.ToolCatalog;
import dev.ccc.stevesmcp.core.tool.ToolDescriptor;
import dev.ccc.stevesmcp.core.tool.ToolDispatcher;
import dev.ccc.stevesmcp.core.tool.ToolGroup;
import io.modelcontextprotocol.common.McpTransportContext;
import io.modelcontextprotocol.json.McpJsonDefaults;
import io.modelcontextprotocol.server.McpServer;
import io.modelcontextprotocol.server.McpServerFeatures;
import io.modelcontextprotocol.server.McpSyncServer;
import io.modelcontextprotocol.server.transport.HttpServletStreamableServerTransportProvider;
import io.modelcontextprotocol.spec.McpSchema;
import jakarta.servlet.DispatcherType;
import org.eclipse.jetty.ee11.servlet.FilterHolder;
import org.eclipse.jetty.ee11.servlet.ServletContextHandler;
import org.eclipse.jetty.ee11.servlet.ServletHolder;
import org.eclipse.jetty.server.ConnectionLimit;
import org.eclipse.jetty.server.HttpConfiguration;
import org.eclipse.jetty.server.HttpConnectionFactory;
import org.eclipse.jetty.server.Server;
import org.eclipse.jetty.server.ServerConnector;
import org.eclipse.jetty.server.handler.MinimumDataRateHandler;
import org.eclipse.jetty.util.thread.QueuedThreadPool;

import java.net.InetAddress;
import java.time.Duration;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * The MCP server: Streamable HTTP on an embedded Jetty, bearer authentication, the tool catalog and the dispatcher.
 * Imports no Minecraft class; the mod supplies the {@link ToolGroup}s and the {@link GameThread}.
 */
public final class McpCore implements AutoCloseable {

    private final ToolCatalog catalog;
    private final McpSyncServer mcp;
    private final Server jetty;
    private final ServerConnector connector;
    private final AtomicBoolean closed = new AtomicBoolean();

    /**
     * @param token bearer token every request must present (at least 32 characters); there is no unauthenticated mode
     * @param modVersion reported as the MCP server version
     */
    public McpCore(McpConfig config, String token, List<ToolGroup> groups, GameThread gameThread, AuditLog audit,
                   String modVersion) {
        DaemonSchedulers.install();
        this.catalog = ToolCatalog.available(groups, Set.copyOf(config.disabledTools()));
        ToolDispatcher dispatcher = new ToolDispatcher(catalog, gameThread, audit, config.callTimeout(),
                config.maxConcurrentCalls());

        HttpServletStreamableServerTransportProvider transport = HttpServletStreamableServerTransportProvider.builder()
                .mcpEndpoint(config.path())
                .maxRequestSize(64 * 1024)
                .sessionSweepInterval(Duration.ofMinutes(5))
                .contextExtractor(request -> McpTransportContext.create(Map.of("remote", request.getRemoteAddr())))
                .build();
        this.mcp = McpServer.sync(new BoundedSessions(transport, 64))
                .serverInfo("stevesmcp", modVersion)
                .instructions(ServerInstructions.TEXT)
                .validateToolInputs(true)
                .jsonSchemaValidator(new SafeSchemaValidator(McpJsonDefaults.getSchemaValidator()))
                .capabilities(McpSchema.ServerCapabilities.builder().tools(false).build())
                .tools(specs(dispatcher))
                .build();

        this.jetty = new Server(new QueuedThreadPool(16, 2, 30_000));
        HttpConfiguration http = new HttpConfiguration();
        http.setSendServerVersion(false);
        http.setSendXPoweredBy(false);
        http.setRequestHeaderSize(8192);
        http.setIdleTimeout(30_000);
        // Explicit selector count so the 16-thread budget works on high-core-count hosts.
        this.connector = new ServerConnector(jetty, 1, 1, new HttpConnectionFactory(http));
        connector.setHost(config.bind());
        connector.setPort(config.port());
        connector.setIdleTimeout(30_000);
        jetty.addConnector(connector);
        jetty.addBean(new ConnectionLimit(64, connector));
        jetty.setErrorHandler(new JsonHttpErrors());

        ServletContextHandler context = new ServletContextHandler();
        FilterHolder auth = new FilterHolder(new BearerAuthFilter(token, Set.copyOf(config.allowedOrigins()),
                Set.copyOf(config.allowedHosts()), audit));
        auth.setAsyncSupported(true);
        context.addFilter(auth, "/*", EnumSet.of(DispatcherType.REQUEST));
        context.addServlet(new ServletHolder(transport), config.path() + "/*");
        jetty.setHandler(new MinimumDataRateHandler(context, 1024, 0));
    }

    private List<McpServerFeatures.SyncToolSpecification> specs(ToolDispatcher dispatcher) {
        return catalog.tools().stream()
                .map((ToolDescriptor tool) -> McpServerFeatures.SyncToolSpecification.builder()
                        .tool(tool.toTool())
                        .callHandler((exchange, request) -> dispatcher.call(tool, request.arguments(),
                                (String) exchange.transportContext().get("remote"), exchange.sessionId()))
                        .build())
                .toList();
    }

    /** Starts listening. If it fails (port in use) the caller must {@link #close()} this core. */
    public void start() throws Exception {
        InetAddress address = InetAddress.getByName(connector.getHost());
        if (!address.isLoopbackAddress()) {
            System.getLogger(McpCore.class.getName()).log(System.Logger.Level.WARNING,
                    "Steve's MCP is binding to non-loopback {0}: the bearer token travels over plain HTTP. "
                            + "A TLS reverse proxy is required; block direct untrusted access to the listener.",
                    address.getHostAddress());
        }
        // Bind exactly the address we checked, without a second DNS lookup.
        connector.setHost(address.getHostAddress());
        jetty.start();
    }

    /** The tools this core advertises. */
    public ToolCatalog catalog() {
        return catalog;
    }

    /** The bound port; useful when configured with port 0. */
    public int port() {
        return connector.getLocalPort();
    }

    @Override
    public void close() throws Exception {
        if (!closed.compareAndSet(false, true)) {
            return;
        }
        try {
            mcp.closeGracefully();
        } finally {
            jetty.stop();
        }
    }
}
