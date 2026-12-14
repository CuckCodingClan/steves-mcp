package dev.ccc.stevesmcp.mod.integration.colonies;

import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.workorders.IServerWorkOrder;
import com.minecolonies.api.research.IGlobalResearchTree;
import com.minecolonies.api.research.ILocalResearch;
import com.minecolonies.api.research.ILocalResearchTree;
import com.minecolonies.api.tileentities.AbstractTileEntityRack;
import dev.ccc.stevesmcp.core.port.Page;
import dev.ccc.stevesmcp.core.port.Skipped;
import dev.ccc.stevesmcp.core.port.colonies.ColonyReader;
import dev.ccc.stevesmcp.core.port.colonies.ColonyReader.*;
import dev.ccc.stevesmcp.core.tool.BlockPosition;
import dev.ccc.stevesmcp.mod.Ids;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * Implements the {@link ColonyReader} port with the MineColonies server API. Server thread only (the tool
 * dispatcher already runs there). Read-only: every lookup is a "get", and chunks are never loaded.
 */
final class MineColoniesReader implements ColonyReader {

    private static final int MAX_RACKS = 200;

    private final MinecraftServer server;
    private final ColonyLookup lookup;

    MineColoniesReader(MinecraftServer server) {
        this.server = server;
        this.lookup = new ColonyLookup(server);
    }

    private ColonySummary summary(IColony c, String owner) {
        return new ColonySummary(c.getID(), c.getName(), c.getDimension().location().toString(),
                Mc.pos(c.getCenter()), owner, c.getCitizenManager().getCurrentCitizenCount(), c.getOverallHappiness());
    }

    private record OwnedColony(IColony colony, String owner) {
    }

    @Override
    public Page<ColonySummary> colonies(String owner, int offset, int limit) {
        List<OwnedColony> matching = new ArrayList<>();
        for (IColony c : lookup.all()) {
            try {
                String name = c.getPermissions().getOwnerName();
                if (owner == null || owner.equalsIgnoreCase(name)) {
                    matching.add(new OwnedColony(c, name));
                }
            } catch (RuntimeException | LinkageError e) {
                Skipped.one(e);
            }
        }
        Page<OwnedColony> page = Page.of(matching, offset, limit);
        List<ColonySummary> out = new ArrayList<>();
        for (OwnedColony c : page.items()) {
            try {
                out.add(summary(c.colony(), c.owner()));
            } catch (RuntimeException | LinkageError e) {
                Skipped.one(e);
            }
        }
        return new Page<>(out, page.total(), page.offset(), page.hasMore());
    }

    @Override
    public ColonySummary summary(ColonyKey key) {
        IColony c = lookup.find(key);
        return summary(c, c.getPermissions().getOwnerName());
    }

    @Override
    public PlayerColony colonyOfPlayer(String player) {
        ServerPlayer p = server.getPlayerList().getPlayerByName(player);
        if (p == null) {
            return new PlayerColony(false, null);
        }
        String dimension = p.level().dimension().location().toString();
        BlockPos at = p.blockPosition();
        // The world group's lookup: "get" save data only, and only for the player's (loaded) chunk.
        Optional<Integer> id = new ColonyOwnership(server)
                .at(new BlockPosition(dimension, at.getX(), at.getY(), at.getZ()))
                .map(m -> m.get("colony") instanceof Map<?, ?> colony && colony.get("id") instanceof Integer i ? i : null);
        return new PlayerColony(true, id.map(i -> new ColonyKey(i, dimension)).orElse(null));
    }

    @Override
    public ColonyOverview overview(ColonyKey key) {
        IColony c = lookup.find(key);
        Map<String, Integer> factors = new LinkedHashMap<>();
        for (ICitizenData d : c.getCitizenManager().getCitizens()) {
            for (String m : d.getCitizenHappinessHandler().getModifiers()) {
                factors.merge(m, 1, Integer::sum);
            }
        }
        List<HappinessFactor> list = new ArrayList<>();
        factors.forEach((n, k) -> list.add(new HappinessFactor(n, k)));
        RequestReads.Count open = RequestReads.countOpen(c);
        List<ResearchInfo> running = new ArrayList<>();
        for (ILocalResearch r : c.getResearchManager().getResearchTree().getResearchInProgress()) {
            try {
                running.add(research(r));
            } catch (RuntimeException | LinkageError e) {
                Skipped.one(e);
            }
        }
        return new ColonyOverview(summary(c, c.getPermissions().getOwnerName()),
                c.getCitizenManager().getMaxCitizens(), c.getStructurePack(),
                c.isActive(), c.isColonyUnderAttack(), c.getRaiderManager().isRaided(), c.getDay(), list,
                c.getServerBuildingManager().getBuildings().size(), open.open(), open.truncatedReason(),
                c.getWorkManager().getWorkOrders().size(), running);
    }

    @Override
    public Page<CitizenInfo> citizens(ColonyKey key, String jobFilter, CitizenStatus status, boolean detail,
                                      int offset, int limit) {
        IColony c = lookup.find(key);
        List<ICitizenData> all = new ArrayList<>();
        for (ICitizenData d : c.getCitizenManager().getCitizens()) {
            try {
                String job = jobFilter.isEmpty() ? null : PeopleMapper.jobId(d);
                if ((jobFilter.isEmpty() || (job != null && job.toLowerCase(Locale.ROOT).contains(jobFilter)))
                        && (status == null || PeopleMapper.has(d, status))) {
                    all.add(d);
                }
            } catch (RuntimeException | LinkageError e) {
                Skipped.one(e);
            }
        }
        all.sort((a, b) -> Integer.compare(a.getId(), b.getId()));
        Page<ICitizenData> page = Page.of(all, offset, limit);
        List<CitizenInfo> items = new ArrayList<>();
        for (ICitizenData d : page.items()) {
            try {
                items.add(PeopleMapper.citizen(c, d, detail));
            } catch (RuntimeException | LinkageError e) {
                Skipped.one(e);
            }
        }
        return new Page<>(items, page.total(), page.offset(), page.hasMore());
    }

    private List<IBuilding> sortedBuildings(IColony c, String typeFilter) {
        List<IBuilding> all = new ArrayList<>();
        for (IBuilding b : c.getServerBuildingManager().getBuildings().values()) {
            try {
                String type = Mc.buildingType(b);
                if (typeFilter.isEmpty() || type.toLowerCase(Locale.ROOT).contains(typeFilter)) {
                    all.add(b);
                }
            } catch (RuntimeException | LinkageError e) {
                Skipped.one(e);
            }
        }
        all.sort((a, b) -> {
            BlockPos p = a.getID();
            BlockPos q = b.getID();
            return p.getX() != q.getX() ? Integer.compare(p.getX(), q.getX())
                    : p.getZ() != q.getZ() ? Integer.compare(p.getZ(), q.getZ()) : Integer.compare(p.getY(), q.getY());
        });
        return all;
    }

    @Override
    public Page<BuildingInfo> buildings(ColonyKey key, String typeFilter, int offset, int limit) {
        IColony c = lookup.find(key);
        Page<IBuilding> page = Page.of(sortedBuildings(c, typeFilter), offset, limit);
        List<BuildingInfo> items = new ArrayList<>();
        for (IBuilding b : page.items()) {
            try {
                items.add(PeopleMapper.building(c, b));
            } catch (RuntimeException | LinkageError e) {
                Skipped.one(e);
            }
        }
        return new Page<>(items, page.total(), page.offset(), page.hasMore());
    }

    @Override
    public Optional<BuildingDetail> building(ColonyKey key, int x, int y, int z) {
        IColony c = lookup.find(key);
        IBuilding b = c.getServerBuildingManager().getBuildings().get(new BlockPos(x, y, z));
        if (b == null) {
            return Optional.empty();
        }
        ServerLevel level = lookup.level(c);
        Map<String, Long> sums = new LinkedHashMap<>();
        var racks = b.getContainers().stream().filter(p -> !p.equals(b.getID())).distinct()
                .sorted(Comparator.<BlockPos>comparingInt(BlockPos::getX).thenComparingInt(BlockPos::getY)
                        .thenComparingInt(BlockPos::getZ)).toList();
        int scanned = Math.min(racks.size(), MAX_RACKS);
        int unloaded = 0;
        int missing = 0;
        for (BlockPos p : racks.subList(0, scanned)) {
            var chunk = level == null ? null : level.getChunkSource().getChunkNow(p.getX() >> 4, p.getZ() >> 4);
            if (chunk == null) {
                unloaded++;
                continue;
            }
            // Look at live rack entities only; even CHECK can unpack a pending block entity tag.
            if (!(chunk.getBlockEntities().get(p) instanceof AbstractTileEntityRack rack)) {
                missing++;
                continue;
            }
            try {
                IItemHandler inv = rack.getInventory();
                int slots = inv.getSlots();
                for (int i = 0; i < slots; i++) {
                    Mc.add(sums, inv.getStackInSlot(i));
                }
            } catch (RuntimeException | LinkageError e) {
                Skipped.one(e);
            }
        }
        var open = RequestReads.page(c, null, b.getID(), 0, MAX_BUILDING_REQUESTS);
        return Optional.of(new BuildingDetail(PeopleMapper.building(c, b), Mc.sorted(sums),
                racks.size(), scanned, unloaded, missing, open));
    }

    @Override
    public RequestPage<RequestInfo> requests(ColonyKey key, Phase phase, int offset, int limit) {
        return RequestReads.page(lookup.find(key), phase, null, offset, limit);
    }

    @Override
    public RequestPage<ItemCount> requestedItems(ColonyKey key, Phase phase, int offset, int limit) {
        return RequestReads.grouped(lookup.find(key), phase, offset, limit);
    }

    @Override
    public Page<WorkOrderInfo> workOrders(ColonyKey key, int offset, int limit) {
        IColony c = lookup.find(key);
        List<IServerWorkOrder> orders = new ArrayList<>(c.getWorkManager().getWorkOrders().values());
        orders.sort((a, b) -> Integer.compare(b.getPriority(), a.getPriority()) != 0
                ? Integer.compare(b.getPriority(), a.getPriority()) : Integer.compare(a.getID(), b.getID()));
        Page<IServerWorkOrder> page = Page.of(orders, offset, limit);
        List<WorkOrderInfo> out = new ArrayList<>();
        for (IServerWorkOrder w : page.items()) {
            try {
                out.add(workOrder(c, w));
            } catch (RuntimeException | LinkageError e) {
                Skipped.one(e);
            }
        }
        return new Page<>(out, page.total(), page.offset(), page.hasMore());
    }

    private static WorkOrderInfo workOrder(IColony c, IServerWorkOrder w) {
        BuilderResources.Result res = BuilderResources.resources(c, w);
        String builder = null;
        Pos claimedBy = null;
        if (w.isClaimed()) {
            claimedBy = Mc.pos(w.getClaimedBy());
            IBuilding hut = c.getServerBuildingManager().getBuilding(w.getClaimedBy());
            if (hut != null) {
                for (ICitizenData d : hut.getAllAssignedCitizen()) {
                    builder = d.getName();
                    break;
                }
            }
        }
        return new WorkOrderInfo(w.getID(), w.getPriority(), w.getWorkOrderType().name(),
                w.getDisplayName().getString(), Mc.pos(w.getLocation()), w.getCurrentLevel(),
                w.getTargetLevel(), w.isClaimed(), claimedBy, builder,
                w.getStage() == null ? null : w.getStage().name(), res.resources(), res.note());
    }

    private ResearchInfo research(ILocalResearch r) {
        Integer required = null;
        try {
            required = IGlobalResearchTree.getInstance().getBranchData(r.getBranch()).getBaseTime(r.getDepth());
        } catch (RuntimeException e) {
            // unknown branch: leave null
        }
        return new ResearchInfo(Ids.text(r.getId()), Ids.text(r.getBranch()), r.getDepth(), r.getState().name(),
                r.getProgress(), required);
    }

    @Override
    public ResearchStatus research(ColonyKey key) {
        ILocalResearchTree tree = lookup.find(key).getResearchManager().getResearchTree();
        List<String> done = new ArrayList<>();
        tree.getCompletedList().forEach(id -> done.add(Ids.text(id)));
        List<ResearchInfo> running = new ArrayList<>();
        for (ILocalResearch r : tree.getResearchInProgress()) {
            try {
                running.add(research(r));
            } catch (RuntimeException | LinkageError e) {
                Skipped.one(e);
            }
        }
        return new ResearchStatus(done, running);
    }
}
