package dev.ccc.stevesmcp.core.tool;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.ccc.stevesmcp.core.port.Page;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class AnswersTest {

    @Test
    void pageHasTheStandardShape() {
        Page<Integer> page = Page.of(List.of(1, 2, 3, 4, 5), 1, 2);
        List<Map<String, Object>> items = List.of(Map.of("n", 2), Map.of("n", 3));
        Map<String, Object> out = Answers.page(items, page, true);
        assertEquals(List.of("items", "total", "offset", "has_more", "untrusted"), List.copyOf(out.keySet()));
        assertEquals(items, out.get("items"));
        assertEquals(5, out.get("total"));
        assertEquals(1, out.get("offset"));
        assertEquals(true, out.get("has_more"));
        assertEquals(true, out.get("untrusted"));
    }

    @Test
    void lastPageHasNoMoreAndCanBeTrusted() {
        Map<String, Object> out = Answers.page(List.of(), Page.of(List.of(1), 5, 10), false);
        assertEquals(false, out.get("has_more"));
        assertEquals(false, out.get("untrusted"));
    }

    @Test
    void stackKeepsCountsBeyondInt() {
        Map<String, Object> stack = Answers.stack("minecraft:cobblestone", 5_000_000_000L);
        assertEquals(Map.of("item", "minecraft:cobblestone", "count", 5_000_000_000L), stack);
        assertEquals(Long.class, stack.get("count").getClass());
    }

    @Test
    void notLoadedNamesThePosition() {
        Map<String, Object> out = Answers.notLoaded(new BlockPosition("minecraft:the_nether", 1, 64, -3));
        assertEquals(Map.of("loaded", false, "dimension", "minecraft:the_nether", "x", 1, "y", 64, "z", -3), out);
    }
}
