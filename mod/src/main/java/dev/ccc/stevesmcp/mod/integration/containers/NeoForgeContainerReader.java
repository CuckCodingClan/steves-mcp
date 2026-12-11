package dev.ccc.stevesmcp.mod.integration.containers;

import dev.ccc.stevesmcp.core.port.Skipped;
import dev.ccc.stevesmcp.core.port.containers.ContainerReader;
import dev.ccc.stevesmcp.core.port.containers.KnownAggregators;
import dev.ccc.stevesmcp.core.tool.BlockPosition;
import dev.ccc.stevesmcp.core.tool.ToolArgException;
import dev.ccc.stevesmcp.core.tool.ToolNotAvailableException;
import dev.ccc.stevesmcp.mod.Ids;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * Reads through NeoForge capabilities only, with preflight checks for known side effects and unloaded neighbours.
 */
public final class NeoForgeContainerReader implements ContainerReader {

    private final MinecraftServer server;

    public NeoForgeContainerReader(MinecraftServer server) {
        this.server = server;
    }

    static ServerLevel level(MinecraftServer server, String dimension) {
        ServerLevel level = server.getLevel(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(dimension)));
        if (level == null) {
            throw new ToolNotAvailableException("unknown dimension: " + dimension + "; see server_info");
        }
        return level;
    }

    @Override
    public BlockPosition playerPosition(String player) {
        var online = server.getPlayerList().getPlayerByName(player);
        if (online == null) {
            throw new ToolNotAvailableException("player is not online: " + player + "; use list_players");
        }
        BlockPos pos = online.blockPosition();
        return new BlockPosition(online.level().dimension().location().toString(), pos.getX(), pos.getY(), pos.getZ());
    }

    private static LevelChunk loadedChunk(ServerLevel level, BlockPos pos) {
        if (level.isOutsideBuildHeight(pos)) {
            throw new ToolArgException("y is outside the build height in that dimension");
        }
        return level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
    }

    private static int guardRadius(String blockId) {
        return blockId.startsWith("create:") ? 2 : 1;
    }

    @Override
    public Read read(BlockPosition p, String sideName, boolean full) {
        ServerLevel level = level(server, p.dimension());
        BlockPos pos = new BlockPos(p.x(), p.y(), p.z());
        LevelChunk chunk = loadedChunk(level, pos);
        if (chunk == null) {
            return Read.notLoaded();
        }
        BlockState state = chunk.getBlockState(pos);
        BlockEntity be = chunk.getBlockEntities().get(pos);
        String blockId = Ids.id(BuiltInRegistries.BLOCK, state.getBlock());
        Unread unread = ContainerReadGuard.check(level, be, blockId, ContainerReadGuard.chestPartner(pos, state),
                () -> ContainerReadGuard.neighboursLoaded(level, pos.getX() >> 4, pos.getZ() >> 4, guardRadius(blockId)));
        if (unread != null) {
            return Read.unread(blockId, unread);
        }
        Direction side = sideName == null ? null : Direction.byName(sideName);
        String usedSide = sideName;
        IItemHandler items = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, state, be, side);
        IFluidHandler fluids = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, state, be, side);
        IEnergyStorage energy = level.getCapability(Capabilities.EnergyStorage.BLOCK, pos, state, be, side);
        if (sideName == null && items == null && fluids == null && energy == null) {
            // Sided machines can hide everything from the unrestricted view: take the first side that shows something.
            for (Direction d : Direction.values()) {
                items = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, state, be, d);
                fluids = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, state, be, d);
                energy = level.getCapability(Capabilities.EnergyStorage.BLOCK, pos, state, be, d);
                if (items != null || fluids != null || energy != null) {
                    usedSide = d.getName();
                    break;
                }
            }
        }
        if (items == null && fluids == null && energy == null) {
            throw new ToolNotAvailableException("no item, fluid or energy capability at that position"
                    + (sideName == null ? "" : " on side " + sideName));
        }
        ItemViews.Result stacks = items == null ? new ItemViews.Result(List.of(), 0, false)
                : ItemViews.read(items, MAX_SLOTS, full);
        List<TankView> tanks = new ArrayList<>();
        if (fluids != null) {
            for (int t = 0; t < Math.min(fluids.getTanks(), 64); t++) {
                try {
                    FluidStack f = fluids.getFluidInTank(t);
                    tanks.add(new TankView(t, f.isEmpty() ? null : Ids.id(BuiltInRegistries.FLUID, f.getFluid()),
                            f.getAmount(), fluids.getTankCapacity(t)));
                } catch (RuntimeException | LinkageError e) {
                    Skipped.one(e);
                }
            }
        }
        EnergyView ev = energy == null ? null : new EnergyView(energy.getEnergyStored(), energy.getMaxEnergyStored());
        return Read.of(new View(blockId, KnownAggregators.isAggregator(blockId), usedSide,
                items == null ? 0 : items.getSlots(), stacks.cut(), stacks.stacks(), tanks, ev));
    }

    @Override
    public Scan scan(BlockPosition c, int radius, ItemQuery query) {
        ServerLevel level = level(server, c.dimension());
        BlockPos center = new BlockPos(c.x(), c.y(), c.z());
        if (loadedChunk(level, center) == null) {
            return Scan.notLoaded();
        }
        Matcher matcher = matcher(query);
        List<Candidate> candidates = candidates(level, center, radius);
        int scanned = Math.min(candidates.size(), MAX_BLOCK_ENTITIES);
        List<Hit> hits = new ArrayList<>();
        Map<Object, Boolean> seen = new IdentityHashMap<>();
        Set<BlockPos> seenChestHalves = new HashSet<>();
        Map<Unread, Integer> unread = new EnumMap<>(Unread.class);
        Map<ChunkPos, Boolean> immediate = new HashMap<>();
        Map<ChunkPos, Boolean> extended = new HashMap<>();
        int slotsReadCut = 0;
        for (Candidate candidate : candidates.subList(0, scanned)) {
            BlockEntity be = candidate.entity();
            BlockPos pos = be.getBlockPos();
            try {
                BlockState state = be.getBlockState();
                String blockId = Ids.id(BuiltInRegistries.BLOCK, state.getBlock());
                if (KnownAggregators.isAggregator(blockId)) {
                    continue;
                }
                BlockPos partner = ContainerReadGuard.chestPartner(pos, state);
                if (partner != null) {
                    if (!seenChestHalves.add(pos)) {
                        continue;
                    }
                    seenChestHalves.add(partner);
                }
                int guardRadius = guardRadius(blockId);
                Map<ChunkPos, Boolean> cache = guardRadius == 1 ? immediate : extended;
                Unread reason = ContainerReadGuard.check(level, be, blockId, partner,
                        () -> cache.computeIfAbsent(new ChunkPos(pos), cp ->
                                ContainerReadGuard.neighboursLoaded(level, cp.x, cp.z, guardRadius)));
                if (reason != null) {
                    unread.merge(reason, 1, Integer::sum);
                    continue;
                }
                IItemHandler handler = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, state, be, null);
                if (handler == null || seen.put(handler, Boolean.TRUE) != null) {
                    continue;
                }
                int slots = handler.getSlots();
                if (slots > MAX_SLOTS) {
                    slotsReadCut++;
                }
                int used = 0;
                long count = 0;
                for (int i = 0; i < Math.min(slots, MAX_SLOTS); i++) {
                    ItemStack stack = handler.getStackInSlot(i);
                    if (!stack.isEmpty()) {
                        used++;
                        if (query.isFilter() && matcher.matches(stack)) {
                            count += stack.getCount();
                        }
                    }
                }
                if (!query.isFilter() || count != 0) {
                    hits.add(new Hit(pos.getX(), pos.getY(), pos.getZ(), blockId, used, slots, count,
                            Math.sqrt(candidate.distanceSquared())));
                }
            } catch (RuntimeException | LinkageError e) {
                Skipped.one(e);
            }
        }
        return new Scan(true, hits, scanned, scanned < candidates.size(), unread, slotsReadCut);
    }

    private record Candidate(BlockEntity entity, double distanceSquared) {
    }

    private static List<Candidate> candidates(ServerLevel level, BlockPos center, int radius) {
        List<Candidate> result = new ArrayList<>();
        for (int cx = (center.getX() - radius) >> 4; cx <= (center.getX() + radius) >> 4; cx++) {
            for (int cz = (center.getZ() - radius) >> 4; cz <= (center.getZ() + radius) >> 4; cz++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) {
                    continue;
                }
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    double d2 = be.getBlockPos().distToCenterSqr(center.getX() + 0.5,
                            center.getY() + 0.5, center.getZ() + 0.5);
                    if (d2 <= (double) radius * radius && !be.isRemoved()) {
                        result.add(new Candidate(be, d2));
                    }
                }
            }
        }
        result.sort(Comparator.comparingDouble(Candidate::distanceSquared)
                .thenComparingInt(c -> c.entity().getBlockPos().getX())
                .thenComparingInt(c -> c.entity().getBlockPos().getY())
                .thenComparingInt(c -> c.entity().getBlockPos().getZ()));
        return result;
    }

    private interface Matcher {
        boolean matches(ItemStack stack);
    }

    private static Matcher matcher(ItemQuery query) {
        if (query.item() != null) {
            ResourceLocation id = ResourceLocation.parse(query.item());
            Item item = BuiltInRegistries.ITEM.getOptional(id)
                    .orElseThrow(() -> new ToolArgException("unknown item: " + query.item()));
            return stack -> stack.is(item);
        }
        if (query.tag() != null) {
            TagKey<Item> tag = TagKey.create(Registries.ITEM, ResourceLocation.parse(query.tag()));
            return stack -> stack.is(tag);
        }
        return stack -> true;
    }
}
