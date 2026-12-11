package dev.ccc.stevesmcp.mod.integration.containers;

import dev.ccc.stevesmcp.core.port.containers.BackpackReader;
import dev.ccc.stevesmcp.core.port.containers.ContainerReader;
import dev.ccc.stevesmcp.core.tool.ToolNotAvailableException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import net.p3pp3rf1y.sophisticatedbackpacks.backpack.BackpackItem;
import net.p3pp3rf1y.sophisticatedbackpacks.init.ModDataComponents;
import net.p3pp3rf1y.sophisticatedcore.init.ModCoreDataComponents;
import net.p3pp3rf1y.sophisticatedcore.inventory.InventoryHandler;
import net.p3pp3rf1y.sophisticatedcore.upgrades.UpgradeHandler;

/** Reads persisted Backpack inventory and upgrades without constructing a live item wrapper. */
public final class SophisticatedBackpackReader implements BackpackReader {

    private final MinecraftServer server;

    public SophisticatedBackpackReader(MinecraftServer server) {
        this.server = server;
    }

    @Override
    public List<Backpack> find(String player, Integer inventorySlot, boolean full) {
        ServerPlayer p = server.getPlayerList().getPlayerByName(player);
        if (p == null) {
            throw new ToolNotAvailableException("player is not online: " + player + "; use list_players");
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

    Backpack describe(String location, int slot, ItemStack stack, boolean full) {
        String item = ItemViews.itemId(stack);
        try {
            UUID uuid = stack.get(ModCoreDataComponents.STORAGE_UUID);
            if (uuid == null) {
                return new Backpack(location, slot, item, false, 0, List.of(), List.of(), false, null);
            }
            CompoundTag contents = BackpackContents.get(server, uuid);
            if (contents == null) {
                return new Backpack(location, slot, item, true, 0, List.of(), List.of(), false,
                        "backpack contents missing");
            }
            var backpack = (BackpackItem) stack.getItem();
            int baseSlots = Math.max(backpack.getNumberOfSlots(),
                    stack.getOrDefault(ModCoreDataComponents.NUMBER_OF_INVENTORY_SLOTS, 0));
            int width = baseSlots <= 81 ? 9 : 12;
            int rows = (int) Math.ceil((double) baseSlots / width);
            int columns = Math.clamp(stack.getOrDefault(ModDataComponents.COLUMNS_TAKEN, 0), 0, width);
            var inventory = contents.getCompound(InventoryHandler.INVENTORY_TAG);
            int slots = inventory.contains("Size", Tag.TAG_INT) ? inventory.getInt("Size") : baseSlots - rows * columns;
            slots = Math.max(slots, 0);
            var stored = BackpackContents.stacks(inventory, Math.min(slots, MAX_STACKS), true, server.registryAccess());
            List<ContainerReader.StackView> stacks = new ArrayList<>();
            // Live slot limits are intentionally not queried; the persisted count remains exact.
            stored.forEach((index, s) -> stacks.add(ItemViews.stackView(index, s, 0, full)));

            var upgrades = new ArrayList<UpgradeView>();
            int upgradeSlots = Math.max(backpack.getNumberOfUpgradeSlots(),
                    stack.getOrDefault(ModCoreDataComponents.NUMBER_OF_UPGRADE_SLOTS, 0));
            BackpackContents.stacks(contents.getCompound(UpgradeHandler.UPGRADE_INVENTORY_TAG),
                            upgradeSlots, false, server.registryAccess())
                    .forEach((index, upgrade) -> upgrades.add(new UpgradeView(index, ItemViews.itemId(upgrade), null)));
            return new Backpack(location, slot, item, true, slots, stacks, upgrades, slots > MAX_STACKS, null);
        } catch (IllegalAccessException | RuntimeException | LinkageError e) {
            return new Backpack(location, slot, item, false, 0, List.of(), List.of(), false,
                    "could not read this backpack: " + e.getClass().getSimpleName());
        }
    }
}
