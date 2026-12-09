package dev.ccc.stevesmcp.core.port.colonies;

import dev.ccc.stevesmcp.core.port.Page;
import dev.ccc.stevesmcp.core.port.colonies.ColonyReader.ItemCount;
import dev.ccc.stevesmcp.core.port.colonies.ColonyReader.RequestPage;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;

/** Accumulates concrete demand before paging; does not assign arbitrary items to flexible requests. */
public final class RequestedItemTotals {
    private final Map<String, Long> totals = new HashMap<>();
    private int ungrouped;

    public void add(ItemCount item) {
        if (item == null) {
            ungrouped++;
        } else {
            totals.merge(item.item(), item.count(), Long::sum);
        }
    }

    public RequestPage<ItemCount> page(int offset, int limit, String truncatedReason) {
        var all = totals.entrySet().stream().map(e -> new ItemCount(e.getKey(), e.getValue()))
                .sorted(Comparator.comparingLong(ItemCount::count).reversed().thenComparing(ItemCount::item)).toList();
        return new RequestPage<>(Page.of(all, offset, limit), truncatedReason, ungrouped);
    }
}
