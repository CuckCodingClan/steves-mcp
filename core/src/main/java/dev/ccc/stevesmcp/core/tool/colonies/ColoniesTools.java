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
    /** Cap on the lists inside one answer (items of a request, stored items, research ids, settings). */
    static final int MAX_INNER = 100;

    private static final Map<String, Object> COLONY = Schemas.integer(1, Integer.MAX_VALUE,
            "Colony id, from colony_list.");
    private static final Map<String, Object> DIM = Schemas.resourceId(
            "Dimension of the colony. Needed only when the id exists in several dimensions (ids are per dimension).");

    public static final ToolDescriptor COLONY_LIST = new ToolDescriptor("colony_list",
            "Colonies on the server: id, name, dimension, town hall position, owner, citizen count, happiness. "
                    + "Names are player-written and marked untrusted.",
            ToolDescriptor.schema(Schemas.paging(), List.of()), Capability.COLONIES);

    public static final ToolDescriptor COLONY_INFO = new ToolDescriptor("colony_info",
            "Overview of one colony: citizens, max citizens, happiness and its factors, attack and raid state, "
                    + "research in progress, number of buildings, open requests and work orders.",
            ToolDescriptor.schema(Schemas.props("colony", COLONY, "dimension", DIM), List.of("colony")), Capability.COLONIES);

    public static final ToolDescriptor COLONY_CITIZENS = new ToolDescriptor("colony_citizens",
            "Citizens of a colony: name, job, workplace, skill levels, happiness, health (null when the citizen "
                    + "is not loaded), saturation, status, job status, sick. Optional job filter (text in the job id).",
            ToolDescriptor.schema(Schemas.merge(Schemas.props("colony", COLONY, "dimension", DIM,
                    "job", Schemas.string(64, "Only citizens whose job id contains this text, e.g. builder.")),
                    Schemas.paging()), List.of("colony")), Capability.COLONIES);

    public static final ToolDescriptor COLONY_BUILDINGS = new ToolDescriptor("colony_buildings",
            "Buildings of a colony: type, level, max level, position, style, assigned workers, built, upgrading, "
                    + "damaged (null when MineColonies has no such flag). Optional type filter (text in the type id).",
            ToolDescriptor.schema(Schemas.merge(Schemas.props("colony", COLONY, "dimension", DIM,
                    "type", Schemas.string(64, "Only buildings whose type id contains this text, e.g. warehouse.")),
                    Schemas.paging()), List.of("colony")), Capability.COLONIES);

    public static final ToolDescriptor COLONY_BUILDING = new ToolDescriptor("colony_building",
            "One building of a colony by the position of its hut block: workers, settings, items stored in its "
                    + "racks (only loaded racks), open requests of the building.",
            ToolDescriptor.schema(Schemas.props("colony", COLONY, "dimension", DIM,
                    "x", Schemas.integer(-Schemas.COORDINATE_LIMIT, Schemas.COORDINATE_LIMIT, "Hut block X."),
                    "y", Schemas.integer(Schemas.MIN_Y, Schemas.MAX_Y, "Hut block Y."),
                    "z", Schemas.integer(-Schemas.COORDINATE_LIMIT, Schemas.COORDINATE_LIMIT, "Hut block Z.")),
                    List.of("colony", "x", "y", "z")), Capability.COLONIES);

    public static final ToolDescriptor COLONY_REQUESTS = new ToolDescriptor("colony_requests",
            "Requests in the colony's request manager: state, requester (building type and position, or citizen), "
                    + "what is requested, amount and what is missing (the request's stack or description while it "
                    + "is not fulfilled). state: open (default), in_progress, all.",
            ToolDescriptor.schema(Schemas.merge(Schemas.props("colony", COLONY, "dimension", DIM,
                    "state", Schemas.enumOf(List.of("open", "in_progress", "all"),
                            "Which requests. Default open.")), Schemas.paging()), List.of("colony")),
            Capability.COLONIES);

    public static final ToolDescriptor COLONY_WORK_ORDERS = new ToolDescriptor("colony_work_orders",
            "Work orders of a colony (build, upgrade, repair, remove): building, levels, assigned builder, stage "
                    + "and the resources the builder still needs (null with a note if that cannot be read).",
            ToolDescriptor.schema(Schemas.merge(Schemas.props("colony", COLONY, "dimension", DIM), Schemas.paging()),
                    List.of("colony")), Capability.COLONIES);

    public static final ToolDescriptor COLONY_RESEARCH = new ToolDescriptor("colony_research",
            "Finished research (ids, at most " + MAX_INNER + " listed) and running research with progress.",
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
                COLONY_REQUESTS, COLONY_WORK_ORDERS, COLONY_RESEARCH);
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
                default -> throw new IllegalStateException("no handler for tool " + toolName);
            };
        } catch (ColonyNotFoundException e) {
            throw new ToolNotAvailableException(e.getMessage() + "; see colony_list");
        }
    }

    private static ColonyKey colony(ToolArgs args) {
        return new ColonyKey(args.requiredInt("colony", 1, Integer.MAX_VALUE), args.optionalResourceId("dimension", null));
    }

    private Map<String, Object> list(ToolArgs args) {
        Paging paging = args.paging();
        Page<ColonySummary> page = Page.of(reader.colonies(), paging.offset(), paging.limit());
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
        Paging paging = args.paging();
        Page<CitizenInfo> page = reader.citizens(colony, job, paging.offset(), paging.limit());
        List<Map<String, Object>> items = new ArrayList<>();
        for (CitizenInfo c : page.items()) {
            Map<String, Object> m = obj("id", c.id(), "name", clean(c.name()), "female", c.female(),
                    "child", c.child(), "job", c.job());
            m.put("workplace", c.workplace() == null ? null
                    : obj("type", c.workplaceType(), "position", pos(c.workplace())));
            m.put("home", pos(c.home()));
            m.put("skills", c.skills());
            m.put("happiness", round(c.happiness()));
            m.put("health", c.health() == null ? null : round(c.health()));
            m.put("saturation", round(c.saturation()));
            m.put("status", c.status());
            m.put("job_status", c.jobStatus());
            m.put("sick", c.sick());
            m.put("asleep", c.asleep());
            m.put("position", pos(c.position()));
            items.add(m);
        }
        return Answers.page(items, page, true);
    }

    private Map<String, Object> buildings(ToolArgs args) {
        ColonyKey colony = colony(args);
        String type = args.optionalString("type", "", 64).strip().toLowerCase(Locale.ROOT);
        Paging paging = args.paging();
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
                        + "; see colony_buildings"));
        Map<String, Object> out = building(d.info());
        if (d.settings() == null) {
            out.put("settings", null);
        } else {
            Map<String, Object> settings = new LinkedHashMap<>();
            d.settings().entrySet().stream().limit(MAX_INNER)
                    .forEach(e -> settings.put(clean(e.getKey()), clean(e.getValue())));
            out.put("settings", settings);
        }
        out.put("racks", d.racks());
        out.put("racks_not_loaded", d.racksUnloaded());
        out.put("stored_items", stacks(d.storedItems()));
        out.put("stored_items_total_kinds", d.storedItems().size());
        List<Map<String, Object>> open = new ArrayList<>();
        for (RequestInfo r : d.openRequests().stream().limit(MAX_INNER).toList()) {
            open.add(request(r));
        }
        out.put("open_requests", open);
        out.put("open_requests_total", d.openRequests().size());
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
        Paging paging = args.paging();
        List<RequestInfo> all = reader.requests(colony).stream()
                .filter(r -> wanted == null || r.phase() == wanted).toList();
        Page<RequestInfo> page = Page.of(all, paging.offset(), paging.limit());
        List<Map<String, Object>> items = new ArrayList<>();
        for (RequestInfo r : page.items()) {
            items.add(request(r));
        }
        return Answers.page(items, page, true);
    }

    private Map<String, Object> workOrders(ToolArgs args) {
        ColonyKey colony = colony(args);
        Paging paging = args.paging();
        Page<WorkOrderInfo> page = Page.of(reader.workOrders(colony), paging.offset(), paging.limit());
        List<Map<String, Object>> items = new ArrayList<>();
        for (WorkOrderInfo w : page.items()) {
            Map<String, Object> m = obj("id", w.id(), "priority", w.priority(), "type", w.type(),
                    "building", clean(w.name()), "position", pos(w.location()),
                    "current_level", w.currentLevel(), "target_level", w.targetLevel(),
                    "claimed", w.claimed(), "builder_position", pos(w.claimedBy()),
                    "builder", w.builder() == null ? null : clean(w.builder()), "stage", w.stage());
            if (w.missing() == null) {
                m.put("missing", null);
                m.put("missing_note", w.missingNote());
            } else {
                List<Map<String, Object>> missing = new ArrayList<>();
                for (ResourceNeed n : w.missing().stream().limit(MAX_INNER).toList()) {
                    missing.add(obj("item", n.item(), "needed", n.needed(), "available", n.available(),
                            "in_delivery", n.inDelivery(), "availability", n.availability()));
                }
                m.put("missing", missing);
                m.put("missing_total", w.missing().size());
            }
            items.add(m);
        }
        return Answers.page(items, page, true);
    }

    private Map<String, Object> research(ToolArgs args) {
        ResearchStatus s = reader.research(colony(args));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("completed_total", s.completed().size());
        out.put("completed", s.completed().stream().limit(MAX_INNER).toList());
        out.put("completed_truncated", s.completed().size() > MAX_INNER);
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
                "town_hall", pos(c.townHall()), "owner", clean(c.owner()), "citizens", c.citizens(),
                "happiness", round(c.happiness()));
        return m;
    }

    private Map<String, Object> building(BuildingInfo b) {
        List<Map<String, Object>> workers = new ArrayList<>();
        for (Worker w : b.workers()) {
            workers.add(obj("id", w.id(), "name", clean(w.name())));
        }
        Map<String, Object> m = obj("type", b.type(), "schematic", b.schematic(),
                "name", b.name() == null || b.name().isBlank() ? null : clean(b.name()),
                "level", b.level(), "max_level", b.maxLevel(), "position", pos(b.position()),
                "style", clean(b.style()), "workers", workers, "built", b.built(),
                "upgrading", b.upgrading());
        m.put("damaged", b.damaged());
        return m;
    }

    private Map<String, Object> request(RequestInfo r) {
        Map<String, Object> m = obj("id", r.id(), "state", r.state(), "kind", r.kind());
        Map<String, Object> requester = new LinkedHashMap<>();
        requester.put("name", r.requester() == null ? null : clean(r.requester()));
        requester.put("building", r.requesterBuilding());
        requester.put("position", pos(r.requesterPos()));
        m.put("requester", requester);
        m.put("description", text(r.description()));
        m.put("items", stacks(r.items()));
        m.put("amount", r.amount());
        // Not fulfilled yet: the whole request is what is missing (the API reports no delivered amount).
        if (r.phase() == Phase.DONE) {
            m.put("missing", null);
        } else {
            m.put("missing", obj("description", text(r.description()), "items", stacks(r.items()),
                    "amount", r.amount()));
        }
        return m;
    }

    private Map<String, Object> research(ResearchInfo r) {
        return obj("id", r.id(), "branch", r.branch(), "depth", r.depth(), "state", r.state(),
                "progress", r.progress(), "required_time", r.requiredTime());
    }

    private static List<Map<String, Object>> stacks(List<ItemCount> items) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (ItemCount i : items.stream().limit(MAX_INNER).toList()) {
            out.add(Answers.stack(i.item(), i.count()));
        }
        return out;
    }

    private static Map<String, Object> pos(Pos p) {
        return p == null ? null : obj("x", p.x(), "y", p.y(), "z", p.z());
    }

    private static String clean(String s) {
        return s == null ? null : UntrustedText.clean(s, MAX_NAME);
    }

    private static String text(String s) {
        return s == null ? null : UntrustedText.clean(s, MAX_TEXT);
    }

    private static double round(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    private static Map<String, Object> obj(Object... kv) {
        return Schemas.props(kv);
    }
}
