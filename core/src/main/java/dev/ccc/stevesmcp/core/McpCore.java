// Adapted from aomarai/minecraft-mcp (MIT), core/.../McpCore.java
package dev.ccc.stevesmcp.core;

import dev.ccc.stevesmcp.core.audit.AuditLog;
import dev.ccc.stevesmcp.core.config.McpConfig;
import dev.ccc.stevesmcp.core.http.BearerAuthFilter;
import dev.ccc.stevesmcp.core.http.DaemonSchedulers;
import dev.ccc.stevesmcp.core.tool.ToolCatalog;
import dev.ccc.stevesmcp.core.tool.ToolDescriptor;
import dev.ccc.stevesmcp.core.tool.ToolDispatcher;
import dev.ccc.stevesmcp.core.tool.ToolGroup;
import io.modelcontextprotocol.server.McpServer;
import io.modelcontextprotocol.server.McpServerFeatures;
import io.modelcontextprotocol.server.McpSyncServer;
import io.modelcontextprotocol.server.transport.HttpServletStreamableServerTransportProvider;
import io.modelcontextprotocol.spec.McpSchema;
import jakarta.servlet.DispatcherType;
import org.eclipse.jetty.ee11.servlet.FilterHolder;
import org.eclipse.jetty.ee11.servlet.ServletContextHandler;
import org.eclipse.jetty.ee11.servlet.ServletHolder;
import org.eclipse.jetty.server.Server;
import org.eclipse.jetty.server.ServerConnector;

import java.util.EnumSet;
import java.util.List;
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
     * @param token bearer token every request must present (at least 16 characters); there is no unauthenticated mode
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
                .build();
        this.mcp = McpServer.sync(transport)
                .serverInfo("stevesmcp", modVersion)
                .capabilities(McpSchema.ServerCapabilities.builder().tools(false).build())
                .tools(specs(dispatcher))
                .build();

        this.jetty = new Server();
        this.connector = new ServerConnector(jetty);
        connector.setHost(config.bind());
        connector.setPort(config.port());
        jetty.addConnector(connector);

        ServletContextHandler context = new ServletContextHandler();
        context.addFilter(new FilterHolder(new BearerAuthFilter(token, Set.copyOf(config.allowedOrigins()))),
                "/*", EnumSet.of(DispatcherType.REQUEST));
        context.addServlet(new ServletHolder(transport), config.path() + "/*");
        jetty.setHandler(context);
    }

    private List<McpServerFeatures.SyncToolSpecification> specs(ToolDispatcher dispatcher) {
        return catalog.tools().stream()
                .map((ToolDescriptor tool) -> McpServerFeatures.SyncToolSpecification.builder()
                        .tool(tool.toTool())
                        .callHandler((exchange, request) -> dispatcher.call(tool, request.arguments()))
                        .build())
                .toList();
    }

    /** Starts listening. If it fails (port in use) the caller must {@link #close()} this core. */
    public void start() throws Exception {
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
