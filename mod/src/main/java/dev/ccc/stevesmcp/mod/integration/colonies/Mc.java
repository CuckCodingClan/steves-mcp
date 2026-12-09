package dev.ccc.stevesmcp.mod.integration.colonies;

import com.minecolonies.api.colony.buildings.IBuilding;
import dev.ccc.stevesmcp.core.port.colonies.ColonyReader.ItemCount;
import dev.ccc.stevesmcp.core.port.colonies.ColonyReader.Pos;
import dev.ccc.stevesmcp.mod.Ids;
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
        return Ids.id(BuiltInRegistries.ITEM, stack.getItem());
    }

    /** The building type id; null-safe for an entry missing from the registry. */
    static String buildingType(IBuilding b) {
        var type = b.getBuildingType();
        return type == null ? Ids.UNREGISTERED + b.getClass().getName() : Ids.text(type.getRegistryName());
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
