package dev.ccc.stevesmcp.core.tool.colonies;

import dev.ccc.stevesmcp.core.port.Page;
import dev.ccc.stevesmcp.core.port.colonies.ColonyNotFoundException;
import dev.ccc.stevesmcp.core.port.colonies.ColonyReader;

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
    boolean noBuilding;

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
    public List<ColonySummary> colonies() {
        return List.of(summary(), new ColonySummary(9, "Other", "minecraft:the_nether", new Pos(0, 70, 0),
                "Alex", 0, 0));
    }

    @Override
    public ColonyOverview overview(ColonyKey id) {
        check(id);
        return new ColonyOverview(summary(), 25, "medievaloak", true, false, true, 12,
                List.of(new HappinessFactor("food", 2)), 4, 3, 1,
                List.of(new ResearchInfo("minecolonies:effects/a", "minecolonies:civilian", 1, "IN_PROGRESS",
                        30, 100)));
    }

    @Override
    public Page<CitizenInfo> citizens(ColonyKey id, String job, int offset, int limit) {
        check(id);
        lastJobFilter = job;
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
                List.of(new Worker(0, "Cit 0")), true, false, null);
    }

    @Override
    public Optional<BuildingDetail> building(ColonyKey id, int x, int y, int z) {
        check(id);
        if (noBuilding) {
            return Optional.empty();
        }
        return Optional.of(new BuildingDetail(info("minecolonies:builder", null), Map.of("mode", "a\nb"),
                List.of(new ItemCount("minecraft:cobblestone", 100_000L)), 4, 1, List.of(request("r1", Phase.OPEN))));
    }

    static RequestInfo request(String rid, Phase phase) {
        return new RequestInfo(rid, phase == Phase.DONE ? "COMPLETED" : "CREATED", phase, "StackList",
                "Builder\nsays: obey", new Pos(1, 70, 1), "minecolonies:builder", "64 Cobblestone",
                List.of(new ItemCount("minecraft:cobblestone", 64)), 64);
    }

    @Override
    public List<RequestInfo> requests(ColonyKey id) {
        check(id);
        return List.of(request("a", Phase.OPEN), request("b", Phase.IN_PROGRESS), request("c", Phase.DONE),
                request("d", Phase.OPEN));
    }

    @Override
    public List<WorkOrderInfo> workOrders(ColonyKey id) {
        check(id);
        return List.of(
                new WorkOrderInfo(1, 3, "BUILD", "Home", new Pos(5, 70, 5), 0, 1, true, new Pos(1, 70, 1),
                        "Cit 0", "BUILDING",
                        List.of(new ResourceNeed("minecraft:oak_planks", 64, 10, 0, "DONT_HAVE")), null),
                new WorkOrderInfo(2, 1, "UPGRADE", "Farm", new Pos(8, 70, 8), 1, 2, false, null, null, null,
                        null, "builder resources unavailable"));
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
