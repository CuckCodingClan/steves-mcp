package dev.ccc.stevesmcp.mod.integration.containers;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.p3pp3rf1y.sophisticatedbackpacks.backpack.BackpackItem;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotResult;

/** The only class that touches Curios. Reached only when {@code ModList.isLoaded("curios")}. */
final class CuriosBackpacks {

    record Found(String identifier, int index, ItemStack stack) {
    }

    private CuriosBackpacks() {
    }

    static List<Found> find(ServerPlayer player) {
        List<Found> out = new ArrayList<>();
        CuriosApi.getCuriosInventory(player).ifPresent(inv -> {
            for (SlotResult r : inv.findCurios(stack -> stack.getItem() instanceof BackpackItem)) {
                out.add(new Found(r.slotContext().identifier(), r.slotContext().index(), r.stack()));
            }
        });
        return out;
    }
}
