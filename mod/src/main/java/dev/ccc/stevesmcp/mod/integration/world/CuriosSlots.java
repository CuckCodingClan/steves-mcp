package dev.ccc.stevesmcp.mod.integration.world;

import dev.ccc.stevesmcp.core.port.Skipped;
import dev.ccc.stevesmcp.core.port.world.WorldReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.type.inventory.ICurioStacksHandler;
import top.theillusivec4.curios.api.type.inventory.IDynamicStackHandler;

/**
 * The only world class that touches Curios. Reached only when {@code ModList.isLoaded("curios")}. Reads the
 * equipped stacks of every slot type (not the cosmetic ones); getters only.
 */
final class CuriosSlots {

    private CuriosSlots() {
    }

    /** Occupied Curios slots: {@code label} is the slot type (e.g. {@code back}), {@code slot} the index in it. */
    static List<WorldReader.Slot> read(ServerPlayer player, boolean detail) {
        List<WorldReader.Slot> out = new ArrayList<>();
        CuriosApi.getCuriosInventory(player).ifPresent(inv -> {
            // Sorted by slot type so answers are stable.
            Map<String, ICurioStacksHandler> byType = new TreeMap<>(inv.getCurios());
            for (Map.Entry<String, ICurioStacksHandler> e : byType.entrySet()) {
                IDynamicStackHandler stacks = e.getValue().getStacks();
                for (int i = 0; i < stacks.getSlots(); i++) {
                    try {
                        ItemStack stack = stacks.getStackInSlot(i);
                        if (!stack.isEmpty()) {
                            out.add(new WorldReader.Slot(i, e.getKey(), StackMapper.map(stack, detail)));
                        }
                    } catch (RuntimeException | LinkageError err) {
                        Skipped.one(err);
                    }
                }
            }
        });
        return out;
    }
}
