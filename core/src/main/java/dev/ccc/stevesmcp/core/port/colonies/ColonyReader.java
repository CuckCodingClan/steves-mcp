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

    /** Existing colonies, by dimension then id, filtered by an exact case-insensitive owner name if supplied. */
    Page<ColonySummary> colonies(String owner, int offset, int limit);

    ColonyOverview overview(ColonyKey colony);

    /** The list row of one colony, without the heavier overview reads. */
    ColonySummary summary(ColonyKey colony);

    /**
     * The colony whose claimed chunk an online player stands in. {@code online} false when the player is not
     * online; {@code colony} null when the player stands outside every colony.
     */
    PlayerColony colonyOfPlayer(String player);

    /**
     * @param jobFilter lower-case text; empty means no filter. A citizen matches when its job id contains the
     *                  text (so {@code builder} and {@code minecolonies:builder} both work).
     * @param status    only citizens with this status; null means all
     */
    Page<CitizenInfo> citizens(ColonyKey colony, String jobFilter, CitizenStatus status, boolean detail, int offset,
                               int limit);

    /**
     * Citizen filters. IDLE: has a job but its job status is not WORKING (MineColonies IDLE or STUCK). SICK: has a
     * disease. HUNGRY: saturation below MineColonies' LOW_SATURATION (6). HOMELESS: no home building. UNEMPLOYED:
     * an adult without a job.
     */
    enum CitizenStatus { IDLE, SICK, HUNGRY, HOMELESS, UNEMPLOYED }

    /** @param typeFilter lower-case text; empty means no filter. Matches when the building type id contains it. */
    Page<BuildingInfo> buildings(ColonyKey colony, String typeFilter, int offset, int limit);

    /** The building whose hut block is at the position, or empty. */
    Optional<BuildingDetail> building(ColonyKey colony, int x, int y, int z);

    int MAX_REQUEST_STACKS = 10;
    int MAX_BUILDING_REQUESTS = 20;

    /** Stable page of requests; null phase means all states. */
    RequestPage<RequestInfo> requests(ColonyKey colony, Phase phase, int offset, int limit);

    /** Stable page of item totals across matching nonterminal requests, not just the first request page. */
    RequestPage<ItemCount> requestedItems(ColonyKey colony, Phase phase, int offset, int limit);

    Page<WorkOrderInfo> workOrders(ColonyKey colony, int offset, int limit);

    ResearchStatus research(ColonyKey colony);

    /** Colony ids are only unique per dimension; {@code dimension} null means any (fails when ambiguous). */
    record ColonyKey(int id, String dimension) {
    }

    record PlayerColony(boolean online, ColonyKey colony) {
    }

    record Pos(int x, int y, int z) {
    }

    record ItemCount(String item, long count, String name) {
        public ItemCount(String item, long count) {
            this(item, count, null);
        }
    }

    /** A cut request scan or unavailable read-only source can make totals partial. */
    record RequestPage<T>(Page<T> page, String truncatedReason, int ungroupedRequests) {
    }

    record ColonySummary(int id, String name, String dimension, Pos townHall, String owner, int citizens,
                         double happiness) {
    }

    /** A happiness modifier name and how many citizens carry it. */
    record HappinessFactor(String name, int citizens) {
    }

    record ColonyOverview(ColonySummary summary, int maxCitizens, String stylePack, boolean active,
                          boolean underAttack, boolean raided, int day, List<HappinessFactor> happinessFactors,
                          int buildings, Integer openRequests, String requestTruncatedReason,
                          int workOrders, List<ResearchInfo> researchInProgress) {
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

    record BuildingInfo(String type, String schematic, String name, int level, int maxLevel, Pos position,
                        String style, List<Worker> workers, boolean built, boolean upgrading) {
    }

    /** {@code racksUnloaded} counts only the {@code racksScanned} positions examined. */
    record BuildingDetail(BuildingInfo info, List<ItemCount> storedItems, int racks, int racksScanned,
                          int racksUnloaded, int racksMissing, RequestPage<RequestInfo> openRequests) {
    }

    enum Phase { OPEN, IN_PROGRESS, DONE }

    /**
     * @param state           MineColonies request state name
     * @param kind            what is requested (class name of the request, e.g. StackList, Tool, Food)
     * @param requester       display name of the requesting building or citizen, null if unknown
     * @param requesterPos    where the requester is, null if unknown
     * @param requesterBuilding building type id when the requester is a building of the colony, else null
     * @param description     short display text of the request
     * @param items           explicit stack or stack alternatives (not registry-wide examples)
     * @param amount          requested amount, 0 when the request has no count
     */
    record RequestInfo(String id, String state, Phase phase, String kind, String requester, Pos requesterPos,
                       String requesterDimension, String requesterBuilding, String description, String tag,
                       List<ItemCount> items, long amount, boolean itemsTruncated) {
    }

    /**
     * @param resources   the claiming builder's whole resource list (covered entries too; the tools filter), null
     *                    when it could not be read (see {@code missingNote}) or the order is not claimed
     * @param missingNote why {@code resources} is null, null otherwise
     */
    record WorkOrderInfo(int id, int priority, String type, String name, Pos location, int currentLevel,
                         int targetLevel, boolean claimed, Pos claimedBy, String builder, String stage,
                         List<ResourceNeed> resources, String missingNote) {
    }

    /** One resource on a builder's list; short by {@code needed - available - inDelivery} when that is above 0. */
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
