package dev.ccc.stevesmcp.core.tool;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * The tools this server offers: the tools of the given groups, in group order, minus the ones the operator
 * disabled. Tool names must be unique across all groups (disabled or not).
 */
public final class ToolCatalog {

    private final List<ToolDescriptor> tools;
    private final Map<String, ToolGroup> owners;

    private ToolCatalog(List<ToolDescriptor> tools, Map<String, ToolGroup> owners) {
        this.tools = List.copyOf(tools);
        this.owners = Map.copyOf(owners);
    }

    /** @throws IllegalArgumentException if two groups (or one group twice) declare the same tool name */
    public static ToolCatalog available(List<ToolGroup> groups, Set<String> disabledTools) {
        Map<String, ToolGroup> seen = new HashMap<>();
        Map<String, ToolGroup> owners = new HashMap<>();
        List<ToolDescriptor> tools = new ArrayList<>();
        for (ToolGroup group : groups) {
            for (ToolDescriptor tool : group.tools()) {
                if (seen.put(tool.name(), group) != null) {
                    throw new IllegalArgumentException("duplicate tool name: " + tool.name());
                }
                if (!disabledTools.contains(tool.name())) {
                    tools.add(tool);
                    owners.put(tool.name(), group);
                }
            }
        }
        List<String> unknown = disabledTools.stream().filter(name -> !seen.containsKey(name)).sorted().toList();
        if (!unknown.isEmpty()) {
            System.getLogger(ToolCatalog.class.getName()).log(System.Logger.Level.WARNING,
                    "Unknown disabledTools entries (typos or inactive integrations): {0}. Available names: {1}",
                    unknown, seen.keySet().stream().sorted().toList());
        }
        return new ToolCatalog(tools, owners);
    }

    public List<ToolDescriptor> tools() {
        return tools;
    }

    /** The group that serves an enabled tool; empty for unknown or disabled tools. */
    public Optional<ToolGroup> groupFor(String toolName) {
        return Optional.ofNullable(owners.get(toolName));
    }
}
