package dev.ccc.stevesmcp.mod.integration.world;

import dev.ccc.stevesmcp.core.port.Skipped;
import dev.ccc.stevesmcp.core.port.world.WorldReader;
import dev.ccc.stevesmcp.core.tool.BlockPosition;
import dev.ccc.stevesmcp.mod.Ids;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.Capabilities;

/** Blocks and entities. Never loads or generates a chunk, never creates a block entity. */
final class BlockReader {

    private BlockReader() {
    }

    static Map<String, String> properties(BlockState state, boolean nonDefaultOnly) {
        Map<String, String> out = new LinkedHashMap<>();
        BlockState base = state.getBlock().defaultBlockState();
        for (Property<?> p : state.getProperties()) {
            if (!nonDefaultOnly || !state.getValue(p).equals(base.getValue(p))) {
                out.put(p.getName(), valueName(state, p));
            }
        }
        return out;
    }

    private static <T extends Comparable<T>> String valueName(BlockState state, Property<T> p) {
        return p.getName(state.getValue(p));
    }

    static WorldReader.BlockInfo get(ServerLevel level, BlockPosition p) {
        BlockPos pos = new BlockPos(p.x(), p.y(), p.z());
        if (level.isOutsideBuildHeight(pos) || !level.hasChunkAt(pos)) {
            return null;
        }
        BlockState state = level.getBlockState(pos);
        // CHECK: look at an existing block entity, never create one.
        BlockEntity be = level.getChunkAt(pos).getBlockEntity(pos, LevelChunk.EntityCreationType.CHECK);
        String beType = be == null ? null : Ids.id(BuiltInRegistries.BLOCK_ENTITY_TYPE, be.getType());
        return new WorldReader.BlockInfo(Ids.id(BuiltInRegistries.BLOCK, state.getBlock()),
                properties(state, false), beType,
                level.getCapability(Capabilities.ItemHandler.BLOCK, pos, null) != null,
                level.getCapability(Capabilities.FluidHandler.BLOCK, pos, null) != null,
                level.getCapability(Capabilities.EnergyStorage.BLOCK, pos, null) != null);
    }

    /** The caller has checked the volume; every chunk of the box must be loaded or this throws via {@code unloaded}. */
    static WorldReader.BlockScan scan(ServerLevel level, int x1, int y1, int z1, int x2, int y2, int z2,
                                      Block only, int offset, int limit, boolean detail,
                                      java.util.function.Consumer<String> unloaded) {
        for (int cx = x1 >> 4; cx <= x2 >> 4; cx++) {
            for (int cz = z1 >> 4; cz <= z2 >> 4; cz++) {
                if (!level.hasChunkAt(new BlockPos(cx << 4, level.getMinBuildHeight(), cz << 4))) {
                    unloaded.accept("chunk " + cx + "," + cz + " (blocks " + (cx << 4) + "," + (cz << 4)
                            + ") is not loaded; try a smaller box or wait until the chunk is loaded");
                }
            }
        }
        List<WorldReader.BlockHit> hits = new ArrayList<>();
        int matches = 0;
        int scanned = 0;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = y1; y <= y2; y++) {
            for (int x = x1; x <= x2; x++) {
                for (int z = z1; z <= z2; z++) {
                    scanned++;
                    pos.set(x, y, z);
                    if (level.isOutsideBuildHeight(pos)) {
                        continue;
                    }
                    BlockState state = level.getBlockState(pos);
                    if (state.isAir() || only != null && state.getBlock() != only) {
                        continue;
                    }
                    int index = matches++;
                    if (index >= offset && (long) index < (long) offset + limit) {
                        try {
                            hits.add(new WorldReader.BlockHit(x, y, z,
                                    Ids.id(BuiltInRegistries.BLOCK, state.getBlock()),
                                    detail ? properties(state, true) : Map.of()));
                        } catch (RuntimeException | LinkageError e) {
                            Skipped.one(e);
                        }
                    }
                }
            }
        }
        return new WorldReader.BlockScan(hits, matches, scanned);
    }

    static WorldReader.EntityScan entities(ServerLevel level, BlockPosition c, int radius, String type, int offset,
                                           int limit) {
        BlockPos centre = new BlockPos(c.x(), c.y(), c.z());
        if (level.isOutsideBuildHeight(centre) || !level.hasChunkAt(centre)) {
            return null;
        }
        AABB box = new AABB(c.x() - radius, c.y() - radius, c.z() - radius,
                c.x() + radius + 1, c.y() + radius + 1, c.z() + radius + 1);
        List<WorldReader.EntityInfo> all = new ArrayList<>();
        for (Entity e : level.getEntities((Entity) null, box, x -> true)) {
            try {
                double dx = e.getX() - (c.x() + 0.5);
                double dy = e.getY() - (c.y() + 0.5);
                double dz = e.getZ() - (c.z() + 0.5);
                double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
                String id = Ids.id(BuiltInRegistries.ENTITY_TYPE, e.getType());
                if (dist > radius || type != null && !type.equals(id)) {
                    continue;
                }
                String name = e.hasCustomName() ? e.getCustomName().getString() : null;
                Double health = e instanceof LivingEntity living ? (double) living.getHealth() : null;
                all.add(new WorldReader.EntityInfo(id, e.getUUID().toString(), name, e.getX(), e.getY(), e.getZ(),
                        dist, health));
            } catch (RuntimeException | LinkageError err) {
                Skipped.one(err);
            }
        }
        all.sort(Comparator.comparingDouble(WorldReader.EntityInfo::distance).thenComparing(WorldReader.EntityInfo::uuid));
        var page = dev.ccc.stevesmcp.core.port.Page.of(all, offset, limit);
        return new WorldReader.EntityScan(page.items(), page.total());
    }
}
