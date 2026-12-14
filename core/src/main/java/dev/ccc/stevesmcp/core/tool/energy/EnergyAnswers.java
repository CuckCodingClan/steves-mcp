package dev.ccc.stevesmcp.core.tool.energy;

import dev.ccc.stevesmcp.core.port.energy.EnergyReader.*;
import dev.ccc.stevesmcp.core.tool.BlockPosition;
import java.util.*;
import java.util.regex.Pattern;

final class EnergyAnswers {
    static final long BIG_STORAGE_FE = 1_000_000L;
    private static final Pattern STORAGE_ID =
            Pattern.compile("battery|cell|cube|capacitor|energy_storage|induction|matrix");
    private static final List<String> GROUPS = List.of("storage", "generators", "machines");

    static Map<String, Object> pos(BlockPosition p) {
        return new LinkedHashMap<>(Map.of("x", p.x(), "y", p.y(), "z", p.z(), "dimension", p.dimension()));
    }

    static String group(Entry e) {
        if (e.storage() || e.capacityFe() >= BIG_STORAGE_FE || STORAGE_ID.matcher(e.block()).find()) return "storage";
        return e.canExtract() && !e.canReceive() ? "generators" : "machines";
    }

    private static Map<String, Object> row(Entry e, String group) {
        var m = pos(e.pos());
        m.put("block", e.block());
        m.put("source", e.source());
        m.put("group", group);
        m.put("stored_fe", e.storedFe());
        m.put("capacity_fe", e.capacityFe());
        m.put("distance", Math.round(e.distance() * 10) / 10.0);
        if (e.members() > 1) m.put("members_seen", e.members());
        return m;
    }

    static void fill(Map<String, Object> out, Scan scan, int limit) {
        long stored = 0, capacity = 0;
        Map<String, long[]> groups = new LinkedHashMap<>();
        for (String g : GROUPS) groups.put(g, new long[3]);
        List<Entry> storages = new ArrayList<>();
        for (Entry e : scan.entries()) {
            String g = group(e);
            long[] t = groups.get(g);
            t[0]++; t[1] = add(t[1], e.storedFe()); t[2] = add(t[2], e.capacityFe());
            stored = add(stored, e.storedFe());
            capacity = add(capacity, e.capacityFe());
            if (g.equals("storage")) storages.add(e);
        }
        out.put("totals", Map.of("stored_fe", stored, "capacity_fe", capacity, "entries", scan.entries().size()));
        Map<String, Object> gm = new LinkedHashMap<>();
        groups.forEach((g, t) -> gm.put(g, Map.of("count", t[0], "stored_fe", t[1], "capacity_fe", t[2])));
        out.put("groups", gm);
        storages.sort(Comparator.comparingLong(Entry::storedFe).reversed()
                .thenComparing(Comparator.comparingLong(Entry::capacityFe).reversed())
                .thenComparingInt(e -> e.pos().x()).thenComparingInt(e -> e.pos().y())
                .thenComparingInt(e -> e.pos().z()));
        List<Map<String, Object>> top = new ArrayList<>();
        for (Entry e : storages) { if (top.size() == limit) break; top.add(row(e, "storage")); }
        out.put("top_storages", top);
        out.put("top_storages_total", storages.size());
        out.put("not_counted", notCounted(scan.flux()));
        out.put("sources_unavailable", scan.unavailable());
        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("chunks", scan.chunks());
        stats.put("chunks_unloaded", scan.unloaded());
        stats.put("block_entities", scan.blockEntities());
        stats.put("truncated", scan.cut() != null);
        stats.put("truncated_reason", scan.cut());
        stats.put("elapsed_ms", scan.elapsedMillis());
        out.put("scan", stats);
    }

    private static List<Map<String, Object>> notCounted(List<Flux> flux) {
        Map<String, List<Flux>> byBlock = new TreeMap<>();
        for (Flux f : flux) byBlock.computeIfAbsent(f.block(), k -> new ArrayList<>()).add(f);
        List<Map<String, Object>> rows = new ArrayList<>();
        byBlock.forEach((block, list) -> {
            var nearest = list.stream().min(Comparator.comparingDouble(Flux::distance)).orElseThrow();
            var m = pos(nearest.pos());
            m.put("block", block);
            m.put("count", list.size());
            m.put("reason", "Flux Networks energy lives in networks, not in the block");
            m.put("hint", "Use the flux_* tools for Flux Networks.");
            rows.add(m);
        });
        return rows;
    }

    private static long add(long a, long b) {
        long r = a + b;
        return ((a ^ r) & (b ^ r)) < 0 ? Long.MAX_VALUE : r;
    }
}
