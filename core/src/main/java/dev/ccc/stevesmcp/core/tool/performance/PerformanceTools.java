package dev.ccc.stevesmcp.core.tool.performance;

import dev.ccc.stevesmcp.core.port.Capability;
import dev.ccc.stevesmcp.core.port.performance.PerformanceReader;
import dev.ccc.stevesmcp.core.port.performance.TickReport;
import dev.ccc.stevesmcp.core.tool.ToolArgs;
import dev.ccc.stevesmcp.core.tool.ToolDescriptor;
import dev.ccc.stevesmcp.core.tool.ToolGroup;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** {@code tick_report}. Always on. */
public final class PerformanceTools implements ToolGroup {

    public static final ToolDescriptor TICK_REPORT = new ToolDescriptor("tick_report",
            "Where the server's tick time goes, one bounded snapshot. Per dimension: TPS, MSPT, loaded chunk "
                    + "count, players, entity count with the top 10 entity types, block entity count with the "
                    + "top 10 block entity types. Plus the 10 chunks with the most block entities + entities "
                    + "(dimension, chunk_x, chunk_z). With the spark mod installed there is a `spark` section: "
                    + "TPS over 10 s/1 min/5 min, MSPT percentiles, CPU of the process and the machine. "
                    + "Per-block-entity tick times are NOT available (that needs instrumentation such as a spark "
                    + "profile); counts show suspects, not proven costs. Only loaded chunks are counted. "
                    + "`truncated_reason` is set when the scan hit its time budget and counts are lower bounds. "
                    + "Use server_info for a cheap TPS check and list_entities / query_blocks to inspect a chunk.",
            ToolDescriptor.schema(Map.of(), List.of()), Capability.PERFORMANCE);

    private final PerformanceReader reader;

    public PerformanceTools(PerformanceReader reader) {
        this.reader = Objects.requireNonNull(reader, "reader");
    }

    @Override
    public Capability capability() {
        return Capability.PERFORMANCE;
    }

    @Override
    public List<ToolDescriptor> tools() {
        return List.of(TICK_REPORT);
    }

    @Override
    public Map<String, Object> call(String toolName, ToolArgs args) {
        if (!TICK_REPORT.name().equals(toolName)) {
            throw new IllegalStateException("no handler for tool " + toolName);
        }
        TickReport r = reader.tickReport();
        Map<String, Object> out = new LinkedHashMap<>();
        List<Map<String, Object>> dims = new ArrayList<>();
        List<String> idle = new ArrayList<>();
        for (TickReport.Dimension d : r.dimensions()) {
            // ATM10 has ~40 dimensions, most of them empty: list those by id only to keep the answer short.
            if (d.loadedChunks() == 0 && d.players() == 0 && d.entityTotal() == 0 && d.blockEntityTotal() == 0) {
                idle.add(d.dimension());
                continue;
            }
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("dimension", d.dimension());
            m.put("tps", round(d.tps()));
            m.put("mspt", round(d.mspt()));
            m.put("loaded_chunks", d.loadedChunks());
            m.put("players", d.players());
            m.put("entity_count", d.entityTotal());
            m.put("top_entities", types(d.topEntities()));
            m.put("block_entity_count", d.blockEntityTotal());
            m.put("top_block_entities", types(d.topBlockEntities()));
            if (!d.complete()) {
                m.put("complete", false);
            }
            dims.add(m);
        }
        out.put("dimensions", dims);
        out.put("idle_dimensions", idle);
        List<Map<String, Object>> chunks = new ArrayList<>();
        for (TickReport.ChunkLoad c : r.topChunks()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("dimension", c.dimension());
            m.put("chunk_x", c.chunkX());
            m.put("chunk_z", c.chunkZ());
            m.put("block_entities", c.blockEntities());
            m.put("entities", c.entities());
            m.put("total", c.total());
            chunks.add(m);
        }
        out.put("top_chunks", chunks);
        if (r.truncatedReason() != null) {
            out.put("truncated", true);
            out.put("truncated_reason", r.truncatedReason());
        }
        out.put("block_entity_tick_times", "unavailable without instrumentation; use a spark profiler run");
        if (r.spark() != null) {
            out.put("spark", spark(r.spark()));
        }
        return out;
    }

    private static List<Map<String, Object>> types(List<TickReport.TypeCount> list) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (TickReport.TypeCount t : list) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("type", t.type());
            m.put("count", t.count());
            out.add(m);
        }
        return out;
    }

    private static Map<String, Object> spark(TickReport.Spark s) {
        Map<String, Object> out = new LinkedHashMap<>();
        if (s.tps() != null) {
            out.put("tps", windows(s.tps(), "10s", "1m", "5m"));
        }
        if (!s.mspt().isEmpty()) {
            List<Map<String, Object>> list = new ArrayList<>();
            for (TickReport.MsptWindow w : s.mspt()) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("window", w.window());
                m.put("mean", round(w.mean()));
                m.put("median", round(w.median()));
                m.put("p95", round(w.p95()));
                m.put("p99", round(w.p99()));
                list.add(m);
            }
            out.put("mspt", list);
        }
        if (s.cpuProcess() != null) {
            out.put("cpu_process", windows(s.cpuProcess(), "10s", "1m", "15m"));
        }
        if (s.cpuSystem() != null) {
            out.put("cpu_system", windows(s.cpuSystem(), "10s", "1m", "15m"));
        }
        return out;
    }

    private static Map<String, Object> windows(TickReport.Windows w, String a, String b, String c) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put(a, round(w.w1()));
        m.put(b, round(w.w2()));
        m.put(c, round(w.w3()));
        return m;
    }

    private static double round(double value) {
        return Double.isFinite(value) ? Math.round(value * 100.0) / 100.0 : 0.0;
    }
}
