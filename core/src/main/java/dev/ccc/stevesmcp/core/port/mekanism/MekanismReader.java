package dev.ccc.stevesmcp.core.port.mekanism;

import dev.ccc.stevesmcp.core.tool.BlockPosition;
import dev.ccc.stevesmcp.core.tool.ToolNotAvailableException;

/** What the Mekanism tools need from the game. Implementations never load chunks and never change anything. */
public interface MekanismReader {

    /**
     * Reads one block. Returns {@link MekanismData.Block#notLoaded()} when the chunk is not loaded.
     *
     * @throws ToolNotAvailableException when the block is not a Mekanism block
     */
    MekanismData.Block readBlock(BlockPosition pos);

    /**
     * QIO frequency summary of the QIO block at {@code pos}.
     *
     * @throws ToolNotAvailableException when the block is no QIO block or has no frequency
     */
    MekanismData.QioInfo qioInfo(BlockPosition pos);

    /**
     * All stored item types of the QIO frequency of the block at {@code pos}, unsorted, with ids and counts.
     * The tool sorts, filters and pages.
     *
     * @throws ToolNotAvailableException when the block is no QIO block or has no frequency
     */
    MekanismData.QioItems qioItems(BlockPosition pos);
}
