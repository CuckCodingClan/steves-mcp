package dev.ccc.stevesmcp.mod.integration.refinedstorage;

import com.refinedmods.refinedstorage.api.network.autocrafting.AutocraftingNetworkComponent;
import com.refinedmods.refinedstorage.common.support.resource.ItemResource;
import dev.ccc.stevesmcp.core.port.storage.StorageSearchReader.Query;
import dev.ccc.stevesmcp.core.tool.BlockPosition;
import dev.ccc.stevesmcp.mod.Ids;
import dev.ccc.stevesmcp.core.tool.ToolNotAvailableException;
import dev.ccc.stevesmcp.mod.storage.Budget;
import dev.ccc.stevesmcp.mod.storage.ItemMatcher;
import java.util.Collection;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.Item;

/** Item stock and autocraftability of one RS2 network for check_craft. Only reached after the mod check. */
public final class RsCraftStock {
    private RsCraftStock() {}

    public static boolean isNetwork(MinecraftServer server, BlockPosition pos) {
        return new RsNetworkReader(server).network(pos) != null;
    }

    /** {amount, craftable (1 or 0)}; ToolNotAvailableException when the network is off. */
    public static long[] stock(MinecraftServer server, BlockPosition pos, Collection<Item> items) {
        var network = new RsNetworkReader(server).network(pos);
        if (network == null) {
            throw new ToolNotAvailableException("no Refined Storage network at " + pos.x() + " " + pos.y() + " " + pos.z());
        }
        var probe = new RsStorageProbe(server);
        long amount = 0;
        for (Item item : items) {
            var count = probe.count(network, ItemMatcher.of(new Query(Ids.id(BuiltInRegistries.ITEM, item), null)),
                    new Budget());
            if (count.unavailable() != null) {
                throw new ToolNotAvailableException("the Refined Storage network is " + count.unavailable()
                        + "; check rs_network_info");
            }
            amount += count.amount();
        }
        var outputs = network.getComponent(AutocraftingNetworkComponent.class).getOutputs();
        long craftable = 0;
        for (Item item : items) {
            if (outputs.contains(new ItemResource(item, DataComponentPatch.EMPTY))) {
                craftable = 1;
            }
        }
        return new long[] {amount, craftable};
    }
}
