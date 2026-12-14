package dev.ccc.stevesmcp.mod.integration.ae2;

import appeng.api.config.PowerUnit;
import appeng.api.networking.IInWorldGridNodeHost;
import dev.ccc.stevesmcp.mod.integration.energy.EnergyProbe;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;

/** AE2 grid energy: one entry per grid (identity is the grid). Only reached after the AE2 mod check. */
public final class Ae2EnergyProbe implements EnergyProbe {
    public String source() { return "ae2"; }

    public List<Hit> identify(ServerLevel level, BlockEntity be) {
        if (!(be instanceof IInWorldGridNodeHost host)) return List.of();
        var node = Ae2Grids.node(host);
        var grid = node == null ? null : node.getGrid();
        if (grid == null || grid.isEmpty()) return List.of();
        var energy = grid.getEnergyService();
        // The grid's buffer already includes the block's own FE capability, so the block is claimed.
        return List.of(new Hit(grid, "ae2", fe(energy.getStoredPower()), fe(energy.getMaxStoredPower()),
                true, true, true, true));
    }

    static long fe(double ae) {
        double fe = PowerUnit.AE.convertTo(PowerUnit.FE, ae);
        return Double.isNaN(fe) || fe <= 0 ? 0 : (long) Math.min(fe, (double) Long.MAX_VALUE);
    }
}
