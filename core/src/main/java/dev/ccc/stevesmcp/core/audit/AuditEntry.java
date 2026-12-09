package dev.ccc.stevesmcp.core.audit;

import java.time.Instant;
import java.util.Map;

/**
 * One tool call as the audit log records it.
 *
 * @param outcome {@code ok}, {@code error}, {@code refused} (busy), {@code timeout} or {@code auth_failed}
 */
public record AuditEntry(Instant time, String tool, Map<String, Object> arguments, long durationMs, String outcome,
                         long resultBytes, String remote, String session) {

    public static final String AUTH_FAILED = "auth_failed";

    public static final String OK = "ok";
    public static final String ERROR = "error";
    public static final String REFUSED = "refused";
    public static final String TIMEOUT = "timeout";
}
