package dev.ccc.stevesmcp.core.audit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class JsonlAuditLogTest {
    @Test
    void rotationKeepsCurrentAndFourArchivesInOrder(@TempDir Path dir) throws Exception {
        Path current = dir.resolve("stevesmcp-audit.jsonl");
        JsonlAuditLog log = new JsonlAuditLog(current, 256, 5);
        for (int i = 1; i <= 6; i++) {
            log.append(new AuditEntry(Instant.EPOCH, "tool" + i, Map.of(), 0, AuditEntry.OK, 0,
                    "127.0.0.1", "session"));
        }
        for (int i = 0; i < 5; i++) {
            Path file = i == 0 ? current : dir.resolve("stevesmcp-audit." + i + ".jsonl");
            var lines = Files.readAllLines(file);
            assertEquals(1, lines.size());
            assertTrue(lines.getFirst().contains("\"tool\":\"tool" + (6 - i) + "\""));
            assertTrue(lines.getFirst().contains("\"remote\":\"127.0.0.1\""));
            assertTrue(lines.getFirst().contains("\"session\":\"session\""));
            assertTrue(Files.size(file) <= 256);
        }
        assertFalse(Files.exists(dir.resolve("stevesmcp-audit.5.jsonl")));
    }
}
