package dev.ccc.stevesmcp.core.tool.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.ccc.stevesmcp.core.port.ModInfo;
import dev.ccc.stevesmcp.core.port.Page;
import dev.ccc.stevesmcp.core.port.ServerInfo;
import dev.ccc.stevesmcp.core.port.ServerReader;
import dev.ccc.stevesmcp.core.tool.ToolArgException;
import dev.ccc.stevesmcp.core.tool.ToolArgs;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ServerToolsTest {

    /** {@code n} dimensions; dimension i has mspt i (so dim_0 is the fastest). */
    private static ServerReader reader(int n) {
        List<ServerInfo.DimensionTick> dims = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            dims.add(new ServerInfo.DimensionTick("mod:dim_" + i, 20.0, i));
        }
        return new ServerReader() {
            @Override
            public ServerInfo serverInfo() {
                return new ServerInfo("1.21.1", "21.1.249", "dev", 1, 0, 20, dims, List.of());
            }

            @Override
            public Page<ModInfo> listMods(String search, int offset, int limit) {
                return Page.of(List.of(), offset, limit);
            }
        };
    }

    private static Map<String, Object> call(ServerReader reader, Map<String, Object> args) {
        return new ServerTools(reader).call("server_info", ToolArgs.of(args, ServerTools.SERVER_INFO));
    }

    @SuppressWarnings("unchecked")
    private static List<String> names(Map<String, Object> answer) {
        return ((List<Map<String, Object>>) answer.get("dimensions")).stream()
                .map(d -> (String) d.get("dimension")).toList();
    }

    @Test
    void defaultListsTheTenSlowestDimensionsSlowestFirst() {
        Map<String, Object> a = call(reader(30), Map.of());
        List<String> names = names(a);
        assertEquals(ServerTools.MAX_DIMENSIONS, names.size());
        assertEquals("mod:dim_29", names.get(0));
        assertEquals("mod:dim_20", names.get(9));
        assertEquals(30, a.get("dimension_count"));
    }

    @Test
    void allDimensionsListsEveryDimension() {
        Map<String, Object> a = call(reader(30), Map.of("all_dimensions", true));
        assertEquals(30, names(a).size());
        assertEquals("mod:dim_0", names(a).get(29));
        assertEquals(30, a.get("dimension_count"));
    }

    @Test
    void fewDimensionsAreAllListedAndTiesSortById() {
        ServerReader tied = new ServerReader() {
            @Override
            public ServerInfo serverInfo() {
                return new ServerInfo("1.21.1", "21.1.249", "dev", 1, 0, 20, List.of(
                        new ServerInfo.DimensionTick("minecraft:the_nether", 20.0, 1.0),
                        new ServerInfo.DimensionTick("minecraft:overworld", 20.0, 5.0),
                        new ServerInfo.DimensionTick("minecraft:the_end", 20.0, 1.0)), List.of());
            }

            @Override
            public Page<ModInfo> listMods(String search, int offset, int limit) {
                return Page.of(List.of(), offset, limit);
            }
        };
        Map<String, Object> a = call(tied, Map.of());
        assertEquals(List.of("minecraft:overworld", "minecraft:the_end", "minecraft:the_nether"), names(a));
        assertEquals(3, a.get("dimension_count"));
    }

    @Test
    void descriptorHasTheOptionalFlagAndRejectsOthers() {
        assertTrue(ServerTools.SERVER_INFO.description().contains("all_dimensions"));
        assertThrows(ToolArgException.class, () -> call(reader(1), Map.of("bogus", 1)));
        assertThrows(ToolArgException.class, () -> call(reader(1), Map.of("all_dimensions", "yes")));
    }
}
