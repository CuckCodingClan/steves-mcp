package dev.ccc.stevesmcp.mod.integration.containers;

import dev.ccc.stevesmcp.core.port.containers.ContainerReader.Unread;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;

/** Side-effect checks shared by direct reads and scans, before invoking any provider. */
final class ContainerReadGuard {
    private ContainerReadGuard() {
    }

    private static boolean hasLoot(BlockEntity entity) {
        return entity instanceof RandomizableContainerBlockEntity container && container.getLootTable() != null;
    }

    /** Create vaults and tanks can reach two chunks away; other providers get an immediate-neighbour guard. */
    static boolean neighboursLoaded(ServerLevel level, int cx, int cz, int radius) {
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if ((dx != 0 || dz != 0) && level.getChunkSource().getChunkNow(cx + dx, cz + dz) == null) {
                    return false;
                }
            }
        }
        return true;
    }

    static BlockPos chestPartner(BlockPos pos, BlockState state) {
        return state.getBlock() instanceof ChestBlock && state.hasProperty(ChestBlock.TYPE)
                && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE
                ? pos.relative(ChestBlock.getConnectedDirection(state)) : null;
    }

    static Unread check(ServerLevel level, BlockEntity entity, String blockId, BlockPos partner,
                        java.util.function.BooleanSupplier neighboursLoaded) {
        if (hasLoot(entity)) {
            return Unread.LOOT_NOT_GENERATED;
        }
        // All placed Sophisticated Backpack variants share a provider that creates contents on read.
        if (blockId.startsWith("sophisticatedbackpacks:")) {
            return Unread.BACKPACK_BLOCK;
        }
        if (entity == null || entity.isRemoved()) {
            return Unread.NO_BLOCK_ENTITY;
        }
        if (partner != null) {
            var chunk = level.getChunkSource().getChunkNow(partner.getX() >> 4, partner.getZ() >> 4);
            if (chunk == null) {
                return Unread.NEIGHBOUR_NOT_LOADED;
            }
            BlockEntity other = chunk.getBlockEntities().get(partner);
            if (hasLoot(other)) {
                return Unread.LOOT_NOT_GENERATED;
            }
            if (other == null || other.isRemoved()) {
                return Unread.NO_BLOCK_ENTITY;
            }
        }
        return neighboursLoaded.getAsBoolean() ? null : Unread.NEIGHBOUR_NOT_LOADED;
    }
}
