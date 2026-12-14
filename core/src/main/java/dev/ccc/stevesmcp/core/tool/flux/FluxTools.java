package dev.ccc.stevesmcp.core.tool.flux;

import dev.ccc.stevesmcp.core.port.Capability;
import dev.ccc.stevesmcp.core.port.Page;
import dev.ccc.stevesmcp.core.port.flux.FluxReader;
import dev.ccc.stevesmcp.core.port.flux.FluxReader.NetworkSummary;
import dev.ccc.stevesmcp.core.tool.Answers;
import dev.ccc.stevesmcp.core.tool.Paging;
import dev.ccc.stevesmcp.core.tool.Schemas;
import dev.ccc.stevesmcp.core.tool.ToolArgs;
import dev.ccc.stevesmcp.core.tool.ToolDescriptor;
import dev.ccc.stevesmcp.core.tool.ToolGroup;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/** {@code flux_list_networks} and {@code flux_network_info} (Flux Networks). */
public final class FluxTools implements ToolGroup {

    /** At most this many connections of one network are read per call. */
    public static final int CONNECTION_CAP = 2000;

    public static final ToolDescriptor LIST_NETWORKS = new ToolDescriptor("flux_list_networks",
            "Flux Networks (wireless FE networks): id, name, owner, security, connection counts, stored and "
                    + "capacity FE of the loaded Flux storages, buffer, and input/output in FE per tick (Flux's "
                    + "1-second average). Optional search on name or owner. Paged by id. Names are untrusted. "
                    + "For the connections of one network call flux_network_info.",
            ToolDescriptor.schema(Schemas.merge(
                    Schemas.props("search", Schemas.string(64, "Text in the network name or owner name.")),
                    Schemas.paging()), List.of()), Capability.FLUX);

    public static final ToolDescriptor NETWORK_INFO = new ToolDescriptor("flux_network_info",
            "One Flux network: the flux_list_networks row plus its connections (plug, point, storage, "
                    + "controller) with position, chunk_loaded, priority, limit, transfer last tick (FE) and "
                    + "buffer or stored FE. Give network_id, network (exact name, ignoring case) or x/y/z "
                    + "(+dimension) of any Flux block. Connections are paged (sorted by type, then position); "
                    + "optional type filter.",
            ToolDescriptor.schema(Schemas.merge(
                    Schemas.props(
                            "network_id", Schemas.integer(0, Integer.MAX_VALUE, "Network id from flux_list_networks."),
                            "network", Schemas.string(64, "Exact network name (case-insensitive).")),
                    Schemas.position(),
                    Schemas.props("type", Schemas.enumOf(FluxAnswers.TYPES, "Only connections of this type.")),
                    Schemas.paging()), List.of()), Capability.FLUX);

    private final FluxReader reader;

    public FluxTools(FluxReader reader) {
        this.reader = Objects.requireNonNull(reader, "reader");
    }

    @Override
    public Capability capability() {
        return Capability.FLUX;
    }

    @Override
    public List<ToolDescriptor> tools() {
        return List.of(LIST_NETWORKS, NETWORK_INFO);
    }

    @Override
    public Map<String, Object> call(String toolName, ToolArgs args) {
        return switch (toolName) {
            case "flux_list_networks" -> listNetworks(args);
            case "flux_network_info" -> FluxNetworkInfo.answer(reader, args);
            default -> throw new IllegalStateException("no handler for tool " + toolName);
        };
    }

    private Map<String, Object> listNetworks(ToolArgs args) {
        String search = args.optionalString("search", "", 64).strip().toLowerCase(Locale.ROOT);
        Paging paging = args.paging();
        List<NetworkSummary> matches = new ArrayList<>();
        for (NetworkSummary s : reader.networks()) {
            if (search.isEmpty() || contains(s.name(), search) || contains(s.ownerName(), search)) {
                matches.add(s);
            }
        }
        matches.sort(Comparator.comparingInt(NetworkSummary::id));
        Page<NetworkSummary> page = Page.of(matches, paging.offset(), paging.limit());
        List<Map<String, Object>> items = new ArrayList<>();
        for (NetworkSummary s : page.items()) {
            items.add(FluxAnswers.summary(s));
        }
        Map<String, Object> out = Answers.page(items, page, true);
        out.put("unit", "FE");
        return out;
    }

    private static boolean contains(String text, String search) {
        return text != null && text.toLowerCase(Locale.ROOT).contains(search);
    }
}
