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
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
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
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * Reads containers through NeoForge capabilities only. Never calls insert or extract, never loads a chunk
 * ({@code isLoaded} before every lookup, {@code getChunkNow} for scans), never touches mod classes.
 */
public final class NeoForgeContainerReader implements ContainerReader {

    private final MinecraftServer server;

    public NeoForgeContainerReader(MinecraftServer server) {
        this.server = server;
    }

    static ServerLevel level(MinecraftServer server, String dimension) {
        ServerLevel level = server.getLevel(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(dimension)));
        if (level == null) {
            throw new ToolNotAvailableException("unknown dimension: " + dimension);
        }
        return level;
    }

    @Override
    public Read read(BlockPosition p, String sideName, boolean full) {
        ServerLevel level = level(server, p.dimension());
        BlockPos pos = new BlockPos(p.x(), p.y(), p.z());
        if (!level.isLoaded(pos)) {
            return Read.notLoaded();
        }
        BlockState state = level.getBlockState(pos);
        BlockEntity be = level.getBlockEntity(pos);
        String blockId = Ids.id(BuiltInRegistries.BLOCK, state.getBlock());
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
        if (!level.isLoaded(center)) {
            return Scan.notLoaded();
        }
        Matcher matcher = matcher(query);
        int minCx = (c.x() - radius) >> 4;
        int maxCx = (c.x() + radius) >> 4;
        int minCz = (c.z() - radius) >> 4;
        int maxCz = (c.z() + radius) >> 4;
        List<ChunkPos> chunks = new ArrayList<>();
        for (int cx = minCx; cx <= maxCx; cx++) {
            for (int cz = minCz; cz <= maxCz; cz++) {
                chunks.add(new ChunkPos(cx, cz));
            }
        }
        // Nearest chunks first, so when the cap cuts the scan it drops the far ones.
        ChunkPos home = new ChunkPos(center);
        chunks.sort(Comparator.comparingLong(cp -> (long) (cp.x - home.x) * (cp.x - home.x)
                + (long) (cp.z - home.z) * (cp.z - home.z)));
        double r2 = (double) radius * radius;
        List<Hit> hits = new ArrayList<>();
        Map<Object, Boolean> seen = new IdentityHashMap<>();
        int scanned = 0;
        boolean truncated = false;
        outer:
        for (ChunkPos cp : chunks) {
            LevelChunk chunk = level.getChunkSource().getChunkNow(cp.x, cp.z); // null when not loaded; never loads
            if (chunk == null) {
                continue;
            }
            for (BlockEntity be : new ArrayList<>(chunk.getBlockEntities().values())) {
                BlockPos pos = be.getBlockPos();
                double d2 = pos.distToCenterSqr(c.x() + 0.5, c.y() + 0.5, c.z() + 0.5);
                if (d2 > r2) {
                    continue;
                }
                if (scanned >= MAX_BLOCK_ENTITIES) {
                    truncated = true;
                    break outer;
                }
                scanned++;
                try {
                    BlockState state = be.getBlockState();
                    if (state.getBlock() instanceof ChestBlock && state.hasProperty(ChestBlock.TYPE)
                            && state.getValue(ChestBlock.TYPE) == ChestType.LEFT) {
                        continue; // double chest: the RIGHT half reports the combined inventory once
                    }
                    String blockId = Ids.id(BuiltInRegistries.BLOCK, state.getBlock());
                    if (KnownAggregators.isAggregator(blockId)) {
                        continue;
                    }
                    IItemHandler handler = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, state, be, null);
                    if (handler == null || seen.put(handler, Boolean.TRUE) != null) {
                        continue;
                    }
                    int slots = handler.getSlots();
                    int used = 0;
                    long count = 0;
                    for (int i = 0; i < Math.min(slots, MAX_SLOTS); i++) {
                        ItemStack s = handler.getStackInSlot(i);
                        if (s.isEmpty()) {
                            continue;
                        }
                        used++;
                        if (matcher.matches(s)) {
                            count += s.getCount();
                        }
                    }
                    if (query.isFilter() && count == 0) {
                        continue;
                    }
                    hits.add(new Hit(pos.getX(), pos.getY(), pos.getZ(), blockId, used, slots, count, Math.sqrt(d2)));
                } catch (RuntimeException | LinkageError e) {
                    Skipped.one(e);
                }
            }
        }
        hits.sort(Comparator.comparingDouble(Hit::distance));
        return new Scan(true, hits, scanned, truncated);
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
