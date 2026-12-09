package dev.ccc.stevesmcp.core.tool;

/** The checked {@code offset} and {@code limit} of a list tool. */
public record Paging(int offset, int limit) {

    public static final int DEFAULT_LIMIT = 50;
    public static final int MAX_LIMIT = 200;
}
