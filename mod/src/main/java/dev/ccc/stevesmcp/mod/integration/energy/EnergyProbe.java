package dev.ccc.stevesmcp.mod.integration.energy;

import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Optional energy source SPI (Mekanism, AE2). Read-only, server thread. Must not load mod classes when absent. */
public interface EnergyProbe {
    String source();

    /** What this block entity contributes; empty when it is not this probe's business (then plain FE is tried). */
    List<Hit> identify(ServerLevel level, BlockEntity be);

    /**
     * {@code identity} is compared by reference: members of one multiblock or grid share it and are counted once.
     * {@code claimsBlock} true keeps the plain FE capability of this block from being counted as well.
     */
    record Hit(Object identity, String source, long storedFe, long capacityFe, boolean canExtract,
               boolean canReceive, boolean storage, boolean claimsBlock) {}
}
