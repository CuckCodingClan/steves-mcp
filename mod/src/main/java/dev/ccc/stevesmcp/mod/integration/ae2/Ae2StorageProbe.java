package dev.ccc.stevesmcp.mod.integration.ae2;

import appeng.api.config.FuzzyMode;
import appeng.api.networking.IGrid;
import appeng.api.networking.IInWorldGridNodeHost;
import appeng.api.parts.IPartHost;
import appeng.api.stacks.AEItemKey;
import appeng.blockentity.storage.MEChestBlockEntity;
import appeng.parts.AEBasePart;
import appeng.parts.storagebus.StorageBusPart;
import dev.ccc.stevesmcp.core.port.Skipped;
import dev.ccc.stevesmcp.mod.storage.Budget;
import dev.ccc.stevesmcp.mod.storage.ItemMatcher;
import dev.ccc.stevesmcp.mod.storage.StorageAccess;
import dev.ccc.stevesmcp.mod.storage.StorageProbe;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;

/** AE2 grids as storage systems. Only reached through StorageProbes after the AE2 mod check. Read-only. */
public final class Ae2StorageProbe implements StorageProbe {

    public String kind() { return "ae2"; }

    public List<Member> identify(ServerLevel level, BlockEntity be) {
        if (!(be instanceof IInWorldGridNodeHost host)) return List.of();
        var node = Ae2Grids.node(host);
        IGrid grid = node == null ? null : node.getGrid();
        if (grid == null || grid.isEmpty()) return List.of();
        // An ME chest's own handler already shows its cell, which the grid counts.
        return List.of(new Member(grid, grid, be instanceof MEChestBlockEntity));
    }

    private static String unavailable(IGrid grid) {
        if (!grid.getEnergyService().isNetworkPowered()) return "not powered";
        if (grid.getPathingService().isNetworkBooting()) return "booting";
        return null;
    }

    public Count count(Object handle, ItemMatcher query, Budget budget) {
        IGrid grid = (IGrid) handle;
        String why = unavailable(grid);
        if (why != null) return Count.unavailable(why);
        var inventory = grid.getStorageService().getCachedInventory();
        long amount = 0;
        int variants = 0;
        for (var item : query.items()) {
            if (!budget.take()) return new Count(amount, variants, true, null);
            AEItemKey key = AEItemKey.of(item);
            if (key == null) continue;
            for (var entry : inventory.findFuzzy(key, FuzzyMode.IGNORE_ALL)) {
                amount += entry.getLongValue();
                variants++;
            }
        }
        return new Count(amount, variants, false, null);
    }

    public Summary summarize(Object handle, Budget budget) {
        IGrid grid = (IGrid) handle;
        boolean powered = grid.getEnergyService().isNetworkPowered();
        boolean booting = grid.getPathingService().isNetworkBooting();
        var facts = new LinkedHashMap<String, Object>();
        facts.put("powered", powered);
        facts.put("booting", booting);
        boolean online = powered && !booting;
        if (online) facts.put("stored_types", grid.getStorageService().getCachedInventory().size());
        return new Summary(online, facts, null);
    }

    static boolean isStorageBus(Class<?> c) {
        // ExtendedAE's tag/mod/precise buses do not extend StorageBusPart.
        return StorageBusPart.class.isAssignableFrom(c) || c.getName().contains("StorageBus");
    }

    public List<Link> links(Object handle, Budget budget) {
        IGrid grid = (IGrid) handle;
        var links = new ArrayList<Link>();
        for (Class<?> machine : grid.getMachineClasses()) {
            if (!isStorageBus(machine)) continue;
            for (var node : grid.getMachineNodes(machine)) {
                if (!budget.take()) return links;
                try {
                    if (node.getOwner() instanceof AEBasePart part && part.getBlockEntity().getLevel() instanceof ServerLevel level) {
                        var link = busLink(grid, level, part.getBlockEntity().getBlockPos(), part.getSide());
                        if (link != null) links.add(link);
                    }
                } catch (RuntimeException | LinkageError e) { Skipped.one(e); }
            }
        }
        return links;
    }

    private static Link busLink(IGrid grid, ServerLevel level, BlockPos host, Direction side) {
        BlockPos target = host.relative(side);
        BlockEntity be = StorageAccess.existing(level, target);
        if (be == null) return null;
        if (be instanceof IPartHost parts && parts.getPart(side.getOpposite()) != null
                && parts.getPart(side.getOpposite()).getClass().getSimpleName().contains("P2P")) {
            // UNVERIFIED: P2P tunnels are not followed; the container is only a candidate.
            return new Link("storage_bus", StorageAccess.position(level, target), null, false);
        }
        if (be instanceof IInWorldGridNodeHost other) {
            var node = Ae2Grids.node(other);
            IGrid grid2 = node == null ? null : node.getGrid();
            if (grid2 == grid) return null;
            if (grid2 != null && !grid2.isEmpty()) return new Link("storage_bus", null, grid2, true);
        }
        return new Link("storage_bus", StorageAccess.position(level, target), null, true);
    }

    public List<Link> reverseLinks(ServerLevel level, BlockPos container, Budget budget) {
        var links = new ArrayList<Link>();
        for (Direction d : Direction.values()) {
            if (!budget.take()) break;
            BlockEntity neighbour = StorageAccess.existing(level, container.relative(d));
            if (!(neighbour instanceof IPartHost host)) continue;
            var part = host.getPart(d.getOpposite());
            if (part == null || !isStorageBus(part.getClass())) continue;
            var node = part.getGridNode();
            IGrid grid = node == null ? null : node.getGrid();
            if (grid != null && !grid.isEmpty()) links.add(new Link("storage_bus", null, grid, true));
        }
        return links;
    }
}
