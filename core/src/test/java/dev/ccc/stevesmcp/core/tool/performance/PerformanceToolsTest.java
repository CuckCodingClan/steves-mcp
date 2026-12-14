package dev.ccc.stevesmcp.core.tool.performance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.ccc.stevesmcp.core.port.Capability;
import dev.ccc.stevesmcp.core.port.performance.TickReport;
import dev.ccc.stevesmcp.core.port.performance.TopCounts;
import dev.ccc.stevesmcp.core.tool.ToolArgException;
import dev.ccc.stevesmcp.core.tool.ToolArgs;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class PerformanceToolsTest {

    private static TickReport.Dimension dim(String id, boolean complete) {
        return new TickReport.Dimension(id, 19.5, 12.345, 40, 2, 7,
                List.of(new TickReport.TypeCount("minecraft:pig", 5), new TickReport.TypeCount("minecraft:cow", 2)),
                3, List.of(new TickReport.TypeCount("minecraft:chest", 3)), complete);
    }

    private static Map<String, Object> call(TickReport report) {
        return new PerformanceTools(() -> report).call("tick_report",
                ToolArgs.of(Map.of(), PerformanceTools.TICK_REPORT));
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> list(Object o) {
        return (List<Map<String, Object>>) o;
    }

    @Test
    void descriptorIsPerformanceCapabilityAndSaysTickTimesAreUnavailable() {
        PerformanceTools tools = new PerformanceTools(() -> null);
        assertEquals(Capability.PERFORMANCE, tools.capability());
        assertEquals(List.of(PerformanceTools.TICK_REPORT), tools.tools());
        assertTrue(PerformanceTools.TICK_REPORT.description().contains("Per-block-entity tick times are NOT available"));
    }

    @Test
    void answersDimensionsChunksAndNoSparkSection() {
        Map<String, Object> out = call(new TickReport(List.of(dim("minecraft:overworld", true)),
                List.of(new TickReport.ChunkLoad("minecraft:overworld", -3, 4, 3, 7)), null, null));
        Map<String, Object> d = list(out.get("dimensions")).get(0);
        assertEquals("minecraft:overworld", d.get("dimension"));
        assertEquals(19.5, d.get("tps"));
        assertEquals(12.35, d.get("mspt"));
        assertEquals(40, d.get("loaded_chunks"));
        assertEquals(2, d.get("players"));
        assertEquals(7L, d.get("entity_count"));
        assertEquals("minecraft:pig", list(d.get("top_entities")).get(0).get("type"));
        assertEquals(5L, list(d.get("top_entities")).get(0).get("count"));
        assertEquals(3L, d.get("block_entity_count"));
        assertFalse(d.containsKey("complete"));
        Map<String, Object> c = list(out.get("top_chunks")).get(0);
        assertEquals(-3, c.get("chunk_x"));
        assertEquals(4, c.get("chunk_z"));
        assertEquals(10L, c.get("total"));
        assertFalse(out.containsKey("spark"));
        assertFalse(out.containsKey("truncated"));
        assertTrue(out.containsKey("block_entity_tick_times"));
    }

    @Test
    void truncationIsReported() {
        Map<String, Object> out = call(new TickReport(List.of(dim("minecraft:the_nether", false)), List.of(),
                "time", null));
        assertEquals(true, out.get("truncated"));
        assertEquals("time", out.get("truncated_reason"));
        assertEquals(false, list(out.get("dimensions")).get(0).get("complete"));
    }

    @Test
    void sparkSectionWhenPresent() {
        TickReport.Spark spark = new TickReport.Spark(new TickReport.Windows(20, 19.9, 19.8),
                List.of(new TickReport.MsptWindow("10s", 10, 9, 20, 30)),
                new TickReport.Windows(0.1, 0.2, 0.3), null);
        Map<String, Object> out = call(new TickReport(List.of(), List.of(), null, spark));
        @SuppressWarnings("unchecked")
        Map<String, Object> s = (Map<String, Object>) out.get("spark");
        @SuppressWarnings("unchecked")
        Map<String, Object> tps = (Map<String, Object>) s.get("tps");
        assertEquals(19.9, tps.get("1m"));
        assertEquals(30.0, list(s.get("mspt")).get(0).get("p99"));
        assertTrue(s.containsKey("cpu_process"));
        assertFalse(s.containsKey("cpu_system"));
    }

    @Test
    void rejectsArguments() {
        assertThrows(ToolArgException.class, () -> ToolArgs.of(Map.of("x", 1), PerformanceTools.TICK_REPORT));
    }

    @Test
    void topCountsSortAndCap() {
        Map<String, Long> counts = new LinkedHashMap<>();
        for (int i = 0; i < 15; i++) {
            counts.put("m:t" + (char) ('a' + i), (long) (i % 3));
        }
        List<TickReport.TypeCount> top = TopCounts.top(counts, 10);
        assertEquals(10, top.size());
        assertEquals(2, top.get(0).count());
        assertEquals("m:tc", top.get(0).type());
        List<TickReport.ChunkLoad> chunks = new ArrayList<>();
        chunks.add(new TickReport.ChunkLoad("b", 0, 0, 1, 1));
        chunks.add(new TickReport.ChunkLoad("a", 5, 5, 1, 1));
        chunks.add(new TickReport.ChunkLoad("c", 0, 0, 9, 0));
        List<TickReport.ChunkLoad> best = TopCounts.topChunks(chunks, 2);
        assertEquals("c", best.get(0).dimension());
        assertEquals("a", best.get(1).dimension());
        assertNull(new TickReport(List.of(), List.of(), null, null).spark());
    }

    @Test
    void emptyDimensionsAreListedByIdOnly() {
        TickReport.Dimension empty = new TickReport.Dimension("ad_astra:mars", 20.0, 0.02, 0, 0, 0, List.of(), 0,
                List.of(), true);
        Map<String, Object> out = call(new TickReport(List.of(dim("minecraft:overworld", true), empty), List.of(),
                null, null));
        assertEquals(1, list(out.get("dimensions")).size());
        assertEquals(List.of("ad_astra:mars"), out.get("idle_dimensions"));
    }
}
