package dev.ccc.stevesmcp.core.tool.flux;

import dev.ccc.stevesmcp.core.port.flux.FluxReader.Connection;
import dev.ccc.stevesmcp.core.port.flux.FluxReader.NetworkSummary;
import dev.ccc.stevesmcp.core.text.UntrustedText;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** JSON shapes of the Flux tools. */
final class FluxAnswers {

    /** Connection types, in the order connections are sorted. */
    static final List<String> TYPES = List.of("plug", "point", "storage", "controller");

    private FluxAnswers() {
    }

    static Map<String, Object> summary(NetworkSummary s) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", s.id());
        out.put("name", UntrustedText.clean(s.name(), 32));
        out.put("color", String.format(Locale.ROOT, "#%06X", s.color() & 0xFFFFFF));
        Map<String, Object> owner = new LinkedHashMap<>();
        owner.put("id", s.ownerId());
        owner.put("name", s.ownerName() == null ? null : UntrustedText.clean(s.ownerName(), 32));
        out.put("owner", owner);
        out.put("security", s.security());
        out.put("member_count", s.memberCount());
        out.put("connections", s.connections());
        out.put("loaded_connections", s.loadedConnections());
        Map<String, Object> byType = new LinkedHashMap<>();
        byType.put("plug", s.plugs());
        byType.put("point", s.points());
        byType.put("storage", s.storages());
        byType.put("controller", s.controllers());
        out.put("loaded_by_type", byType);
        out.put("stored_fe", s.storedFe());
        out.put("capacity_fe", s.capacityFe());
        out.put("buffer_fe", s.bufferFe());
        out.put("input_fe_per_tick", s.inputFePerTick());
        out.put("output_fe_per_tick", s.outputFePerTick());
        out.put("average_tick_micros", s.averageTickMicros());
        if (!s.countsComplete()) {
            out.put("counts_truncated", true);
        }
        return out;
    }

    static Map<String, Object> connection(Connection c) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("type", c.type());
        out.put("x", c.pos().x());
        out.put("y", c.pos().y());
        out.put("z", c.pos().z());
        out.put("dimension", c.pos().dimension());
        out.put("chunk_x", c.pos().x() >> 4);
        out.put("chunk_z", c.pos().z() >> 4);
        out.put("chunk_loaded", c.chunkLoaded());
        if (c.block() != null) {
            out.put("block", c.block());
        }
        if (!c.customName().isEmpty()) {
            out.put("name", UntrustedText.clean(c.customName(), 32));
        }
        out.put("priority", c.priority());
        out.put("surge", c.surge());
        out.put("limit_fe_per_tick", c.limitDisabled() ? null : c.limit());
        out.put("limit_disabled", c.limitDisabled());
        out.put("transfer_last_tick_fe", c.transferLastTick());
        if ("storage".equals(c.type())) {
            out.put("stored_fe", c.bufferFe());
            out.put("capacity_fe", c.capacityFe());
        } else {
            out.put("buffer_fe", c.bufferFe());
        }
        out.put("forced_loading", c.forcedLoading());
        return out;
    }

    static int typeOrder(String type) {
        int i = TYPES.indexOf(type);
        return i < 0 ? TYPES.size() : i;
    }
}
