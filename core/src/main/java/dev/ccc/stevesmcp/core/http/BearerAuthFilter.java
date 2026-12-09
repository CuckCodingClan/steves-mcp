// Adapted from aomarai/minecraft-mcp (MIT), core/.../BearerAuthFilter.java
package dev.ccc.stevesmcp.core.http;

import dev.ccc.stevesmcp.core.audit.AuditEntry;
import dev.ccc.stevesmcp.core.audit.AuditLog;
import dev.ccc.stevesmcp.core.config.ConfigLoader;
import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Enumeration;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Checks Origin, Host and the bearer token before the MCP transport reads the body. Not CORS. */
public final class BearerAuthFilter implements Filter {
    private static final String SCHEME = "Bearer ";
    private static final Pattern SESSION_ID = Pattern.compile("[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}");
    private static final System.Logger LOG = System.getLogger(BearerAuthFilter.class.getName());

    private final byte[] expected;
    private final Set<String> allowedOrigins;
    private final Set<String> allowedHosts;
    private final AuditLog audit;
    private final AtomicLong lastFailure = new AtomicLong(System.nanoTime() - TimeUnit.SECONDS.toNanos(1));

    public BearerAuthFilter(String token, Set<String> allowedOrigins, Set<String> allowedHosts, AuditLog audit) {
        if (token.codePointCount(0, token.length()) < ConfigLoader.MIN_TOKEN_LENGTH) {
            throw new IllegalArgumentException("token must be at least " + ConfigLoader.MIN_TOKEN_LENGTH + " characters");
        }
        this.expected = token.getBytes(StandardCharsets.UTF_8);
        this.allowedOrigins = lowerCase(allowedOrigins);
        this.allowedHosts = lowerCase(allowedHosts);
        this.audit = audit;
    }

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest req = (HttpServletRequest) request;
        HttpServletResponse resp = (HttpServletResponse) response;
        if (!headerAllowed(req, "Origin", allowedOrigins, true)
                || (!allowedHosts.isEmpty() && !headerAllowed(req, "Host", allowedHosts, false))) {
            failed(req);
            JsonHttpErrors.write(resp, HttpServletResponse.SC_FORBIDDEN);
            return;
        }
        if (!tokenMatches(req.getHeader("Authorization"))) {
            failed(req);
            resp.setHeader("WWW-Authenticate", "Bearer realm=\"stevesmcp\"");
            JsonHttpErrors.write(resp, HttpServletResponse.SC_UNAUTHORIZED);
            return;
        }
        chain.doFilter(request, JsonHttpErrors.wrap(resp));
    }

    private void failed(HttpServletRequest request) {
        long now = System.nanoTime();
        long previous = lastFailure.get();
        if (now - previous < TimeUnit.SECONDS.toNanos(1) || !lastFailure.compareAndSet(previous, now)) {
            return;
        }
        String id = request.getHeader("Mcp-Session-Id");
        // Never copy arbitrary rejected headers into the audit log; only SDK-shaped session IDs.
        String session = id != null && SESSION_ID.matcher(id).matches() ? id : null;
        try {
            audit.append(new AuditEntry(Instant.now(), null, Map.of(), 0, AuditEntry.AUTH_FAILED, 0,
                    request.getRemoteAddr(), session));
        } catch (RuntimeException e) {
            LOG.log(System.Logger.Level.WARNING, "Could not record an authentication failure");
        }
    }

    private static Set<String> lowerCase(Set<String> values) {
        return values.stream().map(value -> value.toLowerCase(Locale.ROOT)).collect(Collectors.toUnmodifiableSet());
    }

    private static boolean headerAllowed(HttpServletRequest request, String name, Set<String> allowed,
                                         boolean allowAbsent) {
        Enumeration<String> headers = request.getHeaders(name);
        if (!headers.hasMoreElements()) {
            return allowAbsent;
        }
        String value = headers.nextElement();
        return !headers.hasMoreElements() && allowed.contains(value.toLowerCase(Locale.ROOT));
    }

    private boolean tokenMatches(String header) {
        if (header == null || !header.regionMatches(true, 0, SCHEME, 0, SCHEME.length())) {
            return false;
        }
        byte[] presented = header.substring(SCHEME.length()).strip().getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(expected, presented);
    }
}
