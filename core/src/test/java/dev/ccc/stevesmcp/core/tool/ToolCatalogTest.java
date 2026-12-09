package dev.ccc.stevesmcp.core.tool;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.ccc.stevesmcp.core.port.Readers;
import dev.ccc.stevesmcp.core.port.ServerInfo;
import dev.ccc.stevesmcp.core.port.ServerReader;
import dev.ccc.stevesmcp.core.port.ModInfo;
import dev.ccc.stevesmcp.core.port.Page;
import io.modelcontextprotocol.spec.McpSchema;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ToolCatalogTest {

    private static final ServerReader READER = new ServerReader() {
        @Override
        public ServerInfo serverInfo() {
            throw new UnsupportedOperationException();
        }

        @Override
        public Page<ModInfo> listMods(String search, int offset, int limit) {
            throw new UnsupportedOperationException();
        }
    };

    private static List<String> names(ToolCatalog catalog) {
        return catalog.tools().stream().map(ToolDescriptor::name).toList();
    }

    @Test
    void noReadersMeansNoTools() {
        assertTrue(ToolCatalog.available(Readers.builder().build(), Set.of()).tools().isEmpty());
    }

    @Test
    void serverReaderOffersServerTools() {
        Readers readers = Readers.builder().server(READER).build();
        assertEquals(List.of("server_info", "list_mods"), names(ToolCatalog.available(readers, Set.of())));
    }

    @Test
    void disabledToolsAreHidden() {
        Readers readers = Readers.builder().server(READER).build();
        assertEquals(List.of("server_info"), names(ToolCatalog.available(readers, Set.of("list_mods"))));
    }

    @Test
    void everyDescriptorIsStrictAndReadOnly() {
        for (ToolDescriptor tool : ToolCatalog.all()) {
            McpSchema.JsonSchema schema = tool.inputSchema();
            assertEquals("object", schema.type(), tool.name());
            assertEquals(Boolean.FALSE, schema.additionalProperties(), tool.name());
            assertTrue(schema.required() != null, tool.name() + " lists required explicitly");
            McpSchema.Tool wire = tool.toTool();
            assertEquals(Boolean.TRUE, wire.annotations().readOnlyHint(), tool.name());
            assertFalse(Boolean.TRUE.equals(wire.annotations().destructiveHint()), tool.name());
            assertTrue(tool.name().matches("[a-z][a-z0-9_]*"), tool.name());
        }
    }
}
