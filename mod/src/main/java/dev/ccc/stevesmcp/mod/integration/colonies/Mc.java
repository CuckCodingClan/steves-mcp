package dev.ccc.stevesmcp.mod.integration.colonies;

import dev.ccc.stevesmcp.core.port.colonies.ColonyReader.ItemCount;
import dev.ccc.stevesmcp.core.port.colonies.ColonyReader.Pos;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** Small conversions shared by the colony adapter classes. */
final class Mc {

    private Mc() {
    }

    static @Nullable Pos pos(@Nullable BlockPos p) {
        return p == null ? null : new Pos(p.getX(), p.getY(), p.getZ());
    }

    static String itemId(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    /** Adds the stack to the map by item id; empty stacks are skipped. */
    static void add(Map<String, Long> sums, ItemStack stack) {
        if (!stack.isEmpty()) {
            sums.merge(itemId(stack), (long) stack.getCount(), Long::sum);
        }
    }

    static List<ItemCount> sorted(Map<String, Long> sums) {
        List<ItemCount> out = new ArrayList<>();
        sums.forEach((item, count) -> out.add(new ItemCount(item, count)));
        out.sort((a, b) -> a.count() != b.count() ? Long.compare(b.count(), a.count()) : a.item().compareTo(b.item()));
        return out;
    }

    static List<ItemCount> stacks(List<ItemStack> stacks) {
        Map<String, Long> sums = new LinkedHashMap<>();
        for (ItemStack s : stacks) {
            add(sums, s);
        }
        List<ItemCount> out = new ArrayList<>();
        sums.forEach((item, count) -> out.add(new ItemCount(item, count)));
        return out;
    }
}
