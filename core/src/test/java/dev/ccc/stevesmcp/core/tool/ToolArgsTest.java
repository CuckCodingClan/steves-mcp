package dev.ccc.stevesmcp.core.tool;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.ccc.stevesmcp.core.port.Capability;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ToolArgsTest {

    private static final ToolDescriptor TOOL = new ToolDescriptor("sample_tool", "sample",
            ToolDescriptor.schema(Map.of(
                    "count", Map.of("type", "integer"),
                    "name", Map.of("type", "string"),
                    "flag", Map.of("type", "boolean"),
                    "item", Map.of("type", "string")), List.of("count")), Capability.SERVER);

    private static ToolArgs args(Map<String, Object> map) {
        return ToolArgs.of(map, TOOL);
    }

    @Test
    void unknownArgumentsAreRejected() {
        assertThrows(ToolArgException.class, () -> args(Map.of("count", 1, "bogus", 2)));
    }

    @Test
    void missingRequiredIsRejected() {
        assertThrows(ToolArgException.class, () -> args(Map.of()));
        assertThrows(ToolArgException.class, () -> args(null));
    }

    @Test
    void integersAreTypeAndRangeChecked() {
        assertEquals(5, args(Map.of("count", 5)).requiredInt("count", 1, 10));
        assertEquals(5, args(Map.of("count", 5.0)).requiredInt("count", 1, 10));
        assertThrows(ToolArgException.class, () -> args(Map.of("count", "5")).requiredInt("count", 1, 10));
        assertThrows(ToolArgException.class, () -> args(Map.of("count", 5.5)).requiredInt("count", 1, 10));
        assertThrows(ToolArgException.class, () -> args(Map.of("count", 0)).requiredInt("count", 1, 10));
        assertThrows(ToolArgException.class, () -> args(Map.of("count", 11)).requiredInt("count", 1, 10));
        assertThrows(ToolArgException.class, () -> args(Map.of("count", 1L << 40)).requiredInt("count", 1, 10));
    }

    @Test
    void optionalIntegerFallsBack() {
        assertEquals(7, args(Map.of("count", 1)).optionalInt("name", 7, 0, 10));
    }

    @Test
    void stringsAreTypeAndLengthChecked() {
        assertEquals("abc", args(Map.of("count", 1, "name", "abc")).optionalString("name", "", 5));
        assertEquals("", args(Map.of("count", 1)).optionalString("name", "", 5));
        assertThrows(ToolArgException.class, () -> args(Map.of("count", 1, "name", 3)).optionalString("name", "", 5));
        assertThrows(ToolArgException.class,
                () -> args(Map.of("count", 1, "name", "toolong")).optionalString("name", "", 5));
    }

    @Test
    void booleansAreTypeChecked() {
        assertEquals(true, args(Map.of("count", 1, "flag", true)).optionalBoolean("flag", false));
        assertThrows(ToolArgException.class,
                () -> args(Map.of("count", 1, "flag", "yes")).optionalBoolean("flag", false));
    }

    @Test
    void resourceIdsAreValidatedAndNormalised() {
        assertEquals("minecraft:stone", args(Map.of("count", 1, "item", "stone")).requiredResourceId("item"));
        assertEquals("ae2:controller", args(Map.of("count", 1, "item", "ae2:controller")).requiredResourceId("item"));
        assertThrows(ToolArgException.class,
                () -> args(Map.of("count", 1, "item", "Bad Id!")).requiredResourceId("item"));
        assertThrows(ToolArgException.class, () -> args(Map.of("count", 1)).requiredResourceId("item"));
    }
}
