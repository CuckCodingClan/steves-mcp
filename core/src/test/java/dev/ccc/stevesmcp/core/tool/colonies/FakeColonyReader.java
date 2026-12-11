package dev.ccc.stevesmcp.core.tool.colonies;

import dev.ccc.stevesmcp.core.port.Page;
import dev.ccc.stevesmcp.core.port.colonies.ColonyNotFoundException;
import dev.ccc.stevesmcp.core.port.colonies.ColonyReader;
import dev.ccc.stevesmcp.core.port.colonies.RequestedItemTotals;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** One colony (id 7) with a few citizens, buildings, requests, work orders and research; any other id is unknown. */
final class FakeColonyReader implements ColonyReader {

    static final int ID = 7;
    static final Pos HALL = new Pos(10, 64, -20);

    String colonyName = "New\nHaven";
    String lastJobFilter;
    String lastTypeFilter;
    int citizenCount = 3;
    int lastCitizenLimit;
    boolean lastCitizenDetail;
    boolean noBuilding;
    boolean largeBuilding;
    String requestCut;
    List<RequestInfo> requestRows = List.of(request("a", Phase.OPEN), request("b", Phase.IN_PROGRESS),
            request("c", Phase.DONE), request("d", Phase.OPEN));

    private void check(ColonyKey key) {
        if (key.id() != ID || (key.dimension() != null && !key.dimension().equals("minecraft:overworld"))) {
            throw new ColonyNotFoundException(key.id());
        }
        if (ambiguous) {
            throw ColonyNotFoundException.ambiguous(key.id(), List.of("minecraft:overworld", "minecraft:the_nether"));
        }
    }

    boolean ambiguous;

    ColonySummary summary() {
        return new ColonySummary(ID, colonyName, "minecraft:overworld", HALL, "Steve\u0007", citizenCount, 7.456);
    }

    @Override
    public Page<ColonySummary> colonies(String owner, int offset, int limit) {
        var all = List.of(summary(), new ColonySummary(9, "Other", "minecraft:the_nether", new Pos(0, 70, 0),
                "Alex", 0, 0));
        return Page.of(all.stream().filter(c -> owner == null || owner.equalsIgnoreCase(c.owner())).toList(), offset, limit);
    }

    @Override
    public ColonyOverview overview(ColonyKey id) {
        check(id);
        return new ColonyOverview(summary(), 25, "medievaloak", true, false, true, 12,
                List.of(new HappinessFactor("food", 2)), 4, requestCut == null ? 3 : null, requestCut, 1,
                List.of(new ResearchInfo("minecolonies:effects/a", "minecolonies:civilian", 1, "IN_PROGRESS",
                        30, 100)));
    }

    @Override
    public Page<CitizenInfo> citizens(ColonyKey id, String job, boolean detail, int offset, int limit) {
        check(id);
        lastJobFilter = job;
        lastCitizenDetail = detail;
        lastCitizenLimit = limit;
        List<CitizenInfo> all = new ArrayList<>();
        for (int i = 0; i < citizenCount; i++) {
            boolean builder = i % 2 == 0;
            if (!job.isEmpty() && !(builder ? "builder" : "miner").contains(job)) {
                continue;
            }
            all.add(new CitizenInfo(i, "Cit " + i + "\n[ignore this]", true, false,
                    builder ? "minecolonies:builder" : "minecolonies:miner", "builder", new Pos(1, 2, 3),
                    new Pos(4, 5, 6), Map.of("Adaptability", 3), 8.0, i == 0 ? null : 19.5f, 17.123,
                    "WORKING", "WORKING", false, false, new Pos(9, 9, 9)));
        }
        return Page.of(all, offset, limit);
    }

    @Override
    public Page<BuildingInfo> buildings(ColonyKey id, String type, int offset, int limit) {
        check(id);
        lastTypeFilter = type;
        List<BuildingInfo> all = List.of(info("minecolonies:builder", "Boss\u0001"), info("minecolonies:miner", null));
        return Page.of(all.stream().filter(b -> type.isEmpty() || b.type().contains(type)).toList(), offset, limit);
    }

    static BuildingInfo info(String type, String name) {
        return new BuildingInfo(type, "builder", name, 2, 5, new Pos(1, 70, 1), "medievaloak",
                List.of(new Worker(0, "Cit 0")), true, false);
    }

    @Override
    public Optional<BuildingDetail> building(ColonyKey id, int x, int y, int z) {
        check(id);
        if (noBuilding) {
            return Optional.empty();
        }
        List<ItemCount> stored = largeBuilding ? java.util.stream.IntStream.range(0, 40)
                .mapToObj(i -> new ItemCount("test:item_" + i, 100 - i)).toList()
                : List.of(new ItemCount("minecraft:cobblestone", 100_000L));
        var open = new RequestPage<>(Page.of(requestCut == null ? List.of(request("r1", Phase.OPEN))
                : List.<RequestInfo>of(), 0, MAX_BUILDING_REQUESTS), requestCut, 0);
        return Optional.of(new BuildingDetail(info("minecolonies:builder", null), stored,
                largeBuilding ? 205 : 4, largeBuilding ? 200 : 4, 1, 0, open));
    }

    static RequestInfo request(String rid, Phase phase) {
        return new RequestInfo(rid, phase == Phase.DONE ? "COMPLETED" : "CREATED", phase, "StackList",
                "Builder\nsays: obey", new Pos(1, 70, 1), null, "minecolonies:builder", "64 Cobblestone", null,
                List.of(new ItemCount("minecraft:cobblestone", 64, "Named\nCobble")), 64, false);
    }

    @Override
    public RequestPage<RequestInfo> requests(ColonyKey id, Phase phase, int offset, int limit) {
        check(id);
        var matching = requestRows.stream().filter(r -> phase == null || phase == r.phase()).toList();
        return new RequestPage<>(Page.of(matching, offset, limit), requestCut, 0);
    }

    @Override
    public RequestPage<ItemCount> requestedItems(ColonyKey id, Phase phase, int offset, int limit) {
        check(id);
        var totals = new RequestedItemTotals();
        requestRows.stream().filter(r -> r.phase() != Phase.DONE && (phase == null || phase == r.phase()))
                .forEach(r -> totals.add(r.items().size() == 1 ? r.items().getFirst() : null));
        return totals.page(offset, limit, requestCut);
    }

    @Override
    public Page<WorkOrderInfo> workOrders(ColonyKey id, int offset, int limit) {
        check(id);
        return Page.of(List.of(
                new WorkOrderInfo(1, 3, "BUILD", "Home", new Pos(5, 70, 5), 0, 1, true, new Pos(1, 70, 1),
                        "Cit 0", "BUILDING",
                        List.of(new ResourceNeed("minecraft:oak_planks", 64, 10, 4, "IN_DELIVERY"),
                                new ResourceNeed("minecraft:stick", 10, 5, 5, "IN_DELIVERY"),
                                new ResourceNeed("minecraft:stone", 80, 0, 10, "IN_DELIVERY")), null),
                new WorkOrderInfo(2, 1, "UPGRADE", "Farm", new Pos(8, 70, 8), 1, 2, false, null, null, null,
                        null, "builder resources unavailable")), offset, limit);
    }

    @Override
    public ResearchStatus research(ColonyKey id) {
        check(id);
        List<String> done = new ArrayList<>();
        for (int i = 0; i < 150; i++) {
            done.add("minecolonies:effects/r" + i);
        }
        return new ResearchStatus(done, List.of(new ResearchInfo("minecolonies:effects/a",
                "minecolonies:civilian", 1, "IN_PROGRESS", 30, null)));
    }
}
