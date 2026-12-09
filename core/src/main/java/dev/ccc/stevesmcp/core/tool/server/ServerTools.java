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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/** {@code server_info} and {@code list_mods}. Always on. */
public final class ServerTools implements ToolGroup {

    public static final ToolDescriptor SERVER_INFO = new ToolDescriptor("server_info",
            "Minecraft, NeoForge and mod version, uptime, player count, TPS and MSPT per dimension, "
                    + "and the optional integrations that are active.",
            ToolDescriptor.schema(Map.of(), List.of()), Capability.SERVER);

    public static final ToolDescriptor LIST_MODS = new ToolDescriptor("list_mods",
            "Loaded mods: id, name, version. Optional case-insensitive search on id or name. "
                    + "Names come from mod metadata and are marked untrusted.",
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
            case "server_info" -> serverInfo();
            case "list_mods" -> listMods(args);
            default -> throw new IllegalStateException("no handler for tool " + toolName);
        };
    }

    private Map<String, Object> serverInfo() {
        ServerInfo info = reader.serverInfo();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("minecraft_version", info.minecraftVersion());
        out.put("neoforge_version", info.neoforgeVersion());
        out.put("mod_version", info.modVersion());
        out.put("uptime_seconds", info.uptimeSeconds());
        out.put("player_count", info.playerCount());
        out.put("max_players", info.maxPlayers());
        List<Map<String, Object>> dims = new ArrayList<>();
        for (ServerInfo.DimensionTick d : info.dimensions()) {
            Map<String, Object> dim = new LinkedHashMap<>();
            dim.put("dimension", d.dimension());
            dim.put("tps", round(d.tps()));
            dim.put("mspt", round(d.mspt()));
            dims.add(dim);
        }
        out.put("dimensions", dims);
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
