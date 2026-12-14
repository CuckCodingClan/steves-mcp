package dev.ccc.stevesmcp.core.tool.energy;

import dev.ccc.stevesmcp.core.port.Capability;
import dev.ccc.stevesmcp.core.port.energy.EnergyReader;
import dev.ccc.stevesmcp.core.tool.*;
import java.util.*;

/** {@code energy_overview}: stored and capacity FE near a point or player. */
public final class EnergyTools implements ToolGroup {
    public static final ToolDescriptor OVERVIEW = new ToolDescriptor("energy_overview",
            "Energy near a position or player: totals of stored and capacity FE, groups (storage, generators, "
                    + "machines), the top storages with position and block id, and what was not counted. Covers "
                    + "FE blocks, Mekanism (Joules converted to FE; one entry per induction matrix) and AE2 "
                    + "(one entry per grid). Flux Networks blocks are listed under not_counted; use the flux_* "
                    + "tools. Radius up to 64. For one block use get_block, mek_read_block or ae2_network_info.",
            ToolDescriptor.schema(Schemas.merge(Schemas.position(), Schemas.props(
                    "player", Schemas.string(16, "Online player; alternative to x/y/z/dimension."),
                    "radius", Schemas.integer(1, 64, "Radius in blocks; default 32."),
                    "limit", Schemas.integer(1, 50, "Top storages listed; default 10."))), List.of()),
            Capability.ENERGY);
    private final EnergyReader reader;

    public EnergyTools(EnergyReader reader) { this.reader = Objects.requireNonNull(reader, "reader"); }

    @Override public Capability capability() { return Capability.ENERGY; }
    @Override public List<ToolDescriptor> tools() { return List.of(OVERVIEW); }

    @Override
    public Map<String, Object> call(String name, ToolArgs args) {
        if (!OVERVIEW.name().equals(name)) throw new IllegalStateException("No handler: " + name);
        String player = args.optionalString("player", null, 16);
        if (player != null) {
            if (!player.matches("[A-Za-z0-9_]{1,16}")) throw new ToolArgException("Invalid player name");
            if (args.optionalInt("x", Integer.MIN_VALUE, -Schemas.COORDINATE_LIMIT, Schemas.COORDINATE_LIMIT) != Integer.MIN_VALUE
                    || args.optionalInt("y", Integer.MIN_VALUE, Schemas.MIN_Y, Schemas.MAX_Y) != Integer.MIN_VALUE
                    || args.optionalInt("z", Integer.MIN_VALUE, -Schemas.COORDINATE_LIMIT, Schemas.COORDINATE_LIMIT) != Integer.MIN_VALUE
                    || args.optionalResourceId("dimension", null) != null) {
                throw new ToolArgException("Give either player or x/y/z/dimension, not both");
            }
        }
        int radius = args.optionalInt("radius", 32, 1, 64);
        int limit = args.optionalInt("limit", 10, 1, 50);
        BlockPosition center = player == null ? args.position() : reader.playerPosition(player);
        var scan = reader.scan(center, radius);
        if (!scan.loaded()) return Answers.notLoaded(center);
        Map<String, Object> out = new LinkedHashMap<>();
        Map<String, Object> at = EnergyAnswers.pos(center);
        if (player != null) at.put("player", player);
        out.put("center", at);
        out.put("radius", radius);
        EnergyAnswers.fill(out, scan, limit);
        return out;
    }
}
