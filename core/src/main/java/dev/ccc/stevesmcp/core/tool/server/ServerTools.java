package dev.ccc.stevesmcp.core.tool.server;

import dev.ccc.stevesmcp.core.port.Capability;
import dev.ccc.stevesmcp.core.port.ModInfo;
import dev.ccc.stevesmcp.core.port.Page;
import dev.ccc.stevesmcp.core.port.ServerInfo;
import dev.ccc.stevesmcp.core.port.ServerReader;
import dev.ccc.stevesmcp.core.text.UntrustedText;
import dev.ccc.stevesmcp.core.tool.Answers;
import dev.ccc.stevesmcp.core.tool.Paging;
import dev.ccc.stevesmcp.core.tool.Schemas;
import dev.ccc.stevesmcp.core.tool.ToolArgs;
import dev.ccc.stevesmcp.core.tool.ToolDescriptor;
import dev.ccc.stevesmcp.core.tool.ToolGroup;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/** {@code server_info} and {@code list_mods}. Always on. */
public final class ServerTools implements ToolGroup {

    /** Dimensions listed by default (ATM10 has about 30). */
    public static final int MAX_DIMENSIONS = 10;

    public static final ToolDescriptor SERVER_INFO = new ToolDescriptor("server_info",
            "Server health: Minecraft/NeoForge/mod versions, uptime (s), online player count, TPS (20 = full "
                    + "speed), MSPT (ms per tick, target ≤50) and active integrations (which tool groups exist). "
                    + "Shows the 10 slowest dimensions by default. Set all_dimensions=true for the full list; the dimensions "
                    + "listed are the valid dimension ids for every tool's dimension argument.",
            ToolDescriptor.schema(Schemas.props("all_dimensions",
                    Schemas.bool("List every dimension instead of the " + ServerTools.MAX_DIMENSIONS
                            + " slowest. Default false.")), List.of()), Capability.SERVER);

    public static final ToolDescriptor LIST_MODS = new ToolDescriptor("list_mods",
            "Installed mods: id, name and version, paged. Optional case-insensitive search on id or name. "
                    + "Use this to check whether a mod is installed. Names and versions are untrusted.",
            ToolDescriptor.schema(Schemas.merge(
                    Schemas.props("search", Schemas.string(64, "Text in the mod id or name.")),
                    Schemas.paging()), List.of()), Capability.SERVER);

    private static final int MAX_NAME_LENGTH = 100;

    private final ServerReader reader;

    public ServerTools(ServerReader reader) {
        this.reader = Objects.requireNonNull(reader, "reader");
    }

    @Override
    public Capability capability() {
        return Capability.SERVER;
    }

    @Override
    public List<ToolDescriptor> tools() {
        return List.of(SERVER_INFO, LIST_MODS);
    }

    @Override
    public Map<String, Object> call(String toolName, ToolArgs args) {
        return switch (toolName) {
            case "server_info" -> serverInfo(args.optionalBoolean("all_dimensions", false));
            case "list_mods" -> listMods(args);
            default -> throw new IllegalStateException("no handler for tool " + toolName);
        };
    }

    private Map<String, Object> serverInfo(boolean allDimensions) {
        ServerInfo info = reader.serverInfo();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("minecraft_version", info.minecraftVersion());
        out.put("neoforge_version", info.neoforgeVersion());
        out.put("mod_version", info.modVersion());
        out.put("uptime_seconds", info.uptimeSeconds());
        out.put("player_count", info.playerCount());
        out.put("max_players", info.maxPlayers());
        List<ServerInfo.DimensionTick> sorted = new ArrayList<>(info.dimensions());
        sorted.sort(Comparator.comparingDouble(ServerInfo.DimensionTick::mspt).reversed()
                .thenComparing(ServerInfo.DimensionTick::dimension));
        List<Map<String, Object>> dims = new ArrayList<>();
        for (ServerInfo.DimensionTick d : allDimensions ? sorted
                : sorted.subList(0, Math.min(MAX_DIMENSIONS, sorted.size()))) {
            Map<String, Object> dim = new LinkedHashMap<>();
            dim.put("dimension", d.dimension());
            dim.put("tps", round(d.tps()));
            dim.put("mspt", round(d.mspt()));
            dims.add(dim);
        }
        out.put("dimensions", dims);
        out.put("dimension_count", sorted.size());
        out.put("integrations", info.integrations());
        return out;
    }

    private Map<String, Object> listMods(ToolArgs args) {
        String search = args.optionalString("search", "", 64).strip().toLowerCase(Locale.ROOT);
        Paging paging = args.paging();
        Page<ModInfo> page = reader.listMods(search, paging.offset(), paging.limit());
        List<Map<String, Object>> items = new ArrayList<>();
        for (ModInfo mod : page.items()) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", mod.id());
            item.put("name", UntrustedText.clean(mod.name(), MAX_NAME_LENGTH));
            item.put("version", UntrustedText.clean(mod.version(), MAX_NAME_LENGTH));
            items.add(item);
        }
        // Mod names are player-controllable text.
        return Answers.page(items, page, true);
    }

    private static double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
