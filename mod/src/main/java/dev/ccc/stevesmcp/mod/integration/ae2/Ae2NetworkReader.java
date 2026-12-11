package dev.ccc.stevesmcp.mod.integration.ae2;

import appeng.api.config.PowerUnit;
import appeng.api.implementations.blockentities.IChestOrDrive;
import appeng.api.networking.GridHelper;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.IInWorldGridNodeHost;
import appeng.api.networking.crafting.CraftingJobStatus;
import appeng.api.networking.crafting.ICraftingCPU;
import appeng.api.networking.crafting.ICraftingService;
import appeng.api.networking.energy.IEnergyService;
import appeng.api.networking.pathing.IPathingService;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.AEKeyType;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.AEKeyFilter;
import appeng.api.storage.IStorageProvider;
import appeng.api.storage.StorageCells;
import appeng.api.storage.cells.IBasicCellItem;
import appeng.blockentity.storage.DriveBlockEntity;
import appeng.blockentity.storage.MEChestBlockEntity;
import appeng.me.cells.BasicCellInventory;
import dev.ccc.stevesmcp.core.port.Skipped;
import dev.ccc.stevesmcp.core.port.ae2.Ae2Reader;
import dev.ccc.stevesmcp.core.tool.BlockPosition;
import dev.ccc.stevesmcp.core.tool.ToolNotAvailableException;
import dev.ccc.stevesmcp.mod.Ids;
import it.unimi.dsi.fastutil.objects.Object2LongMap;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import org.jetbrains.annotations.Nullable;

/**
 * Reads an AE2 network. Only ever called on the server thread. Uses getters only: nothing here inserts, extracts,
 * injects power, submits or cancels a job. The grid is found with {@link GridHelper#getNodeHost}, which reads a
 * capability and never loads a chunk; the caller checks {@link #isLoaded} first.
 */
final class Ae2NetworkReader implements Ae2Reader {

    private final MinecraftServer server;

    Ae2NetworkReader(MinecraftServer server) {
        this.server = server;
    }

    // ---- lookup ----

    private @Nullable ServerLevel level(BlockPosition pos) {
        ResourceLocation id = ResourceLocation.tryParse(pos.dimension());
        return id == null ? null : server.getLevel(ResourceKey.create(Registries.DIMENSION, id));
    }

    @Override
    public boolean isLoaded(BlockPosition pos) {
        ServerLevel level = level(pos);
        // An unknown dimension is answered by the tools as "no network", not as "not loaded".
        return level == null || level.hasChunkAt(new BlockPos(pos.x(), pos.y(), pos.z()));
    }

    private IGridNode node(BlockPosition pos) {
        ServerLevel level = level(pos);
        if (level == null) {
            throw new ToolNotAvailableException("unknown dimension " + pos.dimension());
        }
        BlockPos blockPos = new BlockPos(pos.x(), pos.y(), pos.z());
        if (!level.hasChunkAt(blockPos)) {
            throw new ToolNotAvailableException("the chunk is not loaded");
        }
        var chunk = level.getChunkSource().getChunkNow(blockPos.getX() >> 4, blockPos.getZ() >> 4);
        var be = chunk == null ? null : chunk.getBlockEntity(blockPos,
                net.minecraft.world.level.chunk.LevelChunk.EntityCreationType.CHECK);
        IInWorldGridNodeHost host = be == null ? null : GridHelper.getNodeHost(level, blockPos);
        if (host == null) {
            throw new ToolNotAvailableException("no AE2 network block at " + pos.x() + " " + pos.y() + " " + pos.z());
        }
        IGridNode node = Ae2Grids.node(host);
        if (node == null) {
            throw new ToolNotAvailableException("the AE2 block has no grid node (not initialised yet)");
        }
        return node;
    }

    private IGrid grid(BlockPosition pos) {
        IGrid grid = node(pos).getGrid();
        if (grid == null || grid.isEmpty()) {
            throw new ToolNotAvailableException("the AE2 network is empty");
        }
        return grid;
    }

    /** The grid, or ToolNotAvailableException when it is unpowered or still booting. */
    private IGrid readyGrid(BlockPosition pos) {
        IGrid grid = grid(pos);
        if (!grid.getEnergyService().isNetworkPowered()) {
            throw new ToolNotAvailableException("the AE2 network is not powered; check ae2_network_info");
        }
        if (grid.getPathingService().isNetworkBooting()) {
            throw new ToolNotAvailableException("the AE2 network is still booting");
        }
        return grid;
    }

    // ---- key helpers ----

    private static String kind(AEKey key) {
        AEKeyType type = key.getType();
        if (type == AEKeyType.items()) {
            return KIND_ITEM;
        }
        if (type == AEKeyType.fluids()) {
            return KIND_FLUID;
        }
        return typeId(key).contains("chemical") ? KIND_CHEMICAL : KIND_OTHER;
    }

    /** The key's id; null-safe for keys whose object is missing from its registry. */
    private static String keyId(AEKey key) {
        try {
            return Ids.text(key.getId());
        } catch (RuntimeException e) {
            return Ids.UNREGISTERED + key.getClass().getName();
        }
    }

    private static String typeId(AEKey key) {
        AEKeyType type = key.getType();
        return type == null ? Ids.UNREGISTERED + "null" : Ids.text(type.getId());
    }

    private static String name(AEKey key) {
        try {
            return key.getDisplayName().getString();
        } catch (RuntimeException e) {
            return keyId(key);
        }
    }

    // ---- network info ----

    @Override
    public NetworkInfo networkInfo(BlockPosition pos) {
        IGrid grid = grid(pos);
        IEnergyService energy = grid.getEnergyService();
        IPathingService pathing = grid.getPathingService();
        boolean powered = energy.isNetworkPowered();
        boolean booting = pathing.isNetworkBooting();
        double stored = energy.getStoredPower();
        double max = energy.getMaxStoredPower();

        int drives = 0;
        int cells = 0;
        CellTotals items = new CellTotals();
        CellTotals fluids = new CellTotals();
        CellTotals other = new CellTotals();
        for (Class<?> machineClass : grid.getMachineClasses()) {
            if (!IChestOrDrive.class.isAssignableFrom(machineClass)) {
                continue;
            }
            for (IGridNode gn : grid.getMachineNodes(machineClass)) {
                if (!(gn.getService(IStorageProvider.class) instanceof IChestOrDrive drive)) {
                    continue;
                }
                drives++;
                for (int slot = 0; slot < drive.getCellCount(); slot++) {
                    Item cell = drive.getCellItem(slot);
                    if (cell == null) {
                        continue;
                    }
                    cells++;
                    addCell(cell, cellStack(drive, slot), items, fluids, other);
                }
            }
        }
        // AE2 may rebuild its private inventory cache if it is stale.
        int keyTypes = powered && !booting ? grid.getStorageService().getCachedInventory().size() : 0;
        return new NetworkInfo(powered && !booting, powered, booting,
                pathing.getControllerState().name(), pathing.getChannelMode().name(), pathing.getUsedChannels(),
                stored, max, ae(PowerUnit.FE, stored), ae(PowerUnit.FE, max),
                energy.getIdlePowerUsage(), energy.getAvgPowerUsage(), energy.getAvgPowerInjection(),
                drives, cells, keyTypes, items.toRecord(), fluids.toRecord(), other.toRecord());
    }

    private static double ae(PowerUnit target, double ae) {
        return PowerUnit.AE.convertTo(target, ae);
    }

    private static ItemStack cellStack(IChestOrDrive drive, int slot) {
        try {
            if (drive instanceof DriveBlockEntity be) {
                return be.getInternalInventory().getStackInSlot(slot);
            }
            if (drive instanceof MEChestBlockEntity be) {
                return slot == 0 ? be.getCell() : ItemStack.EMPTY;
            }
        } catch (RuntimeException | LinkageError e) {
            // fall through: the cell is counted without byte numbers
        }
        return ItemStack.EMPTY;
    }

    private static void addCell(Item cell, ItemStack stack, CellTotals items, CellTotals fluids, CellTotals other) {
        if (!(cell instanceof IBasicCellItem basic) || stack.isEmpty()) {
            // Creative, third-party and unreadable cells have no bytes in the API.
            other.cells++;
            other.unmeasured++;
            return;
        }
        AEKeyType type = basic.getKeyType();
        CellTotals target = type == AEKeyType.items() ? items : type == AEKeyType.fluids() ? fluids : other;
        target.cells++;
        target.total += basic.getBytes(stack);
        // BasicCellInventory is AE2 internal (not appeng.api): if it changes, bytes become null, the tool still works.
        try {
            if (StorageCells.getCellInventory(stack, null) instanceof BasicCellInventory inv) {
                target.used += inv.getUsedBytes();
            } else {
                target.unmeasured++;
            }
        } catch (RuntimeException | LinkageError e) {
            target.unmeasured++;
            target.failed = true;
        }
    }

    private static final class CellTotals {
        int cells;
        long total;
        long used;
        int unmeasured;
        boolean failed;

        ByteTotals toRecord() {
            return new ByteTotals(cells, total, failed ? null : used, unmeasured);
        }
    }

    // ---- stored keys ----

    @Override
    public Iterable<StoredKey> storedKeys(BlockPosition pos) {
        IGrid grid = readyGrid(pos);
        ICraftingService crafting = grid.getCraftingService();
        KeyCounter counter = grid.getStorageService().getCachedInventory();
        return () -> java.util.stream.StreamSupport.stream(counter.spliterator(), false).map(entry -> {
            try {
                AEKey key = entry.getKey();
                long amount = entry.getLongValue();
                return amount <= 0 ? null : new StoredKey(kind(key), typeId(key), keyId(key), amount,
                        key.hasComponents(), () -> name(key), () -> crafting.isCraftable(key), key.hashCode());
            } catch (RuntimeException | LinkageError e) {
                Skipped.one(e);
                return null;
            }
        }).iterator();
    }

    @Override
    public KeyInfo keyInfo(BlockPosition pos, String kind, String id) {
        IGrid grid = readyGrid(pos);
        if (kind.isEmpty()) {
            // Prefer a stocked or craftable kind to a registry-only match (e.g. a fluid and its item form).
            KeyInfo fallback = null;
            for (String candidate : List.of(KIND_ITEM, KIND_FLUID, KIND_CHEMICAL, KIND_OTHER)) {
                KeyInfo info = keyInfo(grid, candidate, id);
                if (info.amount() > 0 || info.craftable()) return info;
                if (fallback == null && plainKey(candidate, id) != null) fallback = info;
            }
            return fallback != null ? fallback : new KeyInfo(KIND_OTHER, id, 0, 0, false, 0, id, false);
        }
        return keyInfo(grid, kind, id);
    }

    private static KeyInfo keyInfo(IGrid grid, String kind, String id) {
        var crafting = grid.getCraftingService();
        long sum = 0;
        int variants = 0;
        boolean components = false;
        AEKey firstStored = null;
        AEKey plain = plainKey(kind, id);
        KeyCounter counter = grid.getStorageService().getCachedInventory();
        Iterable<Object2LongMap.Entry<AEKey>> candidates = plain == null
                ? (kind.equals(KIND_ITEM) || kind.equals(KIND_FLUID) ? List.of() : counter)
                : counter.findFuzzy(plain, appeng.api.config.FuzzyMode.IGNORE_ALL);
        for (Object2LongMap.Entry<AEKey> entry : candidates) {
            AEKey key = entry.getKey();
            if (entry.getLongValue() > 0 && kind(key).equals(kind) && keyId(key).equals(id)) {
                sum += entry.getLongValue();
                variants++;
                components |= key.hasComponents();
                if (firstStored == null || !key.hasComponents()) {
                    firstStored = key;
                }
            }
        }
        AEKey representative = plain != null ? plain : firstStored;
        boolean craftable = false;
        int patterns = 0;
        if (representative != null) {
            patterns = crafting.getCraftingFor(representative).size();
            craftable = patterns > 0;
        }
        String display = representative != null ? name(representative) : id;
        return new KeyInfo(kind, id, sum, variants, craftable, patterns, display, components || variants > 1);
    }

    private static @Nullable AEKey plainKey(String kind, String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        if (rl == null) {
            return null;
        }
        if (kind.equals(KIND_ITEM)) {
            return BuiltInRegistries.ITEM.getOptional(rl).map(AEItemKey::of).orElse(null);
        }
        if (kind.equals(KIND_FLUID)) {
            Fluid fluid = BuiltInRegistries.FLUID.getOptional(rl).orElse(null);
            return fluid == null || fluid == net.minecraft.world.level.material.Fluids.EMPTY ? null
                    : AEFluidKey.of(fluid);
        }
        return null;
    }

    // ---- craftables ----

    @Override
    public Iterable<CraftableKey> craftables(BlockPosition pos) {
        IGrid grid = readyGrid(pos);
        ICraftingService crafting = grid.getCraftingService();
        return () -> crafting.getCraftables(AEKeyFilter.none()).stream().map(key -> {
            try {
                return new CraftableKey(kind(key), typeId(key), keyId(key),
                        () -> name(key), () -> crafting.getCraftingFor(key).size(), key.hashCode());
            } catch (RuntimeException | LinkageError e) {
                Skipped.one(e);
                return null;
            }
        }).iterator();
    }

    // ---- crafting ----

    @Override
    public CraftingOverview crafting(BlockPosition pos) {
        IGrid grid = readyGrid(pos);
        List<Cpu> cpus = new ArrayList<>();
        for (ICraftingCPU cpu : grid.getCraftingService().getCpus()) {
            Component cpuName = cpu.getName();
            CraftingJobStatus status = cpu.getJobStatus();
            Job job = null;
            if (status != null) {
                try {
                    AEKey what = status.crafting().what();
                    job = new Job(kind(what), typeId(what), keyId(what),
                            () -> name(what), status.crafting().amount(), status.totalItems(), status.progress(),
                            status.elapsedTimeNanos());
                } catch (RuntimeException | LinkageError e) {
                    Skipped.one(e);
                }
            }
            cpus.add(new Cpu(cpuName == null ? null : cpuName.getString(), cpu.isBusy(),
                    cpu.getAvailableStorage(), cpu.getCoProcessors(), cpu.getSelectionMode().name(), job));
        }
        return new CraftingOverview(cpus);
    }
}
