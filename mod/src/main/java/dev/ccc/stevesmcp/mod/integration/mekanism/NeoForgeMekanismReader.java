package dev.ccc.stevesmcp.mod.integration.mekanism;

import dev.ccc.stevesmcp.core.port.mekanism.MekanismData;
import dev.ccc.stevesmcp.core.port.mekanism.MekanismReader;
import dev.ccc.stevesmcp.core.tool.BlockPosition;
import dev.ccc.stevesmcp.core.tool.ToolNotAvailableException;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * Reads Mekanism blocks on the server thread. Checks {@code isLoaded} before every block access so no chunk is
 * ever loaded, and only reads (no insert or extract, not even simulated).
 */
public final class NeoForgeMekanismReader implements MekanismReader {

    private final MinecraftServer server;

    public NeoForgeMekanismReader(MinecraftServer server) {
        this.server = server;
    }

    @Override
    public MekanismData.Block readBlock(BlockPosition pos) {
        ServerLevel level = level(pos);
        BlockPos bp = new BlockPos(pos.x(), pos.y(), pos.z());
        if (!level.isLoaded(bp)) {
            return MekanismData.Block.notLoaded();
        }
        return MekanismBlockScan.read(level, bp);
    }

    @Override
    public MekanismData.QioInfo qioInfo(BlockPosition pos) {
        BlockEntity be = loadedBlockEntity(pos);
        return be == null ? MekanismData.QioInfo.notLoaded() : MekanismQioScan.info(be);
    }

    @Override
    public MekanismData.QioItems qioItems(BlockPosition pos) {
        BlockEntity be = loadedBlockEntity(pos);
        return be == null ? MekanismData.QioItems.notLoaded() : MekanismQioScan.items(be);
    }

    /** The block entity at pos, or null when the chunk is not loaded; throws when there is none. */
    private BlockEntity loadedBlockEntity(BlockPosition pos) {
        ServerLevel level = level(pos);
        BlockPos bp = new BlockPos(pos.x(), pos.y(), pos.z());
        if (!level.isLoaded(bp)) {
            return null;
        }
        var chunk = level.getChunkSource().getChunkNow(bp.getX() >> 4, bp.getZ() >> 4);
        BlockEntity be = chunk == null ? null : chunk.getBlockEntity(bp,
                net.minecraft.world.level.chunk.LevelChunk.EntityCreationType.CHECK);
        if (be == null) {
            throw new ToolNotAvailableException("no block entity at that position, so no QIO block");
        }
        return be;
    }

    private ServerLevel level(BlockPosition pos) {
        ResourceLocation id = ResourceLocation.tryParse(pos.dimension());
        ServerLevel level = id == null ? null : server.getLevel(ResourceKey.create(Registries.DIMENSION, id));
        if (level == null) {
            throw new ToolNotAvailableException("unknown dimension: " + pos.dimension());
        }
        return level;
    }
}
