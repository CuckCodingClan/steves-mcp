// Adapted from aomarai/minecraft-mcp (MIT), core/.../JsonlAuditLog.java
package dev.ccc.stevesmcp.core.audit;

import dev.ccc.stevesmcp.core.config.OwnerOnlyFile;
import io.modelcontextprotocol.json.McpJsonDefaults;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * One JSON object per line: {@code time}, {@code tool}, {@code args}, {@code duration_ms}, {@code outcome},
 * {@code result_bytes}. The file is created owner-only. A failure to write is logged and never fails the call.
 */
public final class JsonlAuditLog implements AuditLog {

    private static final System.Logger LOG = System.getLogger(JsonlAuditLog.class.getName());

    private final Path file;
    private final long maxBytes;
    private final int keptFiles;

    public JsonlAuditLog(Path file) {
        this(file, 10_000_000, 5);
    }

    JsonlAuditLog(Path file, long maxBytes, int keptFiles) {
        this.file = file;
        this.maxBytes = maxBytes;
        this.keptFiles = keptFiles;
    }

    @Override
    public synchronized void append(AuditEntry entry) {
        Map<String, Object> line = new LinkedHashMap<>();
        line.put("time", entry.time().toString());
        line.put("tool", entry.tool());
        line.put("args", entry.arguments());
        line.put("duration_ms", entry.durationMs());
        line.put("outcome", entry.outcome());
        line.put("result_bytes", entry.resultBytes());
        line.put("remote", entry.remote());
        line.put("session", entry.session());
        try {
            byte[] bytes = (McpJsonDefaults.getMapper().writeValueAsString(line) + "\n")
                    .getBytes(StandardCharsets.UTF_8);
            if (Files.exists(file) && Files.size(file) + bytes.length > maxBytes) {
                rotate();
            }
            if (!Files.exists(file)) {
                OwnerOnlyFile.prepare(file);
            }
            Files.write(file, bytes, StandardOpenOption.APPEND);
        } catch (IOException | RuntimeException e) {
            LOG.log(System.Logger.Level.WARNING, "cannot write audit log {0}: {1}", file, e.toString());
        }
    }

    private void rotate() throws IOException {
        for (int i = keptFiles - 1; i > 0; i--) {
            Path source = i == 1 ? file : archive(i - 1);
            if (Files.exists(source)) {
                Files.move(source, archive(i), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
        }
    }

    private Path archive(int index) {
        String name = file.getFileName().toString();
        return file.resolveSibling(name.endsWith(".jsonl")
                ? name.substring(0, name.length() - 6) + "." + index + ".jsonl" : name + "." + index);
    }
}
