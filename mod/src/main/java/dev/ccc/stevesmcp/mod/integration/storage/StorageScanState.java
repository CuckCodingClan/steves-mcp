package dev.ccc.stevesmcp.mod.integration.storage;

import dev.ccc.stevesmcp.core.port.Skipped;
import dev.ccc.stevesmcp.core.port.storage.StorageSearchReader.*;
import dev.ccc.stevesmcp.core.tool.BlockPosition;
import dev.ccc.stevesmcp.mod.storage.*;
import java.util.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;

final class StorageScanState {
    private final ServerLevel level;
    private final List<StorageProbe> probes;
    private final ItemMatcher matcher;
    private final Budget budget;
    private final Set<String> failed;
    private final PlainContainerProbe plain = new PlainContainerProbe();
    private final Map<Object, Seen> identity = new IdentityHashMap<>();
    private final Map<String, Integer> counts = new HashMap<>();
    private final List<Seen> systems = new ArrayList<>();
    private final Map<BlockPosition, String> controllers = new HashMap<>();

    StorageScanState(ServerLevel level, StorageProbes.Created created, ItemMatcher matcher, String kind, Budget budget) {
        this.level = level;
        this.probes = created.probes().stream().filter(p -> kind == null || kind.equals(p.kind())).toList();
        this.failed = new TreeSet<>(created.failed());
        this.matcher = matcher;
        this.budget = budget;
    }

    void inspect(BlockEntity be, double distance) {
        BlockPosition at = StorageAccess.position(level, be.getBlockPos());
        boolean selfCounted = false;
        for (var probe : probes) {
            try {
                for (var member : probe.identify(level, be)) {
                    selfCounted |= member.selfCounted();
                    var found = identity.get(member.identity());
                    if (found == null) {
                        int n = counts.getOrDefault(probe.kind(), 0) + 1;
                        if (n > 64) { budget.truncate("systems"); continue; }
                        counts.put(probe.kind(), n);
                        found = new Seen(probe, member.handle(), probe.kind() + "#" + n, at, distance);
                        identity.put(member.identity(), found);
                        systems.add(found);
                    }
                    found.members++;
                    if (distance < found.distance || (distance == found.distance && compare(at, found.pos) < 0)) {
                        found.distance = distance;
                        found.pos = at;
                    }
                    if (probe.kind().equals("controller")) controllers.put(at, found.id);
                }
            } catch (RuntimeException | LinkageError e) { failed.add(probe.kind()); Skipped.one(e); }
        }
        if (matcher != null && !selfCounted) plain.read(level, be, distance, matcher, budget);
    }

    Scan finish(int chunks, int unloaded, int blockEntities) {
        var hits = new ArrayList<SystemHit>();
        var links = new LinkedHashSet<Link>();
        for (var system : systems) {
            var probe = system.probe;
            var summary = new StorageProbe.Summary(null, Map.of(), null);
            var count = new StorageProbe.Count(0, 0, false, null);
            try {
                summary = probe.summarize(system.handle, budget);
                if (matcher != null) count = probe.count(system.handle, matcher, budget);
                else if (Boolean.FALSE.equals(summary.online())) count = StorageProbe.Count.unavailable("offline");
                for (var raw : probe.links(system.handle, budget)) addLink(links, system.id, raw);
            } catch (RuntimeException | LinkageError e) {
                failed.add(probe.kind()); Skipped.one(e);
                count = StorageProbe.Count.unavailable("storage read failed");
            }
            hits.add(new SystemHit(system.id, probe.kind(), system.pos, system.distance, system.members,
                    count.amount(), count.variants(), count.cut(), count.unavailable(), summary.online(),
                    summary.facts(), summary.frequency()));
        }
        for (var hit : plain.hits) {
            if (!budget.take()) break;
            for (var probe : probes) {
                try {
                    for (var raw : probe.reverseLinks(level, StorageSearchEngine.at(hit.pos()), budget)) {
                        var source = identity.get(raw.targetIdentity());
                        if (source != null) links.add(new Link(source.id, raw.type(), hit.pos(), null, raw.exact()));
                    }
                } catch (RuntimeException | LinkageError e) { failed.add(probe.kind()); Skipped.one(e); }
            }
        }
        return new Scan(true, hits, plain.hits, List.copyOf(links), List.copyOf(failed), chunks, unloaded,
                blockEntities, budget.reason(), budget.elapsedMillis(), matcher == null ? 0 : matcher.items().size(),
                matcher != null && matcher.cut());
    }

    private void addLink(Set<Link> links, String from, StorageProbe.Link raw) {
        var identityTarget = identity.get(raw.targetIdentity());
        var pos = raw.target();
        if (identityTarget == null && pos == null) return;
        String target = identityTarget == null ? controllers.get(pos) : identityTarget.id;
        if (from.equals(target)) return;
        if (pos != null && pos.dimension().equals(level.dimension().location().toString())) {
            pos = StorageAccess.position(level, StorageAccess.canonical(level, StorageSearchEngine.at(pos)));
            pos = plain.aliases.getOrDefault(pos, pos);
        }
        links.add(new Link(from, raw.type(), pos, target, raw.exact()));
    }

    private static int compare(BlockPosition a, BlockPosition b) {
        int x = Integer.compare(a.x(), b.x());
        int y = Integer.compare(a.y(), b.y());
        return x != 0 ? x : y != 0 ? y : Integer.compare(a.z(), b.z());
    }

    private static final class Seen {
        final StorageProbe probe;
        final Object handle;
        final String id;
        BlockPosition pos;
        double distance;
        int members;
        Seen(StorageProbe probe, Object handle, String id, BlockPosition pos, double distance) {
            this.probe = probe; this.handle = handle; this.id = id; this.pos = pos; this.distance = distance;
        }
    }
}
