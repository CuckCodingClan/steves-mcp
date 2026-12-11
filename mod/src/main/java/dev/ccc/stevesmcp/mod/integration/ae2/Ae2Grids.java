package dev.ccc.stevesmcp.mod.integration.ae2;

import appeng.api.networking.IGridNode;
import appeng.api.networking.IInWorldGridNodeHost;
import net.minecraft.core.Direction;

final class Ae2Grids {
    private Ae2Grids() {}

    static IGridNode node(IInWorldGridNodeHost host) {
        // A P2P or quartz-fiber side may expose a DIFFERENT grid. Prefer the centre cable.
        IGridNode own = host.getGridNode(null);
        if (own != null) return own;
        for (Direction side : Direction.values()) {
            IGridNode node = host.getGridNode(side);
            if (node != null) return node;
        }
        return null;
    }
}
