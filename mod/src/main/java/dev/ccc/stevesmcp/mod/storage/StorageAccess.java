package dev.ccc.stevesmcp.mod.storage;

import dev.ccc.stevesmcp.core.tool.BlockPosition;
import dev.ccc.stevesmcp.mod.Ids;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;

public final class StorageAccess {
    private StorageAccess() {}

    public static BlockPosition position(ServerLevel level, BlockPos p) {
        return new BlockPosition(level.dimension().location().toString(), p.getX(), p.getY(), p.getZ());
    }

    public static BlockEntity existing(ServerLevel level, BlockPos p) {
        var chunk = level.getChunkSource().getChunkNow(p.getX() >> 4, p.getZ() >> 4);
        return chunk == null ? null : chunk.getBlockEntity(p, LevelChunk.EntityCreationType.CHECK);
    }

    public static boolean nearbyLoaded(ServerLevel level, BlockPos p) {
        int x = p.getX() >> 4, z = p.getZ() >> 4;
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            if (level.getChunkSource().getChunkNow(x + dx, z + dz) == null) return false;
        }
        return true;
    }

    public static String block(BlockEntity be) {
        return Ids.id(BuiltInRegistries.BLOCK, be.getBlockState().getBlock());
    }

    private static boolean unopened(BlockEntity be) {
        return be instanceof RandomizableContainerBlockEntity container && container.getLootTable() != null;
    }

    public static IItemHandler handler(ServerLevel level, BlockEntity be, Direction side) {
        var p = be.getBlockPos();
        if (be.isRemoved() || unopened(be) || block(be).startsWith("sophisticatedbackpacks:")
                || !nearbyLoaded(level, p)) return null;
        var state = be.getBlockState();
        if (state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
            var other = existing(level, p.relative(ChestBlock.getConnectedDirection(state)));
            if (other == null || unopened(other)) return null;
        }
        return level.getCapability(Capabilities.ItemHandler.BLOCK, p, state, be, side);
    }

    public static StorageProbe.Count tally(IItemHandler handler, ItemMatcher query, Budget budget) {
        long count = 0;
        int variants = 0;
        int slots = handler.getSlots();
        for (int i = 0; i < Math.min(slots, 2048); i++) {
            if (!budget.take()) return new StorageProbe.Count(count, variants, true, null);
            try {
                var stack = handler.getStackInSlot(i);
                if (query.matches(stack)) { count += stack.getCount(); variants++; }
            } catch (RuntimeException | LinkageError e) {
                dev.ccc.stevesmcp.core.port.Skipped.one(e);
            }
        }
        if (slots > 2048) budget.truncate("slots");
        return new StorageProbe.Count(count, variants, slots > 2048, null);
    }

    public static BlockPos canonical(ServerLevel level, BlockPos p) {
        var be = existing(level, p);
        if (be == null) return p;
        var state = be.getBlockState();
        if (state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) == ChestType.LEFT) {
            return p.relative(ChestBlock.getConnectedDirection(state));
        }
        return p;
    }
}
