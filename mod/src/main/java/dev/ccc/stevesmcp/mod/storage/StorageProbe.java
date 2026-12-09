package dev.ccc.stevesmcp.mod.storage;

import dev.ccc.stevesmcp.core.tool.BlockPosition;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Optional storage integration SPI. All calls are read-only and on the server thread. */
public interface StorageProbe {
    String kind();
    List<Member> identify(ServerLevel level, BlockEntity be);
    Count count(Object handle, ItemMatcher query, Budget budget);
    Summary summarize(Object handle, Budget budget);
    default List<Link> links(Object handle, Budget budget) { return List.of(); }
    default List<Link> reverseLinks(ServerLevel level, BlockPos container, Budget budget) { return List.of(); }

    /** Identity is compared by reference; handles and identities cannot escape the scan. */
    record Member(Object identity, Object handle, boolean selfCounted) {}
    record Count(long amount, int variants, boolean cut, String unavailable) {
        public static Count unavailable(String reason) { return new Count(0, 0, false, reason); }
    }
    /** A link can address a container, a discovered system endpoint, or an opaque identity. */
    record Link(String type, BlockPosition target, Object targetIdentity, boolean exact) {}
    record Summary(Boolean online, Map<String, Object> facts, String frequency) {}
}
