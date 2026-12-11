package dev.ccc.stevesmcp.core.port.storage;

import dev.ccc.stevesmcp.core.tool.BlockPosition;
import java.util.List;
import java.util.Map;

public interface StorageSearchReader {
    BlockPosition playerPosition(String player);
    Scan scan(BlockPosition center, int radius, Query query, String kind);

    record Query(String item, String tag) {}
    record SystemHit(String id, String kind, BlockPosition pos, double distance, int members,
                     long count, int variants, boolean countCut, String unavailable, Boolean online,
                     Map<String, Object> facts, String frequency) {}
    record ContainerHit(BlockPosition pos, String block, long count, double distance) {}
    record Link(String from, String type, BlockPosition pos, String targetSystem, boolean exact) {}
    record Scan(boolean loaded, List<SystemHit> systems, List<ContainerHit> containers, List<Link> links,
                List<String> unavailable, int chunks, int unloaded, int blockEntities, String cut,
                long elapsedMillis, int tagItems, boolean tagItemsCut) {}
}
