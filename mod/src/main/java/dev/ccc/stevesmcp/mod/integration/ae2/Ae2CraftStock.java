package dev.ccc.stevesmcp.mod.integration.ae2;

import appeng.api.networking.GridHelper;
import dev.ccc.stevesmcp.core.port.ae2.Ae2Reader;
import dev.ccc.stevesmcp.core.tool.BlockPosition;
import dev.ccc.stevesmcp.mod.Ids;
import java.util.Collection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;

/** Item stock and autocraftability of one AE2 grid for check_craft. Only reached after the ae2 mod check. */
public final class Ae2CraftStock {
    private Ae2CraftStock() {}

    /** True when an AE2 grid node host is at the position. The chunk must already be known to be loaded. */
    public static boolean isNetwork(ServerLevel level, BlockPos pos) {
        return level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) != null
                && GridHelper.getNodeHost(level, pos) != null;
    }

    /**
     * {amount, craftable (1 or 0)} summed over the items. Throws ToolNotAvailableException when the network is
     * unpowered or booting. Read-only: keyInfo only looks at the cached inventory and the pattern list.
     */
    public static long[] stock(MinecraftServer server, BlockPosition pos, Collection<Item> items) {
        var reader = new Ae2NetworkReader(server);
        long amount = 0;
        long craftable = 0;
        for (Item item : items) {
            var info = reader.keyInfo(pos, Ae2Reader.KIND_ITEM, Ids.id(BuiltInRegistries.ITEM, item));
            amount += info.amount();
            if (info.craftable()) {
                craftable = 1;
            }
        }
        return new long[] {amount, craftable};
    }
}
