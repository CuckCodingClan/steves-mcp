package dev.ccc.stevesmcp.core.tool.storage;

import dev.ccc.stevesmcp.core.port.storage.StorageSearchReader.*;
import dev.ccc.stevesmcp.core.tool.BlockPosition;
import java.util.*;

final class StorageMerge {
    record Via(String id, String type) {}
    record Merged(Map<String, Via> contained, Map<BlockPosition, Via> via,
                  Map<BlockPosition, List<String>> overlaps, Map<BlockPosition, Via> uncertain,
                  long total, long loose, int looseContainers) {}

    static Merged merge(Scan scan) {
        var ordered = scan.systems().stream().filter(s -> s.unavailable() == null && !s.countCut())
                .sorted(Comparator.comparingLong(SystemHit::count).reversed().thenComparing(SystemHit::id)).toList();
        Map<String, List<Link>> edges = new HashMap<>();
        for (var s : ordered) edges.put(s.id(), new ArrayList<>());
        for (var link : scan.links()) {
            if (edges.containsKey(link.from())) edges.get(link.from()).add(link);
        }
        Map<String, Map<String, String>> reach = new LinkedHashMap<>();
        for (var s : ordered) {
            Map<String, String> reached = new LinkedHashMap<>();
            reached.put(s.id(), "");
            Deque<String> queue = new ArrayDeque<>();
            queue.add(s.id());
            while (!queue.isEmpty()) {
                String from = queue.removeFirst();
                for (var edge : edges.get(from)) {
                    String target = edge.targetSystem();
                    if (edge.exact() && edges.containsKey(target) && !reached.containsKey(target)) {
                        reached.put(target, edge.type());
                        queue.addLast(target);
                    }
                }
            }
            reach.put(s.id(), reached);
        }
        // A root has no upstream component. Within a cycle keep the largest count, then id.
        List<SystemHit> roots = new ArrayList<>();
        for (var s : ordered) {
            boolean upstream = reach.entrySet().stream().anyMatch(e -> e.getValue().containsKey(s.id())
                    && !reach.get(s.id()).containsKey(e.getKey()));
            if (!upstream && roots.stream().noneMatch(r -> reach.get(r.id()).containsKey(s.id()))) roots.add(s);
        }
        Map<String, Via> contained = new LinkedHashMap<>();
        Map<BlockPosition, Via> via = new HashMap<>(), uncertain = new HashMap<>();
        Map<BlockPosition, Set<String>> owners = new HashMap<>();
        long total = 0;
        for (var root : roots) {
            total += root.count();
            for (var child : reach.get(root.id()).entrySet()) {
                if (!child.getKey().equals(root.id())) {
                    contained.putIfAbsent(child.getKey(), new Via(root.id(), child.getValue()));
                }
                for (var edge : edges.get(child.getKey())) {
                    if (edge.pos() == null || edge.targetSystem() != null) continue;
                    if (edge.exact()) {
                        via.putIfAbsent(edge.pos(), new Via(root.id(), edge.type()));
                        owners.computeIfAbsent(edge.pos(), unused -> new LinkedHashSet<>()).add(root.id());
                    } else {
                        uncertain.putIfAbsent(edge.pos(), new Via(root.id(), edge.type()));
                    }
                }
            }
        }
        Map<BlockPosition, List<String>> overlaps = new HashMap<>();
        long loose = 0;
        int looseContainers = 0;
        for (var hit : scan.containers()) {
            var systems = owners.get(hit.pos());
            if (systems == null) {
                loose += hit.count();
                looseContainers++;
            } else if (systems.size() > 1) {
                overlaps.put(hit.pos(), List.copyOf(systems));
                total -= (systems.size() - 1L) * hit.count();
            }
        }
        // A cut count is a lower bound, but cannot justify any via/overlap corrections.
        for (var s : scan.systems()) if (s.countCut() && s.unavailable() == null) total += s.count();
        return new Merged(contained, via, overlaps, uncertain, Math.max(0, total + loose), loose, looseContainers);
    }
}
