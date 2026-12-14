package dev.ccc.stevesmcp.mod.integration.mekanism;

import dev.ccc.stevesmcp.mod.integration.energy.EnergyProbe;
import java.util.List;
import mekanism.api.energy.IStrictEnergyHandler;
import mekanism.common.content.matrix.MatrixMultiblockData;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;

/** Mekanism strict energy (Joules to FE through Mekanism's conversion); a formed multiblock is one entry. */
public final class MekanismEnergyProbe implements EnergyProbe {
    public String source() { return "mekanism"; }

    public List<Hit> identify(ServerLevel level, BlockEntity be) {
        var data = MekanismMultiblockScan.data(be);
        if (data != null && data.isFormed()) {
            long stored = 0, capacity = 0;
            for (var c : data.getEnergyContainers(null)) {
                var e = MekanismBlockScan.energy(c);
                stored = sum(stored, e.storedFe());
                capacity = sum(capacity, e.capacityFe());
            }
            return List.of(new Hit(data, "mekanism_multiblock", stored, capacity, true, true,
                    data instanceof MatrixMultiblockData, true));
        }
        if (!(be instanceof TileEntityMekanism)) return List.of();
        var pos = be.getBlockPos();
        var state = be.getBlockState();
        IStrictEnergyHandler h = MekanismBlockScan.firstCap(level,
                mekanism.common.capabilities.Capabilities.STRICT_ENERGY.block(), pos, state, be);
        if (h == null || h.getEnergyContainerCount() == 0) return List.of();
        long stored = 0, capacity = 0;
        for (int i = 0; i < h.getEnergyContainerCount(); i++) {
            var e = MekanismBlockScan.energy(h.getEnergy(i), h.getMaxEnergy(i));
            stored = sum(stored, e.storedFe());
            capacity = sum(capacity, e.capacityFe());
        }
        var fe = MekanismBlockScan.firstCap(level, Capabilities.EnergyStorage.BLOCK, pos, state, be);
        boolean out = fe == null || fe.canExtract(), in = fe == null || fe.canReceive();
        return List.of(new Hit(be, "mekanism", stored, capacity, out, in, false, true));
    }

    private static long sum(long a, long b) {
        long r = a + b;
        return ((a ^ r) & (b ^ r)) < 0 ? Long.MAX_VALUE : r;
    }
}
