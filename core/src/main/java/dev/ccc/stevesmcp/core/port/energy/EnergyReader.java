package dev.ccc.stevesmcp.core.port.energy;

import dev.ccc.stevesmcp.core.tool.BlockPosition;
import java.util.List;

/** Energy scan around a point: FE capabilities, Mekanism strict energy and AE2 grids, each counted once. */
public interface EnergyReader {
    BlockPosition playerPosition(String player);

    Scan scan(BlockPosition center, int radius);

    /**
     * One energy store: a single block, a Mekanism multiblock or an AE2 grid (then {@code pos}/{@code block} are the
     * nearest member seen and {@code members} counts the members seen). {@code source} is {@code fe},
     * {@code mekanism}, {@code mekanism_multiblock} or {@code ae2}. {@code storage} forces the storage group.
     */
    record Entry(BlockPosition pos, String block, double distance, String source, long storedFe, long capacityFe,
                 boolean canExtract, boolean canReceive, boolean storage, int members) {}

    /** A Flux Networks block that was seen and not counted. */
    record Flux(String block, BlockPosition pos, double distance) {}

    record Scan(boolean loaded, List<Entry> entries, List<Flux> flux, List<String> unavailable, int chunks,
                int unloaded, int blockEntities, String cut, long elapsedMillis) {}
}
