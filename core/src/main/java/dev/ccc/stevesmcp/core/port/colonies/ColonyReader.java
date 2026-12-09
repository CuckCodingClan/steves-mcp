package dev.ccc.stevesmcp.core.port.colonies;

import dev.ccc.stevesmcp.core.port.Page;

import java.util.List;
import java.util.Optional;

/**
 * What the colony tools need from MineColonies, with no Minecraft or MineColonies types. The mod implements it
 * (on the server thread). Every method that takes a {@link ColonyKey} throws {@link ColonyNotFoundException} when no
 * colony matches (or, without a dimension, when several do: ids are per dimension). Text fields that a player can write (colony, citizen, building and requester names) are
 * passed on raw; the tools clean them.
 */
public interface ColonyReader {

    /** All colonies in all dimensions, ordered by id. */
    List<ColonySummary> colonies();

    ColonyOverview overview(ColonyKey colony);

    /**
     * @param jobFilter lower-case text; empty means no filter. A citizen matches when its job id contains the
     *                  text (so {@code builder} and {@code minecolonies:builder} both work).
     */
    Page<CitizenInfo> citizens(ColonyKey colony, String jobFilter, int offset, int limit);

    /** @param typeFilter lower-case text; empty means no filter. Matches when the building type id contains it. */
    Page<BuildingInfo> buildings(ColonyKey colony, String typeFilter, int offset, int limit);

    /** The building whose hut block is at the position, or empty. */
    Optional<BuildingDetail> building(ColonyKey colony, int x, int y, int z);

    /** Every request the colony's request manager holds, in a stable order. */
    List<RequestInfo> requests(ColonyKey colony);

    List<WorkOrderInfo> workOrders(ColonyKey colony);

    ResearchStatus research(ColonyKey colony);

    /** Colony ids are only unique per dimension; {@code dimension} null means any (fails when ambiguous). */
    record ColonyKey(int id, String dimension) {
    }

    record Pos(int x, int y, int z) {
    }

    record ItemCount(String item, long count) {
    }

    record ColonySummary(int id, String name, String dimension, Pos townHall, String owner, int citizens,
                         double happiness) {
    }

    /** A happiness modifier name and how many citizens carry it. */
    record HappinessFactor(String name, int citizens) {
    }

    record ColonyOverview(ColonySummary summary, int maxCitizens, String stylePack, boolean active,
                          boolean underAttack, boolean raided, int day, List<HappinessFactor> happinessFactors,
                          int buildings, int openRequests, int workOrders, List<ResearchInfo> researchInProgress) {
    }

    /**
     * @param job        job registry id, null when unemployed
     * @param health     null when the citizen entity is not loaded
     * @param status     visible status key (sleeping, eating, ...), null when none
     * @param jobStatus  IDLE, WORKING, STUCK ... or null
     * @param skills     skill name to level
     */
    record CitizenInfo(int id, String name, boolean female, boolean child, String job, String workplaceType,
                       Pos workplace, Pos home, java.util.Map<String, Integer> skills, double happiness,
                       Float health, double saturation, String status, String jobStatus, boolean sick,
                       boolean asleep, Pos position) {
    }

    record Worker(int id, String name) {
    }

    /**
     * @param damaged null when MineColonies exposes no such flag
     */
    record BuildingInfo(String type, String schematic, String name, int level, int maxLevel, Pos position,
                        String style, List<Worker> workers, boolean built, boolean upgrading, Boolean damaged) {
    }

    /**
     * @param settings      null when the settings cannot be read
     * @param storedItems   items in the racks, summed by item id, largest first
     * @param racks         number of rack positions of the building
     * @param racksUnloaded racks whose chunk is not loaded (their items are missing from {@code storedItems})
     */
    record BuildingDetail(BuildingInfo info, java.util.Map<String, String> settings, List<ItemCount> storedItems,
                          int racks, int racksUnloaded, List<RequestInfo> openRequests) {
    }

    enum Phase { OPEN, IN_PROGRESS, DONE }

    /**
     * @param state           MineColonies request state name
     * @param kind            what is requested (class name of the request, e.g. StackList, Tool, Food)
     * @param requester       display name of the requesting building or citizen, null if unknown
     * @param requesterPos    where the requester is, null if unknown
     * @param requesterBuilding building type id when the requester is a building of the colony, else null
     * @param description     short display text of the request
     * @param items           the stacks that would satisfy it (display stacks)
     * @param amount          requested amount, 0 when the request has no count
     */
    record RequestInfo(String id, String state, Phase phase, String kind, String requester, Pos requesterPos,
                       String requesterBuilding, String description, List<ItemCount> items, long amount) {
    }

    /**
     * @param missing     null when it could not be read (see {@code missingNote}) or the order is not claimed
     * @param missingNote why {@code missing} is null, null otherwise
     */
    record WorkOrderInfo(int id, int priority, String type, String name, Pos location, int currentLevel,
                         int targetLevel, boolean claimed, Pos claimedBy, String builder, String stage,
                         List<ResourceNeed> missing, String missingNote) {
    }

    /** One resource a builder still needs. */
    record ResourceNeed(String item, int needed, int available, int inDelivery, String availability) {
    }

    /**
     * @param requiredTime null when unknown
     */
    record ResearchInfo(String id, String branch, int depth, String state, int progress, Integer requiredTime) {
    }

    record ResearchStatus(List<String> completed, List<ResearchInfo> running) {
    }
}
