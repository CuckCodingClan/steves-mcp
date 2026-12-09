package dev.ccc.stevesmcp.core;

import dev.ccc.stevesmcp.core.port.Capability;
import dev.ccc.stevesmcp.core.tool.ToolArgs;
import dev.ccc.stevesmcp.core.tool.ToolDescriptor;
import dev.ccc.stevesmcp.core.tool.ToolGroup;
import dev.ccc.stevesmcp.core.tool.ToolNotAvailableException;
import java.util.List;
import java.util.Map;

/** A group whose only tool, {@code probe}, always says the thing asked about is not there. */
final class ThrowingGroup implements ToolGroup {

    static final ToolDescriptor PROBE = new ToolDescriptor("probe", "test tool",
            ToolDescriptor.schema(Map.of(), List.of()), Capability.SERVER);

    @Override
    public Capability capability() {
        return Capability.SERVER;
    }

    @Override
    public List<ToolDescriptor> tools() {
        return List.of(PROBE);
    }

    @Override
    public Map<String, Object> call(String toolName, ToolArgs args) {
        throw new ToolNotAvailableException("no AE2 network at that position");
    }
}
