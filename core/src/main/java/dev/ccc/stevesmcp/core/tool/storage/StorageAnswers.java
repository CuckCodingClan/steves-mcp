package dev.ccc.stevesmcp.core.tool.storage;

import dev.ccc.stevesmcp.core.port.storage.StorageSearchReader.*;
import dev.ccc.stevesmcp.core.text.UntrustedText;
import dev.ccc.stevesmcp.core.tool.BlockPosition;
import java.util.*;

final class StorageAnswers {
    static Map<String, Object> pos(BlockPosition p) {
        return new LinkedHashMap<>(Map.of("x", p.x(), "y", p.y(), "z", p.z(), "dimension", p.dimension()));
    }

    private static Map<String, Object> system(SystemHit s) {
        var row = pos(s.pos());
        row.put("distance", s.distance());
        if (s.frequency() != null) row.put("frequency", UntrustedText.clean(s.frequency(), 100));
        return row;
    }

    static void networks(Map<String, Object> out, Scan scan, StorageMerge.Merged merged, int limit) {
        List<Map<String, Object>> rows = new ArrayList<>(), contained = new ArrayList<>();
        var sorted = scan.systems().stream().sorted(Comparator.comparingDouble(SystemHit::distance)
                .thenComparing(SystemHit::id)).toList();
        var links = new HashMap<String, Integer>();
        for (Link link : scan.links()) links.merge(link.from(), 1, Integer::sum);
        for (var s : sorted) {
            var parent = merged.contained().get(s.id());
            if (parent != null) contained.add(Map.of("id", s.id(), "in", parent.id(), "link", parent.type()));
            if (rows.size() == limit) continue;
            var row = system(s);
            row.putAll(s.facts());
            row.put("id", s.id());
            row.put("kind", s.kind());
            row.put("members_seen", s.members());
            row.put("online", s.online());
            row.put("storage_links", links.getOrDefault(s.id(), 0));
            rows.add(row);
        }
        out.put("networks", rows);
        out.put("total", sorted.size());
        out.put("has_more", sorted.size() > rows.size());
        out.put("contained", contained);
        if (rows.stream().anyMatch(row -> row.containsKey("frequency"))) out.put("untrusted", true);
    }

    static void search(Map<String, Object> out, Scan scan, StorageMerge.Merged merge, Query query,
                       String sort, int limit) {
        if (query.item() != null) out.put("item", query.item());
        else {
            out.put("tag", query.tag());
            out.put("tag_items", scan.tagItems());
            out.put("tag_items_cut", scan.tagItemsCut());
        }
        List<Map<String, Object>> sources = new ArrayList<>(), notCounted = new ArrayList<>();
        for (SystemHit s : scan.systems().stream().sorted(Comparator.comparingLong(SystemHit::count).reversed()
                .thenComparing(SystemHit::id)).toList()) {
            var parent = merge.contained().get(s.id());
            if (s.unavailable() != null) {
                notCounted.add(Map.of("network", s.id(), "reason", "offline", "detail", s.unavailable()));
            } else if (parent != null) {
                notCounted.add(Map.of("network", s.id(), "reason", "included_in", "by", parent.id(), "count", s.count()));
            } else {
                var row = system(s);
                row.put("source", s.kind()); row.put("network", s.id());
                row.put("count", s.count()); row.put("variants", s.variants());
                if (s.countCut()) row.put("count_cut", true);
                var includes = new ArrayList<String>();
                merge.contained().forEach((id, by) -> { if (by.id().equals(s.id())) includes.add(id); });
                long linked = merge.via().values().stream().filter(v -> v.id().equals(s.id())).count();
                if (linked > 0) includes.add("containers:" + linked);
                if (!includes.isEmpty()) row.put("includes", includes);
                sources.add(row);
            }
        }
        if (merge.looseContainers() > 0) sources.add(Map.of("source", "containers", "count", merge.loose(),
                "containers", merge.looseContainers()));
        sources.sort(Comparator.comparingLong((Map<String, Object> m) -> ((Number) m.get("count")).longValue()).reversed());
        var byDistance = Comparator.comparingDouble(ContainerHit::distance);
        var sorted = scan.containers().stream().sorted((sort.equals("count")
                ? Comparator.comparingLong(ContainerHit::count).reversed().thenComparing(byDistance) : byDistance)
                .thenComparingInt(h -> h.pos().x()).thenComparingInt(h -> h.pos().y()).thenComparingInt(h -> h.pos().z())).toList();
        List<Map<String, Object>> locations = new ArrayList<>(), overlaps = new ArrayList<>(), uncertain = new ArrayList<>();
        for (var hit : sorted) {
            var p = hit.pos();
            var row = pos(p);
            row.put("count", hit.count());
            var via = merge.via().get(p);
            if (merge.overlaps().containsKey(p)) {
                var overlap = new LinkedHashMap<>(row);
                overlap.put("in", merge.overlaps().get(p)); overlaps.add(overlap);
            }
            if (via == null && merge.uncertain().containsKey(p)) {
                var maybe = new LinkedHashMap<>(row);
                var link = merge.uncertain().get(p);
                maybe.put("maybe_via", link.id()); maybe.put("reason", link.type() + "_target_uncertain");
                uncertain.add(maybe);
            }
            if (locations.size() == limit) continue;
            row.put("distance", hit.distance()); row.put("block", hit.block());
            if (via != null) { row.put("via", via.id()); row.put("link", via.type()); }
            locations.add(row);
        }
        out.put("total", merge.total()); out.put("sources", sources); out.put("not_counted", notCounted);
        out.put("locations", locations); out.put("locations_total", sorted.size());
        out.put("has_more", sorted.size() > locations.size());
        out.put("uncertain", uncertain); out.put("overlaps", overlaps);
        out.put("approximate", !uncertain.isEmpty() || !overlaps.isEmpty() || scan.cut() != null);
        if (sources.stream().anyMatch(row -> row.containsKey("frequency"))) out.put("untrusted", true);
    }
}
