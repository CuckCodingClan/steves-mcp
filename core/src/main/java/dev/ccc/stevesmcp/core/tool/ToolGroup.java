package dev.ccc.stevesmcp.core.tool;

import dev.ccc.stevesmcp.core.port.Capability;

import java.util.List;
import java.util.Map;

/** One group of read-only tools backed by one reader. Runs on the game thread. */
public interface ToolGroup {

    Capability capability();

    List<ToolDescriptor> tools();

    /** Opt out only for bounded, thread-safe tools that do not access live game state. */
    default boolean needsGameThread(String toolName) {
        return true;
    }

    /**
     * Called on the game thread by default, with checked args; returns the JSON answer (maps, lists, strings, numbers,
     * booleans). Throw {@link ToolArgException} for bad input, {@link ToolNotAvailableException} for e.g. 'no AE2
     * network at that position', which becomes an isError result with its message.
     */
    Map<String, Object> call(String toolName, ToolArgs args);
}
