package dev.ccc.stevesmcp.core.tool.flux;

import dev.ccc.stevesmcp.core.port.flux.FluxReader;
import dev.ccc.stevesmcp.core.tool.BlockPosition;
import dev.ccc.stevesmcp.core.tool.ToolArgs;
import dev.ccc.stevesmcp.core.tool.ToolDescriptor;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** A Flux reader over fixed data, for the tool tests. */
final class FakeFluxReader implements FluxReader {

    static final BlockPosition PLUG_POS = new BlockPosition("minecraft:overworld", 10, 64, -3);
    static final BlockPosition UNLOADED = new BlockPosition("minecraft:overworld", 9000, 64, 9000);
    static final BlockPosition STONE = new BlockPosition("minecraft:overworld", 0, 64, 0);
    static final BlockPosition LOOSE_PLUG = new BlockPosition("minecraft:overworld", 1, 64, 1);

    final List<NetworkSummary> networks = new ArrayList<>();
    final Map<Integer, List<Connection>> connections = new HashMap<>();
    int lastCap = -1;

    FakeFluxReader() {
        networks.add(summary(30, "Base\u0007 Power", "Alice"));
        networks.add(summary(7, "Mine", "Bob"));
        networks.add(summary(12, "mine", "Carol"));
        List<Connection> base = new ArrayList<>();
        base.add(conn("storage", new BlockPosition("minecraft:overworld", 5, 60, 5), 1_000_000L, 4_000_000L));
        base.add(conn("point", new BlockPosition("minecraft:the_nether", 1, 70, 1), 0, null));
        base.add(conn("plug", PLUG_POS, 200, null));
        base.add(conn("plug", new BlockPosition("minecraft:overworld", 2, 64, 2), 0, null));
        base.add(conn("controller", new BlockPosition("minecraft:overworld", 0, 70, 0), 0, null));
        connections.put(30, base);
        connections.put(7, List.of());
        connections.put(12, List.of());
    }

    static NetworkSummary summary(int id, String name, String owner) {
        return new NetworkSummary(id, name, 0x2A7FFF, "00000000-0000-0000-0000-00000000000" + (id % 10),
                owner, "encrypted", 2, 5, 4, 2, 1, 1, 1, 1_000_000L, 4_000_000L, 800L, 512L, 256L, 17, true);
    }

    static Connection conn(String type, BlockPosition pos, long buffer, Long capacity) {
        boolean loaded = !pos.dimension().equals("minecraft:the_nether");
        return new Connection(type, pos, loaded, loaded ? "fluxnetworks:flux_" + type : null,
                type.equals("plug") ? "Solar\nArray" : "", 5, false, 1000L, type.equals("point"), 128L,
                buffer, capacity, false);
    }

    @Override
    public List<NetworkSummary> networks() {
        return networks;
    }

    @Override
    public Optional<NetworkDetail> network(int id, int cap) {
        lastCap = cap;
        return networks.stream().filter(n -> n.id() == id).findFirst()
                .map(n -> new NetworkDetail(n, connections.get(id), id != 7));
    }

    @Override
    public PositionLookup networkAt(BlockPosition pos) {
        if (pos.equals(UNLOADED)) {
            return new PositionLookup(Status.NOT_LOADED, -1);
        }
        if (pos.equals(STONE)) {
            return new PositionLookup(Status.NOT_FLUX, -1);
        }
        if (pos.equals(LOOSE_PLUG)) {
            return new PositionLookup(Status.NOT_CONNECTED, -1);
        }
        return new PositionLookup(Status.FOUND, 30);
    }

    static ToolArgs args(ToolDescriptor tool, Object... kv) {
        Map<String, Object> raw = new HashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            raw.put((String) kv[i], kv[i + 1]);
        }
        return ToolArgs.of(raw, tool);
    }
}
