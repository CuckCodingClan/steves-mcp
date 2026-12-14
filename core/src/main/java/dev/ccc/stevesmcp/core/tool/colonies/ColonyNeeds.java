package dev.ccc.stevesmcp.core.tool.colonies;

import static dev.ccc.stevesmcp.core.tool.colonies.ColoniesTools.clean;
import static dev.ccc.stevesmcp.core.tool.colonies.ColoniesTools.obj;

import dev.ccc.stevesmcp.core.port.Capability;
import dev.ccc.stevesmcp.core.port.Page;
import dev.ccc.stevesmcp.core.port.colonies.ColonyReader;
import dev.ccc.stevesmcp.core.port.colonies.ColonyReader.*;
import dev.ccc.stevesmcp.core.tool.Schemas;
import dev.ccc.stevesmcp.core.tool.ToolArgException;
import dev.ccc.stevesmcp.core.tool.ToolArgs;
import dev.ccc.stevesmcp.core.tool.ToolDescriptor;
import dev.ccc.stevesmcp.core.tool.ToolNotAvailableException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;

/**
 * {@code colony_needs}: one answer to "what does my colony need?", built only from the other colony reads. Rows come
 * in importance order: builder shortfalls (they block construction), then open requests by item, then citizen
 * problems. Each section is capped and says when it was cut.
 */
final class ColonyNeeds {

    static final int MAX_BUILDER_ITEMS = 20;
    static final int MAX_REQUEST_ITEMS = 20;
    static final int MAX_WORK_ORDERS = 50;
    private static final int MAX_ORDER_IDS = 5;
    private static final List<CitizenStatus> PROBLEMS = List.of(CitizenStatus.SICK, CitizenStatus.HUNGRY,
            CitizenStatus.HOMELESS, CitizenStatus.IDLE, CitizenStatus.UNEMPLOYED);

    static final ToolDescriptor COLONY_NEEDS = new ToolDescriptor("colony_needs",
            "What a colony needs, most important first: items its builders are short of (blocking construction), "
                    + "open requests summed by item, then counts of sick, hungry, homeless, idle and unemployed "
                    + "citizens. Give colony (id), owner (player name) or player (online, standing in the colony). "
                    + "Details: colony_work_orders, colony_requests, colony_citizens with status_filter.",
            ToolDescriptor.schema(Schemas.props(
                    "colony", Schemas.integer(1, Integer.MAX_VALUE, "Colony id, from colony_list."),
                    "dimension", Schemas.resourceId("Dimension of the colony; only with colony, when the id is ambiguous."),
                    "owner", Schemas.string(16, "Owner's player name (exact, case-insensitive); must own one colony."),
                    "player", Schemas.string(16, "Online player name; the colony whose land the player stands in.")),
                    List.of()), Capability.COLONIES);

    private final ColonyReader reader;

    ColonyNeeds(ColonyReader reader) {
        this.reader = reader;
    }

    Map<String, Object> call(ToolArgs args) {
        ColonyKey key = resolve(args);
        ColonySummary s = reader.summary(key);
        Map<String, Object> out = obj("id", s.id(), "name", clean(s.name()), "dimension", s.dimension(),
                "owner", clean(s.owner()));
        key = new ColonyKey(s.id(), s.dimension());
        List<String> cuts = new ArrayList<>();
        List<Map<String, Object>> needs = new ArrayList<>();
        TreeSet<String> builderItems = builder(key, needs, out, cuts);
        requests(key, builderItems, needs, out, cuts);
        for (CitizenStatus p : PROBLEMS) {
            int n = reader.citizens(key, "", p, false, 0, 1).total();
            if (n > 0) {
                String name = p.name().toLowerCase(Locale.ROOT);
                needs.add(obj("type", "citizens", "problem", name, "count", n,
                        "next", "colony_citizens status_filter=" + name));
            }
        }
        out.put("needs", needs);
        if (!cuts.isEmpty()) {
            out.put("truncated", true);
            out.put("truncated_reason", String.join(",", cuts));
        }
        out.put("untrusted", true);
        return out;
    }

    private TreeSet<String> builder(ColonyKey key, List<Map<String, Object>> needs, Map<String, Object> out,
                                    List<String> cuts) {
        Page<WorkOrderInfo> orders = reader.workOrders(key, 0, MAX_WORK_ORDERS);
        if (orders.hasMore()) {
            cuts.add("work_order_limit");
        }
        Map<String, Long> shortBy = new LinkedHashMap<>();
        Map<String, TreeSet<Integer>> orderIds = new LinkedHashMap<>();
        TreeSet<String> builders = new TreeSet<>();
        int unread = 0;
        for (WorkOrderInfo w : orders.items()) {
            if (w.resources() == null) {
                unread += w.claimed() ? 1 : 0;
                continue;
            }
            // The resource list belongs to the builder's hut (its current build), not to the order: count each
            // hut once, under the first (highest-priority) order it claimed.
            if (w.claimedBy() != null && !builders.add(w.claimedBy().toString())) {
                continue;
            }
            for (ResourceNeed n : ColoniesTools.sortedByShortfall(w.resources(), false)) {
                shortBy.merge(n.item(), ColoniesTools.shortfall(n), Long::sum);
                orderIds.computeIfAbsent(n.item(), k -> new TreeSet<>()).add(w.id());
            }
        }
        List<Map.Entry<String, Long>> sorted = shortBy.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed()
                        .thenComparing(Map.Entry.<String, Long>comparingByKey()))
                .toList();
        for (var e : sorted.stream().limit(MAX_BUILDER_ITEMS).toList()) {
            needs.add(obj("type", "builder_resource", "item", e.getKey(), "kind", "item", "count", e.getValue(),
                    "work_orders", orderIds.get(e.getKey()).stream().limit(MAX_ORDER_IDS).toList()));
        }
        out.put("builder_items_total", sorted.size());
        out.put("work_orders", orders.total());
        out.put("work_orders_unreadable", unread);
        if (sorted.size() > MAX_BUILDER_ITEMS) {
            cuts.add("builder_item_limit");
        }
        return new TreeSet<>(shortBy.keySet());
    }

    private void requests(ColonyKey key, TreeSet<String> builderItems, List<Map<String, Object>> needs,
                          Map<String, Object> out, List<String> cuts) {
        RequestPage<ItemCount> grouped = reader.requestedItems(key, Phase.OPEN, 0, MAX_REQUEST_ITEMS);
        for (ItemCount i : grouped.page().items()) {
            Map<String, Object> row = obj("type", "request", "item", i.item(), "kind", "item", "count", i.count());
            if (builderItems.contains(i.item())) {
                row.put("also_builder_resource", true);
            }
            needs.add(row);
        }
        out.put("requested_items_total", grouped.page().total());
        out.put("ungrouped_requests", grouped.ungroupedRequests());
        if (grouped.page().hasMore()) {
            cuts.add("request_item_limit");
        }
        if (grouped.truncatedReason() != null) {
            cuts.add(grouped.truncatedReason());
        }
    }

    private ColonyKey resolve(ToolArgs args) {
        int raw = args.optionalInt("colony", 0, 1, Integer.MAX_VALUE);
        Integer id = raw == 0 ? null : raw;
        String owner = args.optionalString("owner", null, 16);
        String player = args.optionalString("player", null, 16);
        int given = (id != null ? 1 : 0) + (owner != null ? 1 : 0) + (player != null ? 1 : 0);
        if (given != 1) {
            throw new ToolArgException("give exactly one of colony, owner or player");
        }
        String dimension = args.optionalResourceId("dimension", null);
        if (dimension != null && id == null) {
            throw new ToolArgException("dimension only goes with colony");
        }
        if (id != null) {
            return new ColonyKey(id, dimension);
        }
        String name = owner != null ? owner : player;
        if (!name.matches("[A-Za-z0-9_]{1,16}")) {
            throw new ToolArgException((owner != null ? "owner" : "player") + " must be a Minecraft player name");
        }
        return owner != null ? byOwner(owner) : byPlayer(player);
    }

    private ColonyKey byOwner(String owner) {
        Page<ColonySummary> owned = reader.colonies(owner, 0, MAX_ORDER_IDS);
        if (owned.total() == 0) {
            throw new ToolNotAvailableException("no colony is owned by " + owner + "; call colony_list for owners");
        }
        if (owned.total() > 1) {
            StringBuilder ids = new StringBuilder();
            for (ColonySummary c : owned.items()) {
                ids.append(ids.isEmpty() ? "" : ", ").append(c.id()).append(" (").append(c.dimension()).append(')');
            }
            throw new ToolNotAvailableException(owner + " owns " + owned.total() + " colonies (" + ids
                    + "); pass colony and dimension instead");
        }
        ColonySummary c = owned.items().getFirst();
        return new ColonyKey(c.id(), c.dimension());
    }

    private ColonyKey byPlayer(String player) {
        PlayerColony found = reader.colonyOfPlayer(player);
        if (!found.online()) {
            throw new ToolNotAvailableException(player + " is not online; use owner or colony (see colony_list)");
        }
        if (found.colony() == null) {
            throw new ToolNotAvailableException(player + " is not standing in a colony; use owner or colony "
                    + "(see colony_list)");
        }
        return found.colony();
    }
}
