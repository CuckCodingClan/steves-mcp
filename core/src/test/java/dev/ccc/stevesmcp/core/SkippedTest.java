package dev.ccc.stevesmcp.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.ccc.stevesmcp.core.audit.AuditLog;
import dev.ccc.stevesmcp.core.port.Capability;
import dev.ccc.stevesmcp.core.port.Skipped;
import dev.ccc.stevesmcp.core.tool.ToolArgs;
import dev.ccc.stevesmcp.core.tool.ToolDescriptor;
import dev.ccc.stevesmcp.core.tool.ToolDispatcher;
import dev.ccc.stevesmcp.core.tool.ToolGroup;
import io.modelcontextprotocol.spec.McpSchema;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class SkippedTest {

    static final ToolDescriptor LIST = new ToolDescriptor("list", "test tool",
            ToolDescriptor.schema(Map.of(), List.of()), Capability.SERVER);

    /** A group whose reader skips {@code skips} elements per call. */
    private static ToolGroup group(int skips) {
        return new ToolGroup() {
            @Override
            public Capability capability() {
                return Capability.SERVER;
            }

            @Override
            public List<ToolDescriptor> tools() {
                return List.of(LIST);
            }

            @Override
            public Map<String, Object> call(String toolName, ToolArgs args) {
                for (int i = 0; i < skips; i++) {
                    Skipped.one(new IllegalStateException("odd modded entry"));
                }
                return Map.of("items", List.of("a"));
            }
        };
    }

    private static String call(ToolGroup group) {
        ToolDispatcher dispatcher = new ToolDispatcher(TestSupport.catalog(group), TestSupport.DIRECT, AuditLog.NONE,
                Duration.ofSeconds(2), 8);
        McpSchema.CallToolResult result = dispatcher.call(LIST, Map.of());
        assertFalse(Boolean.TRUE.equals(result.isError()));
        return ((McpSchema.TextContent) result.content().get(0)).text();
    }

    @Test
    void skippedElementsAreCountedInTheAnswer() {
        String text = call(group(2));
        assertTrue(text.contains("\"skipped\":2"), text);
        assertTrue(text.contains("\"items\":[\"a\"]"), text);
    }

    @Test
    void noSkippedFieldWhenNothingWasSkipped() {
        String text = call(group(0));
        assertFalse(text.contains("skipped"), text);
    }

    @Test
    void aLeftoverCountFromOutsideACallDoesNotLeakIntoTheNextAnswer() {
        Skipped.one(new IllegalStateException("outside any call"));
        String text = call(group(1));
        assertTrue(text.contains("\"skipped\":1"), text);
        assertEquals(0, Skipped.take());
    }
}
