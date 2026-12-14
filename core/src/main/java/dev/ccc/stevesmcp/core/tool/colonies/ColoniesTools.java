package dev.ccc.stevesmcp.core.tool.colonies;

import dev.ccc.stevesmcp.core.port.Capability;
import dev.ccc.stevesmcp.core.port.Page;
import dev.ccc.stevesmcp.core.port.colonies.ColonyNotFoundException;
import dev.ccc.stevesmcp.core.port.colonies.ColonyReader;
import dev.ccc.stevesmcp.core.port.colonies.ColonyReader.*;
import dev.ccc.stevesmcp.core.text.UntrustedText;
import dev.ccc.stevesmcp.core.tool.Answers;
import dev.ccc.stevesmcp.core.tool.Paging;
import dev.ccc.stevesmcp.core.tool.Schemas;
import dev.ccc.stevesmcp.core.tool.ToolArgs;
import dev.ccc.stevesmcp.core.tool.ToolDescriptor;
import dev.ccc.stevesmcp.core.tool.ToolGroup;
import dev.ccc.stevesmcp.core.tool.ToolNotAvailableException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * The MineColonies tools. Read-only. Colony, citizen, building and requester names are written by players, so
 * every answer that carries one is cleaned and marked {@code untrusted: true}.
 */
public final class ColoniesTools implements ToolGroup {

    static final int MAX_NAME = 100;
    static final int MAX_TEXT = 200;
    private static final int MAX_RESEARCH = 100;
    private static final int MAX_STORED_ITEMS = 30;
    private static final int MAX_MISSING = 20;
    private static final int DEFAULT_LIMIT = 25;

    static final List<String> STATUS_NAMES = List.of("idle", "sick", "hungry", "homeless", "unemployed");

    private static final Map<String, Object> COLONY = Schemas.integer(1, Integer.MAX_VALUE,
            "Colony id, from colony_list.");
    private static final Map<String, Object> DIM = Schemas.resourceId(
            "Dimension of the colony. Needed only when the id exists in several dimensions (ids are per dimension).");

    public static final ToolDescriptor COLONY_LIST = new ToolDescriptor("colony_list",
            "Find MineColonies colonies: id, dimension, town hall, owner, citizen count and happiness (0–10). "
                    + "Call first for the colony id; filter by exact player name with owner. Next: colony_info.",
            ToolDescriptor.schema(Schemas.merge(Schemas.props("owner", Schemas.string(16,
                    "Player name of the owner (exact, case-insensitive).")), pageSchema(DEFAULT_LIMIT)), List.of()),
            Capability.COLONIES);

    public static final ToolDescriptor COLONY_INFO = new ToolDescriptor("colony_info",
            "Colony overview (id from colony_list): citizens/max, happiness factors, attack/raid state, research, "
                    + "and counts of buildings, open requests and work orders. Next: colony_requests for needs, "
                    + "colony_work_orders for construction, or colony_citizens for idle or sick workers.",
            ToolDescriptor.schema(Schemas.props("colony", COLONY, "dimension", DIM), List.of("colony")), Capability.COLONIES);

    public static final ToolDescriptor COLONY_CITIZENS = new ToolDescriptor("colony_citizens",
            "Paged citizens: name, job, job_status (IDLE, WORKING, STUCK), happiness (0–10), status, sickness "
                    + "and workplace type. Filter by job id text (e.g. builder) and status_filter (idle, sick, hungry, "
                    + "homeless, unemployed). detail: true adds skills, health (null if unloaded), saturation and "
                    + "positions. Get the colony id from colony_list; colony_needs counts these problems at once.",
            ToolDescriptor.schema(Schemas.merge(Schemas.props("colony", COLONY, "dimension", DIM,
                    "job", Schemas.string(64, "Only citizens whose job id contains this text, e.g. builder."),
                    "status_filter", Schemas.enumOf(STATUS_NAMES, "Only citizens with this problem: idle (has a job, "
                            + "not working), sick, hungry (saturation below 6), homeless, unemployed (adults)."),
                    "detail", Schemas.bool("Include skills, health, saturation and position details; default false.")),
                    pageSchema(DEFAULT_LIMIT)), List.of("colony")), Capability.COLONIES);

    public static final ToolDescriptor COLONY_BUILDINGS = new ToolDescriptor("colony_buildings",
            "Paged buildings: type, current/max level, hut position, workers, built and upgrading. "
                    + "Filter by building type id text (e.g. warehouse). Use the hut x/y/z with colony_building.",
            ToolDescriptor.schema(Schemas.merge(Schemas.props("colony", COLONY, "dimension", DIM,
                    "type", Schemas.string(64, "Only buildings whose type id contains this text, e.g. warehouse.")),
                    pageSchema(DEFAULT_LIMIT)), List.of("colony")), Capability.COLONIES);

    public static final ToolDescriptor COLONY_BUILDING = new ToolDescriptor("colony_building",
            "One building at hut x/y/z from colony_buildings: workers, stored items (counts from loaded racks "
                    + "only) and open requests. Use colony_requests for the full request list.",
            ToolDescriptor.schema(Schemas.props("colony", COLONY, "dimension", DIM,
                    "x", Schemas.integer(-Schemas.COORDINATE_LIMIT, Schemas.COORDINATE_LIMIT, "Hut block X."),
                    "y", Schemas.integer(Schemas.MIN_Y, Schemas.MAX_Y, "Hut block Y."),
                    "z", Schemas.integer(-Schemas.COORDINATE_LIMIT, Schemas.COORDINATE_LIMIT, "Hut block Z.")),
                    List.of("colony", "x", "y", "z")), Capability.COLONIES);

    public static final ToolDescriptor COLONY_REQUESTS = new ToolDescriptor("colony_requests",
            "What the colony is waiting for: requester, requested stacks (item id and count), tag or description. "
                    + "state: open (default), in_progress or all. group_by: item sums matching nonterminal requests "
                    + "that name one item id. Builder materials: colony_work_orders.",
            ToolDescriptor.schema(Schemas.merge(Schemas.props("colony", COLONY, "dimension", DIM,
                    "state", Schemas.enumOf(List.of("open", "in_progress", "all"), "Request state filter; default open."),
                    "group_by", Schemas.enumOf(List.of("none", "item"), "Return request rows (default) or totals by item.")),
                    pageSchema(DEFAULT_LIMIT)), List.of("colony")), Capability.COLONIES);

    public static final ToolDescriptor COLONY_WORK_ORDERS = new ToolDescriptor("colony_work_orders",
            "Construction jobs: building, current/target level, assigned builder, stage and the items still short, "
                    + "biggest shortfall first (count short, needed, available, in delivery). all_items: true lists "
                    + "covered items too. missing is null with a note when unavailable. Whole-colony needs: colony_needs.",
            ToolDescriptor.schema(Schemas.merge(Schemas.props("colony", COLONY, "dimension", DIM,
                    "all_items", Schemas.bool("List every item of the builder's list, not only short ones; default false.")),
                    pageSchema(10)), List.of("colony")), Capability.COLONIES);

    public static final ToolDescriptor COLONY_RESEARCH = new ToolDescriptor("colony_research",
            "Running research with branch and progress versus required_time (MineColonies research steps), "
                    + "plus finished research ids (first 100 and total). Get the colony id from colony_list.",
            ToolDescriptor.schema(Schemas.props("colony", COLONY, "dimension", DIM), List.of("colony")), Capability.COLONIES);

    private final ColonyReader reader;

    public ColoniesTools(ColonyReader reader) {
        this.reader = Objects.requireNonNull(reader, "reader");
    }

    @Override
    public Capability capability() {
        return Capability.COLONIES;
    }

    @Override
    public List<ToolDescriptor> tools() {
        return List.of(COLONY_LIST, COLONY_INFO, COLONY_CITIZENS, COLONY_BUILDINGS, COLONY_BUILDING,
                COLONY_REQUESTS, COLONY_WORK_ORDERS, COLONY_RESEARCH, ColonyNeeds.COLONY_NEEDS);
    }

    @Override
    public Map<String, Object> call(String toolName, ToolArgs args) {
        try {
            return switch (toolName) {
                case "colony_list" -> list(args);
                case "colony_info" -> info(args);
                case "colony_citizens" -> citizens(args);
                case "colony_buildings" -> buildings(args);
                case "colony_building" -> building(args);
                case "colony_requests" -> requests(args);
                case "colony_work_orders" -> workOrders(args);
                case "colony_research" -> research(args);
                case "colony_needs" -> new ColonyNeeds(reader).call(args);
                default -> throw new IllegalStateException("no handler for tool " + toolName);
            };
        } catch (ColonyNotFoundException e) {
            throw new ToolNotAvailableException(e.getMessage() + "; call colony_list for valid colony ids and dimensions");
        }
    }

    private static ColonyKey colony(ToolArgs args) {
        return new ColonyKey(args.requiredInt("colony", 1, Integer.MAX_VALUE), args.optionalResourceId("dimension", null));
    }

    private static Map<String, Object> pageSchema(int defaultLimit) {
        return Schemas.props("offset", Schemas.integer(0, Integer.MAX_VALUE, "Zero-based row offset; default 0."),
                "limit", Schemas.integer(1, Paging.MAX_LIMIT, "Maximum rows to return; default " + defaultLimit + "."));
    }

    private static Paging paging(ToolArgs args, int defaultLimit) {
        return new Paging(args.optionalInt("offset", 0, 0, Integer.MAX_VALUE),
                args.optionalInt("limit", defaultLimit, 1, Paging.MAX_LIMIT));
    }

    private Map<String, Object> list(ToolArgs args) {
        String owner = args.optionalString("owner", null, 16);
        if (owner != null && !owner.matches("[A-Za-z0-9_]{1,16}")) {
            throw new dev.ccc.stevesmcp.core.tool.ToolArgException("owner must be a Minecraft player name");
        }
        Paging paging = paging(args, DEFAULT_LIMIT);
        Page<ColonySummary> page = reader.colonies(owner, paging.offset(), paging.limit());
        List<Map<String, Object>> items = new ArrayList<>();
        for (ColonySummary c : page.items()) {
            items.add(summary(c));
        }
        return Answers.page(items, page, true);
    }

    private Map<String, Object> info(ToolArgs args) {
        ColonyOverview o = reader.overview(colony(args));
        Map<String, Object> out = summary(o.summary());
        out.put("max_citizens", o.maxCitizens());
        out.put("style", clean(o.stylePack()));
        out.put("active", o.active());
        out.put("under_attack", o.underAttack());
        out.put("raided", o.raided());
        out.put("day", o.day());
        List<Map<String, Object>> factors = new ArrayList<>();
        for (HappinessFactor f : o.happinessFactors()) {
            factors.add(obj("name", clean(f.name()), "citizens", f.citizens()));
        }
        out.put("happiness_factors", factors);
        out.put("buildings", o.buildings());
        out.put("open_requests", o.openRequests());
        truncated(out, o.requestTruncatedReason());
        out.put("work_orders", o.workOrders());
        List<Map<String, Object>> research = new ArrayList<>();
        for (ResearchInfo r : o.researchInProgress()) {
            research.add(research(r));
        }
        out.put("research_in_progress", research);
        out.put("untrusted", true);
        return out;
    }

    private Map<String, Object> citizens(ToolArgs args) {
        ColonyKey colony = colony(args);
        String job = args.optionalString("job", "", 64).strip().toLowerCase(Locale.ROOT);
        String statusName = args.optionalString("status_filter", null, 16);
        CitizenStatus status = null;
        if (statusName != null) {
            if (!STATUS_NAMES.contains(statusName)) {
                throw new dev.ccc.stevesmcp.core.tool.ToolArgException(
                        "status_filter must be one of " + String.join(", ", STATUS_NAMES));
            }
            status = CitizenStatus.valueOf(statusName.toUpperCase(Locale.ROOT));
        }
        boolean detail = args.optionalBoolean("detail", false);
        Paging paging = paging(args, DEFAULT_LIMIT);
        Page<CitizenInfo> page = reader.citizens(colony, job, status, detail, paging.offset(), paging.limit());
        List<Map<String, Object>> items = new ArrayList<>();
        for (CitizenInfo c : page.items()) {
            Map<String, Object> m = obj("id", c.id(), "name", clean(c.name()), "job", c.job(),
                    "happiness", round(c.happiness()), "status", c.status(), "job_status", c.jobStatus(), "sick", c.sick());
            Map<String, Object> workplace = c.workplaceType() == null ? null : obj("type", c.workplaceType());
            m.put("workplace", workplace);
            if (detail) {
                if (workplace != null) {
                    coordinates(workplace, c.workplace());
                }
                m.put("female", c.female());
                m.put("child", c.child());
                m.put("home", pos(c.home()));
                m.put("skills", c.skills());
                m.put("health", c.health() == null ? null : round(c.health()));
                m.put("saturation", round(c.saturation()));
                m.put("asleep", c.asleep());
                coordinates(m, c.position());
            }
            items.add(m);
        }
        return Answers.page(items, page, true);
    }

    private Map<String, Object> buildings(ToolArgs args) {
        ColonyKey colony = colony(args);
        String type = args.optionalString("type", "", 64).strip().toLowerCase(Locale.ROOT);
        Paging paging = paging(args, DEFAULT_LIMIT);
        Page<BuildingInfo> page = reader.buildings(colony, type, paging.offset(), paging.limit());
        List<Map<String, Object>> items = new ArrayList<>();
        for (BuildingInfo b : page.items()) {
            items.add(building(b));
        }
        return Answers.page(items, page, true);
    }

    private Map<String, Object> building(ToolArgs args) {
        ColonyKey colony = colony(args);
        int x = args.requiredInt("x", -Schemas.COORDINATE_LIMIT, Schemas.COORDINATE_LIMIT);
        int y = args.requiredInt("y", Schemas.MIN_Y, Schemas.MAX_Y);
        int z = args.requiredInt("z", -Schemas.COORDINATE_LIMIT, Schemas.COORDINATE_LIMIT);
        BuildingDetail d = reader.building(colony, x, y, z).orElseThrow(() -> new ToolNotAvailableException(
                "colony " + colony.id() + " has no building with its hut at " + x + " " + y + " " + z
                        + "; call colony_buildings for hut coordinates"));
        Map<String, Object> out = building(d.info());
        out.put("racks", d.racks());
        out.put("racks_scanned", d.racksScanned());
        out.put("racks_not_loaded", d.racksUnloaded());
        out.put("racks_missing", d.racksMissing());
        out.put("stored_items", stacks(d.storedItems(), MAX_STORED_ITEMS));
        out.put("stored_items_total_kinds", d.storedItems().size());
        var open = d.openRequests();
        out.put("open_requests", open.page().items().stream().map(this::request).toList());
        out.put("open_requests_total", open.page().total());
        out.put("open_requests_has_more", open.page().hasMore());
        List<String> cuts = new ArrayList<>();
        if (d.racksScanned() < d.racks()) {
            cuts.add("rack_scan_limit");
        }
        if (d.storedItems().size() > MAX_STORED_ITEMS) {
            cuts.add("stored_item_limit");
        }
        if (open.truncatedReason() != null) {
            cuts.add(open.truncatedReason());
        }
        if (!cuts.isEmpty()) {
            truncated(out, String.join(",", cuts));
        }
        out.put("untrusted", true);
        return out;
    }

    private Map<String, Object> requests(ToolArgs args) {
        ColonyKey colony = colony(args);
        String state = args.optionalString("state", "open", 16);
        Phase wanted = switch (state) {
            case "open" -> Phase.OPEN;
            case "in_progress" -> Phase.IN_PROGRESS;
            case "all" -> null;
            default -> throw new dev.ccc.stevesmcp.core.tool.ToolArgException(
                    "state must be open, in_progress or all");
        };
        Paging paging = paging(args, DEFAULT_LIMIT);
        String group = args.optionalString("group_by", "none", 4);
        if (group.equals("item")) {
            var grouped = reader.requestedItems(colony, wanted, paging.offset(), paging.limit());
            Map<String, Object> out = Answers.page(stacks(grouped.page().items(), paging.limit()), grouped.page(), false);
            out.put("ungrouped_requests", grouped.ungroupedRequests());
            truncated(out, grouped.truncatedReason());
            return out;
        }
        if (!group.equals("none")) {
            throw new dev.ccc.stevesmcp.core.tool.ToolArgException("group_by must be none or item");
        }
        var result = reader.requests(colony, wanted, paging.offset(), paging.limit());
        Map<String, Object> out = Answers.page(result.page().items().stream().map(this::request).toList(), result.page(), true);
        truncated(out, result.truncatedReason());
        return out;
    }

    private Map<String, Object> workOrders(ToolArgs args) {
        ColonyKey colony = colony(args);
        boolean allItems = args.optionalBoolean("all_items", false);
        Paging paging = paging(args, 10);
        Page<WorkOrderInfo> page = reader.workOrders(colony, paging.offset(), paging.limit());
        List<Map<String, Object>> items = new ArrayList<>();
        for (WorkOrderInfo w : page.items()) {
            Map<String, Object> m = obj("id", w.id(), "priority", w.priority(), "type", w.type(),
                    "building", clean(w.name()), "current_level", w.currentLevel(), "target_level", w.targetLevel(),
                    "claimed", w.claimed(), "builder_position", pos(w.claimedBy()),
                    "builder", clean(w.builder()), "stage", w.stage());
            coordinates(m, w.location());
            if (w.resources() == null) {
                m.put("missing", null);
                m.put("missing_note", w.missingNote());
            } else {
                List<ResourceNeed> shortfalls = sortedByShortfall(w.resources(), allItems);
                List<Map<String, Object>> missing = new ArrayList<>();
                for (ResourceNeed n : shortfalls.stream().limit(MAX_MISSING).toList()) {
                    missing.add(obj("item", n.item(), "kind", "item", "count", Math.max(0, shortfall(n)),
                            "needed", n.needed(), "available", n.available(), "in_delivery", n.inDelivery(),
                            "availability", n.availability()));
                }
                m.put("missing", missing);
                m.put("missing_total", shortfalls.size());
                if (shortfalls.size() > MAX_MISSING) {
                    truncated(m, "missing_resource_limit");
                }
            }
            items.add(m);
        }
        return Answers.page(items, page, true);
    }

    static long shortfall(ResourceNeed n) {
        return (long) n.needed() - n.available() - n.inDelivery();
    }

    /** Short items (or all with {@code all}), biggest shortfall first, then by item id; a stable order. */
    static List<ResourceNeed> sortedByShortfall(List<ResourceNeed> resources, boolean all) {
        return resources.stream().filter(n -> all || shortfall(n) > 0)
                .sorted(java.util.Comparator.comparingLong(ColoniesTools::shortfall).reversed()
                        .thenComparing(ResourceNeed::item).thenComparingInt(ResourceNeed::needed)
                        .thenComparingInt(ResourceNeed::available).thenComparingInt(ResourceNeed::inDelivery)
                        .thenComparing(ResourceNeed::availability)).toList();
    }

    private Map<String, Object> research(ToolArgs args) {
        ResearchStatus s = reader.research(colony(args));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("completed_total", s.completed().size());
        out.put("completed", s.completed().stream().sorted().limit(MAX_RESEARCH).toList());
        out.put("completed_truncated", s.completed().size() > MAX_RESEARCH);
        if (s.completed().size() > MAX_RESEARCH) {
            truncated(out, "completed_research_limit");
        }
        List<Map<String, Object>> running = new ArrayList<>();
        for (ResearchInfo r : s.running()) {
            running.add(research(r));
        }
        out.put("in_progress", running);
        // Research ids come from data packs, not from players.
        out.put("untrusted", false);
        return out;
    }

    // ---- mapping helpers

    private Map<String, Object> summary(ColonySummary c) {
        Map<String, Object> m = obj("id", c.id(), "name", clean(c.name()), "dimension", c.dimension(),
                "owner", clean(c.owner()), "citizens", c.citizens(), "happiness", round(c.happiness()));
        coordinates(m, c.townHall());
        return m;
    }

    private Map<String, Object> building(BuildingInfo b) {
        List<Map<String, Object>> workers = new ArrayList<>();
        for (Worker w : b.workers()) {
            workers.add(obj("id", w.id(), "name", clean(w.name())));
        }
        Map<String, Object> m = obj("type", b.type(), "schematic", b.schematic(),
                "name", b.name() == null || b.name().isBlank() ? null : clean(b.name()),
                "level", b.level(), "max_level", b.maxLevel(), "style", clean(b.style()),
                "workers", workers, "built", b.built(), "upgrading", b.upgrading());
        coordinates(m, b.position());
        return m;
    }

    private Map<String, Object> request(RequestInfo r) {
        Map<String, Object> m = obj("id", r.id(), "state", r.state(), "kind", r.kind());
        Map<String, Object> requester = obj("name", clean(r.requester()), "building", r.requesterBuilding());
        coordinates(requester, r.requesterPos());
        if (r.requesterDimension() != null) {
            requester.put("dimension", r.requesterDimension());
        }
        m.put("requester", requester);
        m.put("description", text(r.description()));
        if (r.tag() != null) {
            m.put("tag", r.tag());
        }
        m.put("items", stacks(r.items(), ColonyReader.MAX_REQUEST_STACKS));
        m.put("amount", r.amount());
        if (r.itemsTruncated() || r.items().size() > ColonyReader.MAX_REQUEST_STACKS) {
            truncated(m, "request_stack_limit");
        }
        return m;
    }

    private Map<String, Object> research(ResearchInfo r) {
        return obj("id", r.id(), "branch", r.branch(), "depth", r.depth(), "state", r.state(),
                "progress", r.progress(), "required_time", r.requiredTime());
    }

    private static List<Map<String, Object>> stacks(List<ItemCount> items, int limit) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (ItemCount i : items.stream().limit(limit).toList()) {
            Map<String, Object> row = obj("item", i.item(), "count", i.count(), "kind", "item");
            if (i.name() != null) {
                row.put("name", clean(i.name()));
            }
            out.add(row);
        }
        return out;
    }

    private static void truncated(Map<String, Object> row, String reason) {
        if (reason != null) {
            row.put("truncated", true);
            row.put("truncated_reason", reason);
        }
    }

    private static void coordinates(Map<String, Object> row, Pos p) {
        if (p != null) {
            row.put("x", p.x());
            row.put("y", p.y());
            row.put("z", p.z());
        }
    }

    private static Map<String, Object> pos(Pos p) {
        return p == null ? null : obj("x", p.x(), "y", p.y(), "z", p.z());
    }

    static String clean(String s) {
        return s == null ? null : UntrustedText.clean(s, MAX_NAME);
    }

    private static String text(String s) {
        return s == null ? null : UntrustedText.clean(s, MAX_TEXT);
    }

    private static double round(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    static Map<String, Object> obj(Object... kv) {
        return Schemas.props(kv);
    }
}
