package dev.ccc.stevesmcp.core.http;

import io.modelcontextprotocol.server.transport.HttpServletStreamableServerTransportProvider;
import io.modelcontextprotocol.spec.McpSchema;
import io.modelcontextprotocol.spec.McpStreamableServerSession;
import io.modelcontextprotocol.spec.McpStreamableServerTransport;
import io.modelcontextprotocol.spec.McpStreamableServerTransportProvider;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Map;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicBoolean;

/** Caps session allocation at the SDK factory, including initialize requests with a session header. */
public final class BoundedSessions implements McpStreamableServerTransportProvider {
    private final HttpServletStreamableServerTransportProvider servlet;
    private final Semaphore slots;

    public BoundedSessions(HttpServletStreamableServerTransportProvider servlet, int limit) {
        this.servlet = servlet;
        this.slots = new Semaphore(limit);
    }

    @Override
    public void setSessionFactory(McpStreamableServerSession.Factory factory) {
        servlet.setSessionFactory(request -> {
            if (!slots.tryAcquire()) {
                // The servlet SDK translates factory failures to HTTP 500; no session is allocated.
                throw new IllegalStateException("session limit reached; close an old session or try later");
            }
            try {
                var init = factory.startSession(request);
                return new McpStreamableServerSession.McpStreamableServerSessionInit(
                        new TrackedSession(init.session(), request, slots), init.initResult());
            } catch (RuntimeException | Error failure) {
                slots.release();
                throw failure;
            }
        });
    }

    @Override public List<String> protocolVersions() { return servlet.protocolVersions(); }
    @Override public Mono<Void> closeGracefully() { return servlet.closeGracefully(); }
    @Override public Mono<Void> notifyClients(String method, Object params) { return servlet.notifyClients(method, params); }
    @Override public Mono<Void> notifyClient(String id, String method, Object params) {
        return servlet.notifyClient(id, method, params);
    }

    /** SDK closes this facade on DELETE and when its periodic idle sweeper removes the session. */
    private static final class TrackedSession extends McpStreamableServerSession {
        private final McpStreamableServerSession delegate;
        private final Semaphore slots;
        private final AtomicBoolean released = new AtomicBoolean();

        TrackedSession(McpStreamableServerSession delegate, McpSchema.InitializeRequest request, Semaphore slots) {
            // All operations the servlet uses are delegated to the SDK-created session, not this facade's state.
            super(delegate.getId(), request.capabilities(), request.clientInfo(), java.time.Duration.ZERO,
                    Map.of(), Map.of());
            this.delegate = delegate;
            this.slots = slots;
        }

        @Override public boolean hasListeningStream() { return delegate.hasListeningStream(); }
        @Override public boolean hasOpenStream() { return delegate.hasOpenStream(); }
        @Override public void releaseListeningStream() { delegate.releaseListeningStream(); }
        @Override public Mono<Void> sendNotification(String method, Object params) {
            return delegate.sendNotification(method, params);
        }
        @Override public Flux<McpSchema.JSONRPCMessage> replay(Object id) { return delegate.replay(id); }
        @Override public McpStreamableServerSessionStream listeningStream(McpStreamableServerTransport transport) {
            return delegate.listeningStream(transport);
        }
        @Override public McpStreamableServerSessionStream responseStream(McpStreamableServerTransport transport) {
            return delegate.responseStream(transport);
        }
        @Override public Mono<Void> accept(McpSchema.JSONRPCNotification message) { return delegate.accept(message); }
        @Override public Mono<Void> accept(McpSchema.JSONRPCResponse message) { return delegate.accept(message); }
        @Override public Mono<Void> closeGracefully() {
            return delegate.closeGracefully().then(Mono.fromRunnable(this::releaseSlot));
        }
        @Override public void close() {
            try {
                delegate.close();
            } finally {
                releaseSlot();
            }
        }

        private void releaseSlot() {
            if (released.compareAndSet(false, true)) {
                slots.release();
            }
        }
    }
}
