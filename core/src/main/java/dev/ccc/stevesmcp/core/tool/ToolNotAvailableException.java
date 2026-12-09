package dev.ccc.stevesmcp.core.tool;

/**
 * The tool is fine and the arguments are fine, but the thing asked about is not there (no AE2 network at that
 * position, no such colony). The message is safe to show to the caller and becomes an error result.
 */
public final class ToolNotAvailableException extends RuntimeException {

    public ToolNotAvailableException(String message) {
        super(message);
    }
}
