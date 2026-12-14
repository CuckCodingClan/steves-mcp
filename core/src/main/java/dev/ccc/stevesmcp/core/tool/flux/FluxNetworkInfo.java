package dev.ccc.stevesmcp.core.tool.flux;

import dev.ccc.stevesmcp.core.port.Page;
import dev.ccc.stevesmcp.core.port.flux.FluxReader;
import dev.ccc.stevesmcp.core.port.flux.FluxReader.Connection;
import dev.ccc.stevesmcp.core.port.flux.FluxReader.NetworkDetail;
import dev.ccc.stevesmcp.core.port.flux.FluxReader.NetworkSummary;
import dev.ccc.stevesmcp.core.port.flux.FluxReader.PositionLookup;
import dev.ccc.stevesmcp.core.tool.Answers;
import dev.ccc.stevesmcp.core.tool.BlockPosition;
import dev.ccc.stevesmcp.core.tool.Paging;
import dev.ccc.stevesmcp.core.tool.Schemas;
import dev.ccc.stevesmcp.core.tool.ToolArgException;
import dev.ccc.stevesmcp.core.tool.ToolArgs;
import dev.ccc.stevesmcp.core.tool.ToolNotAvailableException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/** {@code flux_network_info}: one network and its paged connections. */
final class FluxNetworkInfo {

    private static final Comparator<Connection> ORDER = Comparator
            .comparingInt((Connection c) -> FluxAnswers.typeOrder(c.type()))
            .thenComparing(c -> c.pos().dimension())
            .thenComparingInt(c -> c.pos().x())
            .thenComparingInt(c -> c.pos().y())
            .thenComparingInt(c -> c.pos().z());

    private FluxNetworkInfo() {
    }

    static Map<String, Object> answer(FluxReader reader, ToolArgs args) {
        String type = args.optionalString("type", null, 16);
        if (type != null && !FluxAnswers.TYPES.contains(type)) {
            throw new ToolArgException("type must be one of " + FluxAnswers.TYPES);
        }
        Paging paging = args.paging();
        int rawId = args.optionalInt("network_id", -1, 0, Integer.MAX_VALUE);
        Integer id = rawId < 0 ? null : rawId;
        String name = args.optionalString("network", null, 64);
        boolean hasPos = has(args, "x") || has(args, "y") || has(args, "z");
        if (!hasPos && args.optionalResourceId("dimension", null) != null) {
            throw new ToolArgException("dimension needs x, y and z");
        }
        int given = (id != null ? 1 : 0) + (name != null ? 1 : 0) + (hasPos ? 1 : 0);
        if (given != 1) {
            throw new ToolArgException("give exactly one of network_id, network or x/y/z of a Flux block; "
                    + "flux_list_networks lists the ids");
        }
        if (name != null) {
            id = byName(reader, name.strip());
        } else if (hasPos) {
            BlockPosition pos = args.position();
            PositionLookup found = reader.networkAt(pos);
            switch (found.status()) {
                case NOT_LOADED -> {
                    return Answers.notLoaded(pos);
                }
                case NOT_FLUX -> throw new ToolNotAvailableException("no Flux Networks block at that position; "
                        + "use flux_list_networks to find networks by name");
                case NOT_CONNECTED -> throw new ToolNotAvailableException(
                        "this Flux block is not connected to any network");
                default -> id = found.networkId();
            }
        }
        int networkId = id;
        NetworkDetail detail = reader.network(networkId, FluxTools.CONNECTION_CAP).orElseThrow(() ->
                new ToolNotAvailableException("no Flux network with id " + networkId + "; see flux_list_networks"));
        List<Connection> rows = new ArrayList<>();
        for (Connection c : detail.connections()) {
            if (type == null || type.equals(c.type())) {
                rows.add(c);
            }
        }
        rows.sort(ORDER);
        Page<Connection> page = Page.of(rows, paging.offset(), paging.limit());
        List<Map<String, Object>> items = new ArrayList<>();
        for (Connection c : page.items()) {
            items.add(FluxAnswers.connection(c));
        }
        Map<String, Object> out = FluxAnswers.summary(detail.summary());
        out.put("unit", "FE");
        out.put("connection_rows", items);
        out.put("total", page.total());
        out.put("offset", page.offset());
        out.put("has_more", page.hasMore());
        if (!detail.connectionsRead()) {
            out.put("truncated", true);
            out.put("truncated_reason", "only the first " + FluxTools.CONNECTION_CAP + " connections were read");
        }
        out.put("untrusted", true);
        return out;
    }

    private static boolean has(ToolArgs args, String key) {
        return args.optionalInt(key, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MAX_VALUE) != Integer.MIN_VALUE;
    }

    private static int byName(FluxReader reader, String name) {
        List<NetworkSummary> hits = new ArrayList<>();
        for (NetworkSummary s : reader.networks()) {
            if (s.name() != null && s.name().strip().equalsIgnoreCase(name)) {
                hits.add(s);
            }
        }
        if (hits.isEmpty()) {
            throw new ToolNotAvailableException("no Flux network with that name; see flux_list_networks");
        }
        if (hits.size() > 1) {
            List<Integer> ids = hits.stream().map(NetworkSummary::id).sorted().limit(20).toList();
            throw new ToolNotAvailableException("several Flux networks have that name; give network_id, one of "
                    + ids);
        }
        return hits.get(0).id();
    }
}
