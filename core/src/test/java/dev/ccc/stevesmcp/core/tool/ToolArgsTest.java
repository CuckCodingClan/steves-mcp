package dev.ccc.stevesmcp.core.tool;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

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

    private static final ToolDescriptor POS_TOOL = new ToolDescriptor("pos_tool", "sample",
            ToolDescriptor.schema(Schemas.merge(Schemas.position(), Schemas.paging()), Schemas.POSITION_REQUIRED),
            Capability.WORLD);

    private static ToolArgs pos(Map<String, Object> map) {
        return ToolArgs.of(map, POS_TOOL);
    }

    @Test
    void positionDefaultsToTheOverworld() {
        assertEquals(new BlockPosition("minecraft:overworld", 1, 64, -2),
                pos(Map.of("x", 1, "y", 64, "z", -2)).position());
    }

    @Test
    void positionTakesADimension() {
        assertEquals(new BlockPosition("minecraft:the_nether", 0, 0, 0),
                pos(Map.of("x", 0, "y", 0, "z", 0, "dimension", "the_nether")).position());
        assertEquals("mymod:void", pos(Map.of("x", 0, "y", 0, "z", 0, "dimension", "mymod:void")).position().dimension());
    }

    @Test
    void positionIsRangeChecked() {
        assertThrows(ToolArgException.class, () -> pos(Map.of("x", 0, "y", 2049, "z", 0)).position());
        assertThrows(ToolArgException.class, () -> pos(Map.of("x", 0, "y", -2049, "z", 0)).position());
        assertThrows(ToolArgException.class, () -> pos(Map.of("x", 30_000_001, "y", 0, "z", 0)).position());
        assertThrows(ToolArgException.class, () -> pos(Map.of("x", 0, "y", 0, "z", -30_000_001)).position());
        assertEquals(30_000_000, pos(Map.of("x", 30_000_000, "y", 2048, "z", -30_000_000)).position().x());
    }

    @Test
    void positionRejectsBadDimensionsAndMissingCoordinates() {
        assertThrows(ToolArgException.class,
                () -> pos(Map.of("x", 0, "y", 0, "z", 0, "dimension", "Not A Dim!")).position());
        assertThrows(ToolArgException.class, () -> pos(Map.of("x", 0, "y", 0, "z", 0, "dimension", 5)).position());
        assertThrows(ToolArgException.class, () -> pos(Map.of("x", 0, "y", 0)));
    }

    @Test
    void invalidIdEchoIsCleanedAndCutAtACodePoint() {
        String prefix = "a".repeat(38) + "\u202E" + "\uD83D\uDE00";
        var error = assertThrows(ToolArgException.class,
                () -> pos(Map.of("x", 0, "y", 0, "z", 0, "dimension", prefix + "overshoot")).position());
        assertTrue(error.getMessage().endsWith("a".repeat(38) + " \uD83D\uDE00..."));
    }

    @Test
    void pagingDefaultsAndBounds() {
        assertEquals(new Paging(0, 25), pos(Map.of("x", 0, "y", 0, "z", 0)).paging());
        assertEquals(new Paging(10, 200), pos(Map.of("x", 0, "y", 0, "z", 0, "offset", 10, "limit", 200)).paging());
        assertThrows(ToolArgException.class, () -> pos(Map.of("x", 0, "y", 0, "z", 0, "limit", 201)).paging());
        assertThrows(ToolArgException.class, () -> pos(Map.of("x", 0, "y", 0, "z", 0, "limit", 0)).paging());
        assertThrows(ToolArgException.class, () -> pos(Map.of("x", 0, "y", 0, "z", 0, "offset", -1)).paging());
    }
}
