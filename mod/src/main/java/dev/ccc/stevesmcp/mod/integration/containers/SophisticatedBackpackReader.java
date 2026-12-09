package dev.ccc.stevesmcp.mod.integration.containers;

import dev.ccc.stevesmcp.core.port.containers.BackpackReader;
import dev.ccc.stevesmcp.core.port.containers.ContainerReader;
import dev.ccc.stevesmcp.core.tool.ToolNotAvailableException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import net.p3pp3rf1y.sophisticatedbackpacks.backpack.BackpackItem;
import net.p3pp3rf1y.sophisticatedbackpacks.backpack.wrapper.BackpackWrapper;
import net.p3pp3rf1y.sophisticatedbackpacks.backpack.wrapper.IBackpackWrapper;
import net.p3pp3rf1y.sophisticatedcore.inventory.InventoryHandler;
import net.p3pp3rf1y.sophisticatedcore.upgrades.UpgradeHandler;

/**
 * Reads Sophisticated Backpacks of an online player. Only reached when sophisticatedbackpacks is loaded. A backpack
 * without a contents UUID is reported as not opened and its wrapper's inventory is never touched, because that would
 * create saved data.
 */
public final class SophisticatedBackpackReader implements BackpackReader {

    private final MinecraftServer server;

    public SophisticatedBackpackReader(MinecraftServer server) {
        this.server = server;
    }

    @Override
    public List<Backpack> find(String player, Integer inventorySlot, boolean full) {
        ServerPlayer p = server.getPlayerList().getPlayerByName(player);
        if (p == null) {
            throw new ToolNotAvailableException("player is not online: " + player);
        }
        List<Backpack> out = new ArrayList<>();
        int size = p.getInventory().getContainerSize();
        for (int i = 0; i < size; i++) {
            if (inventorySlot != null && inventorySlot != i) {
                continue;
            }
            ItemStack stack = p.getInventory().getItem(i);
            if (stack.getItem() instanceof BackpackItem) {
                out.add(describe("inventory", i, stack, full));
            }
        }
        if (inventorySlot == null && ModList.get().isLoaded("curios")) {
            // Separate class: only loaded when Curios is there.
            for (CuriosBackpacks.Found f : CuriosBackpacks.find(p)) {
                out.add(describe("curios:" + f.identifier(), f.index(), f.stack(), full));
            }
        }
        return out;
    }

    private static Backpack describe(String location, int slot, ItemStack stack, boolean full) {
        String item = ItemViews.itemId(stack);
        try {
            IBackpackWrapper wrapper = BackpackWrapper.fromStack(stack);
            // Absent UUID: never opened, no stored contents. Do not call the inventory methods (they would create it).
            if (wrapper.getContentsUuid().isEmpty()) {
                return new Backpack(location, slot, item, false, 0, List.of(), List.of(), false, null);
            }
            InventoryHandler inv = wrapper.getInventoryHandler();
            ItemViews.Result stacks = ItemViews.read(inv, MAX_STACKS, full);
            List<UpgradeView> upgrades = new ArrayList<>();
            UpgradeHandler up = wrapper.getUpgradeHandler();
            for (int i = 0; i < up.getSlots(); i++) {
                ItemStack u = up.getStackInSlot(i);
                if (!u.isEmpty()) {
                    upgrades.add(new UpgradeView(i, ItemViews.itemId(u), null));
                }
            }
            return new Backpack(location, slot, item, true, inv.getSlots(), stacks.stacks(), upgrades,
                    stacks.cut(), null);
        } catch (RuntimeException | LinkageError e) {
            // For example a linked backpack whose endpoint is gone.
            return new Backpack(location, slot, item, false, 0, List.of(), List.of(), false,
                    "could not read this backpack: " + e.getClass().getSimpleName());
        }
    }
}
