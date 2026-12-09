package dev.ccc.stevesmcp.core.tool;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.ccc.stevesmcp.core.port.Capability;
import dev.ccc.stevesmcp.core.port.ModInfo;
import dev.ccc.stevesmcp.core.port.Page;
import dev.ccc.stevesmcp.core.port.ServerInfo;
import dev.ccc.stevesmcp.core.port.ServerReader;
import dev.ccc.stevesmcp.core.tool.server.ServerTools;
import io.modelcontextprotocol.spec.McpSchema;
import java.util.List;
import java.util.Map;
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

    /** A group with the given tool names, each taking no arguments. */
    private record NamedGroup(List<String> names) implements ToolGroup {
        @Override
        public Capability capability() {
            return Capability.WORLD;
        }

        @Override
        public List<ToolDescriptor> tools() {
            return names.stream().map(n -> new ToolDescriptor(n, "d",
                    ToolDescriptor.schema(Map.of(), List.of()), Capability.WORLD)).toList();
        }

        @Override
        public Map<String, Object> call(String toolName, ToolArgs args) {
            return Map.of();
        }
    }

    private static List<String> names(ToolCatalog catalog) {
        return catalog.tools().stream().map(ToolDescriptor::name).toList();
    }

    @Test
    void noGroupsMeansNoTools() {
        assertTrue(ToolCatalog.available(List.of(), Set.of()).tools().isEmpty());
    }

    @Test
    void serverGroupOffersServerTools() {
        ToolCatalog catalog = ToolCatalog.available(List.of(new ServerTools(READER)), Set.of());
        assertEquals(List.of("server_info", "list_mods"), names(catalog));
    }

    @Test
    void toolsComeInGroupOrder() {
        ToolCatalog catalog = ToolCatalog.available(
                List.of(new NamedGroup(List.of("b_tool", "a_tool")), new ServerTools(READER)), Set.of());
        assertEquals(List.of("b_tool", "a_tool", "server_info", "list_mods"), names(catalog));
    }

    @Test
    void disabledToolsAreHidden() {
        ToolCatalog catalog = ToolCatalog.available(List.of(new ServerTools(READER)), Set.of("list_mods"));
        assertEquals(List.of("server_info"), names(catalog));
        assertTrue(catalog.groupFor("list_mods").isEmpty());
    }

    @Test
    void groupForFindsTheOwner() {
        ServerTools server = new ServerTools(READER);
        NamedGroup other = new NamedGroup(List.of("other_tool"));
        ToolCatalog catalog = ToolCatalog.available(List.of(server, other), Set.of());
        assertSame(server, catalog.groupFor("list_mods").orElseThrow());
        assertSame(other, catalog.groupFor("other_tool").orElseThrow());
        assertTrue(catalog.groupFor("nope").isEmpty());
    }

    @Test
    void duplicateToolNamesAcrossGroupsAreRejected() {
        List<ToolGroup> groups = List.of(new ServerTools(READER), new NamedGroup(List.of("list_mods")));
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> ToolCatalog.available(groups, Set.of()));
        assertTrue(e.getMessage().contains("list_mods"), e.getMessage());
    }

    @Test
    void duplicateToolNamesAreRejectedEvenWhenDisabled() {
        List<ToolGroup> groups = List.of(new NamedGroup(List.of("same")), new NamedGroup(List.of("same")));
        assertThrows(IllegalArgumentException.class, () -> ToolCatalog.available(groups, Set.of("same")));
    }

    @Test
    void everyDescriptorIsStrictAndReadOnly() {
        for (ToolDescriptor tool : new ServerTools(READER).tools()) {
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
