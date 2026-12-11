package dev.ccc.stevesmcp.mod.integration.containers;

import dev.ccc.stevesmcp.core.port.Skipped;
import dev.ccc.stevesmcp.core.port.containers.ContainerReader;
import dev.ccc.stevesmcp.mod.Ids;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import org.jetbrains.annotations.Nullable;

/** Turns an {@link IItemHandler} into core data. Read-only: only getSlots, getStackInSlot and getSlotLimit. */
public final class ItemViews {

    private ItemViews() {
    }

    /** What {@link #read} found. {@code stacks} holds non-empty slots only; {@code used} counts all of them. */
    public record Result(List<ContainerReader.StackView> stacks, int used, boolean cut) {
    }

    public static String itemId(ItemStack stack) {
        return Ids.id(BuiltInRegistries.ITEM, stack.getItem());
    }

    /**
     * Reads up to {@code maxSlots} slots. The real count is {@code getStackInSlot(i).getCount()} (it can be above
     * 64 for drawers and bins); the slot limit is reported only when above 64. Stacks are not kept, only numbers.
     */
    public static Result read(IItemHandler handler, int maxSlots, boolean full) {
        int slots = handler.getSlots();
        int n = Math.min(slots, maxSlots);
        List<ContainerReader.StackView> out = new ArrayList<>();
        int used = 0;
        for (int i = 0; i < n; i++) {
            try {
                ItemStack stack = handler.getStackInSlot(i);
                if (stack.isEmpty()) {
                    continue;
                }
                used++;
                int limit = handler.getSlotLimit(i);
                out.add(stackView(i, stack, limit, full));
            } catch (RuntimeException | LinkageError e) {
                Skipped.one(e);
            }
        }
        return new Result(out, used, slots > n);
    }

    static ContainerReader.StackView stackView(int slot, ItemStack stack, int limit, boolean full) {
        return new ContainerReader.StackView(slot, itemId(stack), stack.getCount(),
                limit > 64 ? limit : 0, full ? customName(stack) : null);
    }

    private static @Nullable String customName(ItemStack stack) {
        var name = stack.get(DataComponents.CUSTOM_NAME);
        return name == null ? null : name.getString();
    }
}
