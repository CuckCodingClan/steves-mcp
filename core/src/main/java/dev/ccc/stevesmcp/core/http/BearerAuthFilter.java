// Adapted from aomarai/minecraft-mcp (MIT), core/.../BearerAuthFilter.java
package dev.ccc.stevesmcp.core.http;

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
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * In front of every request:
 * <ol>
 *   <li><b>Origin (403):</b> a request with an {@code Origin} header (a browser) is refused unless the origin is
 *       in {@code allowedOrigins}. MCP clients that are not browsers send none.</li>
 *   <li><b>Bearer token (401):</b> {@code Authorization: Bearer <token>}, compared in constant time. A failure
 *       says nothing about what was wrong.</li>
 * </ol>
 * A rejected request never reaches the MCP transport and is not written to the audit log.
 */
public final class BearerAuthFilter implements Filter {

    public static final int MIN_TOKEN_LENGTH = 16;

    private static final String SCHEME = "Bearer ";

    private final byte[] expected;
    private final Set<String> allowedOrigins;

    public BearerAuthFilter(String token, Set<String> allowedOrigins) {
        Objects.requireNonNull(token, "token");
        if (token.length() < MIN_TOKEN_LENGTH) {
            throw new IllegalArgumentException("token must be at least " + MIN_TOKEN_LENGTH + " characters");
        }
        this.expected = token.getBytes(StandardCharsets.UTF_8);
        this.allowedOrigins = Set.copyOf(allowedOrigins.stream().map(o -> o.toLowerCase(Locale.ROOT)).toList());
    }

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest req = (HttpServletRequest) request;
        HttpServletResponse resp = (HttpServletResponse) response;

        String origin = req.getHeader("Origin");
        if (origin != null && !allowedOrigins.contains(origin.toLowerCase(Locale.ROOT))) {
            resp.setStatus(HttpServletResponse.SC_FORBIDDEN);
            return;
        }
        if (!tokenMatches(req.getHeader("Authorization"))) {
            resp.setHeader("WWW-Authenticate", "Bearer realm=\"stevesmcp\"");
            resp.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            return;
        }
        chain.doFilter(request, response);
    }

    private boolean tokenMatches(String header) {
        if (header == null || !header.regionMatches(true, 0, SCHEME, 0, SCHEME.length())) {
            return false;
        }
        byte[] presented = header.substring(SCHEME.length()).strip().getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(expected, presented);
    }
}
