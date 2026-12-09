package dev.ccc.stevesmcp.mod.integration.mekanism;

import dev.ccc.stevesmcp.core.port.Skipped;
import dev.ccc.stevesmcp.core.port.mekanism.MekanismData;
import dev.ccc.stevesmcp.mod.Ids;
import java.util.List;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.IChemicalHandler;
import mekanism.api.chemical.IChemicalTank;
import mekanism.common.capabilities.Capabilities;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Chemical tanks (Mekanism 10.7 merged gas, infusion, pigment and slurry into one chemical API). */
final class MekanismChemicalScan {

    private MekanismChemicalScan() {
    }

    static void read(ServerLevel level, BlockPos pos, BlockState state, BlockEntity be,
                     List<MekanismData.ChemicalTank> out) {
        IChemicalHandler h = MekanismBlockScan.firstCap(level, Capabilities.CHEMICAL.block(), pos, state, be);
        if (h == null) {
            return;
        }
        for (int i = 0; i < h.getChemicalTanks(); i++) {
            try {
                out.add(tank(h.getChemicalInTank(i), h.getChemicalTankCapacity(i)));
            } catch (RuntimeException | LinkageError e) {
                Skipped.one(e);
            }
        }
    }

    static MekanismData.ChemicalTank tank(IChemicalTank t) {
        return tank(t.getStack(), t.getCapacity());
    }

    static MekanismData.ChemicalTank tank(ChemicalStack stack, long capacity) {
        String id = stack.isEmpty() ? null : Ids.id(stack.getChemicalHolder());
        return new MekanismData.ChemicalTank(id, stack.getAmount(), capacity);
    }
}
