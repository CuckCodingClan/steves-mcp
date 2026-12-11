package dev.ccc.stevesmcp.core.tool.ae2;

import dev.ccc.stevesmcp.core.port.Page;
import dev.ccc.stevesmcp.core.tool.Answers;
import dev.ccc.stevesmcp.core.tool.Paging;
import dev.ccc.stevesmcp.core.tool.ToolArgs;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

/** Bounded selection shared by the storage integrations. The iterator must be lazy. */
public final class StoragePage<T> {
    public static final int MAX_OFFSET = 10_000;
    public static final int MAX_ENTRIES = 20_000;
    private final Paging paging;
    private final Comparator<T> order;
    private final PriorityQueue<T> heap;
    private final int keep;
    private final long deadline = System.nanoTime() + 40_000_000L;
    private int visited;
    private int matches;
    private String cut;

    public StoragePage(Paging paging, Comparator<T> order) {
        this.paging = paging;
        this.order = order;
        keep = paging.offset() + paging.limit();
        heap = new PriorityQueue<>(order.reversed());
    }

    public static Map<String, Object> schema() {
        return dev.ccc.stevesmcp.core.tool.Schemas.props(
                "offset", dev.ccc.stevesmcp.core.tool.Schemas.integer(0, MAX_OFFSET, "Offset. Default 0."),
                "limit", dev.ccc.stevesmcp.core.tool.Schemas.integer(1, 200, "Page size. Default 25."));
    }

    public static Paging paging(ToolArgs args) {
        return new Paging(args.optionalInt("offset", 0, 0, MAX_OFFSET),
                args.optionalInt("limit", 25, 1, 200));
    }

    public boolean visit() {
        if (visited >= MAX_ENTRIES) cut = "entries";
        else if (System.nanoTime() - deadline >= 0) cut = "time";
        else {
            visited++;
            return true;
        }
        return false;
    }

    public void add(T row) {
        matches++;
        if (heap.size() < keep) heap.add(row);
        else if (order.compare(row, heap.element()) < 0) {
            heap.remove();
            heap.add(row);
        }
    }

    public Page<T> page() {
        List<T> selected = new ArrayList<>(heap);
        selected.sort(order);
        return new Page<>(selected.subList(Math.min(paging.offset(), selected.size()), selected.size()),
                matches, paging.offset(), selected.size() < matches);
    }

    public Map<String, Object> answer(List<? extends Map<String, Object>> rows, Page<T> page, boolean untrusted) {
        Map<String, Object> answer = new LinkedHashMap<>(Answers.page(List.copyOf(rows), page, untrusted));
        markTruncated(answer);
        return answer;
    }

    public boolean truncated() { return cut != null; }

    public void markTruncated(Map<String, Object> answer) {
        if (truncated()) {
            answer.put("truncated", true);
            answer.put("truncated_reason", cut);
        }
    }

    public static void unit(Map<String, Object> row, String kind) {
        if ("fluid".equals(kind) || "chemical".equals(kind)) row.put("unit", "mB");
        else if ("other".equals(kind)) row.put("unit", "raw");
    }
}
