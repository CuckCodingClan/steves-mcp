package dev.ccc.stevesmcp.core.audit;

/** Where tool calls are recorded. */
public interface AuditLog {

    /** Records one call. Must not throw for I/O problems the caller cannot fix; it logs them instead. */
    void append(AuditEntry entry);

    /** Discards everything. */
    AuditLog NONE = entry -> {
    };
}
