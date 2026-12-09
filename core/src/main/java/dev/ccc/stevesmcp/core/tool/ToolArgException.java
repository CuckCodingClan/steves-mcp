package dev.ccc.stevesmcp.core.tool;

/** A tool call has bad arguments. The message is safe to show to the caller. */
public final class ToolArgException extends IllegalArgumentException {

    public ToolArgException(String message) {
        super(message);
    }
}
