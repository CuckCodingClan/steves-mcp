package dev.ccc.stevesmcp.core.tool;

import dev.ccc.stevesmcp.core.port.Capability;
import dev.ccc.stevesmcp.core.port.Readers;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The tools this mod can offer. {@link #available} narrows them to the ones whose capability has a registered
 * reader and that the operator did not disable.
 */
public final class ToolCatalog {

    public static final int MAX_LIMIT = 200;
    public static final int DEFAULT_LIMIT = 50;

    public static final ToolDescriptor SERVER_INFO = new ToolDescriptor("server_info",
            "Minecraft, NeoForge and mod version, uptime, player count, TPS and MSPT per dimension, "
                    + "and the optional integrations that are active.",
            ToolDescriptor.schema(Map.of(), List.of()), Capability.SERVER);

    public static final ToolDescriptor LIST_MODS = new ToolDescriptor("list_mods",
            "Loaded mods: id, name, version. Optional case-insensitive search on id or name. "
                    + "Names come from mod metadata and are marked untrusted.",
            ToolDescriptor.schema(props(
                    "search", Map.of("type", "string", "maxLength", 64, "description", "Text in the mod id or name."),
                    "offset", Map.of("type", "integer", "minimum", 0, "description", "Items to skip. Default 0."),
                    "limit", Map.of("type", "integer", "minimum", 1, "maximum", MAX_LIMIT,
                            "description", "Maximum items. Default " + DEFAULT_LIMIT + ", max " + MAX_LIMIT + ".")),
                    List.of()), Capability.SERVER);

    private static final List<ToolDescriptor> ALL = List.of(SERVER_INFO, LIST_MODS);

    private final List<ToolDescriptor> tools;

    private ToolCatalog(List<ToolDescriptor> tools) {
        this.tools = List.copyOf(tools);
    }

    /** Every tool the mod knows, whatever readers exist. */
    public static List<ToolDescriptor> all() {
        return ALL;
    }

    public static ToolCatalog available(Readers readers, Set<String> disabledTools) {
        return new ToolCatalog(ALL.stream()
                .filter(tool -> readers.has(tool.capability()))
                .filter(tool -> !disabledTools.contains(tool.name()))
                .toList());
    }

    public List<ToolDescriptor> tools() {
        return tools;
    }

    private static Map<String, Object> props(Object... keyValues) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            map.put((String) keyValues[i], keyValues[i + 1]);
        }
        return map;
    }
}
