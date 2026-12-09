package dev.ccc.stevesmcp.core.port;

import java.util.List;
import java.util.Objects;

/**
 * One page of a list. {@code total} is the size of the whole list, so a caller can tell when an answer
 * was cut ({@code hasMore}).
 */
public record Page<T>(List<T> items, int total, int offset, boolean hasMore) {

    public Page {
        items = List.copyOf(Objects.requireNonNull(items, "items"));
        if (total < 0 || offset < 0) {
            throw new IllegalArgumentException("total and offset must not be negative");
        }
    }

    /** The slice {@code [offset, offset + limit)} of {@code all}; an offset past the end gives an empty page. */
    public static <T> Page<T> of(List<T> all, int offset, int limit) {
        if (offset < 0 || limit < 0) {
            throw new IllegalArgumentException("offset and limit must not be negative");
        }
        int total = all.size();
        int from = Math.min(offset, total);
        int to = (int) Math.min((long) from + limit, total);
        return new Page<>(all.subList(from, to), total, offset, to < total);
    }
}
