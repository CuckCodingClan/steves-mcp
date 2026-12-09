package dev.ccc.stevesmcp.core.tool;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.ccc.stevesmcp.core.port.Capability;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

class SchemasTest {

    @Test
    void buildersProduceTypedProperties() {
        assertEquals("string", Schemas.string(10, "d").get("type"));
        assertEquals(10, Schemas.string(10, "d").get("maxLength"));
        assertEquals("integer", Schemas.integer(1, 5, "d").get("type"));
        assertEquals("boolean", Schemas.bool("d").get("type"));
        assertEquals(List.of("a", "b"), Schemas.enumOf(List.of("a", "b"), "d").get("enum"));
    }

    @Test
    void resourceIdPatternAcceptsIdsAndRejectsJunk() {
        Pattern pattern = Pattern.compile((String) Schemas.resourceId("d").get("pattern"));
        assertTrue(pattern.matcher("minecraft:stone").matches());
        assertTrue(pattern.matcher("ae2:cable/glass").matches());
        assertTrue(!pattern.matcher("Bad Id!").matches());
    }

    @Test
    void positionAndPagingBuildAValidDescriptor() {
        ToolDescriptor tool = new ToolDescriptor("sample_tool", "d", ToolDescriptor.schema(
                Schemas.merge(Schemas.position(), Schemas.paging()), Schemas.POSITION_REQUIRED), Capability.WORLD);
        Map<String, Object> props = tool.inputSchema().properties();
        assertEquals(List.of("x", "y", "z", "dimension", "offset", "limit"), List.copyOf(props.keySet()));
        assertEquals(List.of("x", "y", "z"), tool.inputSchema().required());
    }
}
