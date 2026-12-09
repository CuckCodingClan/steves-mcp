package dev.ccc.stevesmcp.core.tool.ae2;

import dev.ccc.stevesmcp.core.tool.Paging;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class StoragePageTest {
    @Test
    void keepsBestOffsetPlusLimitWithStableIdTieBreak() {
        record Row(String id, long count) {}
        var order = Comparator.comparingLong(Row::count).reversed().thenComparing(Row::id);
        var selection = new StoragePage<>(new Paging(1, 2), order);
        for (Row row : List.of(new Row("z", 4), new Row("b", 9), new Row("a", 9), new Row("y", 4))) {
            selection.add(row);
        }
        var page = selection.page();
        assertEquals(List.of("b", "y"), page.items().stream().map(Row::id).toList());
        assertEquals(4, page.total());
        assertTrue(page.hasMore());
    }

    @Test
    void reportsCutEvenWhenNoRowsMatched() {
        var selection = new StoragePage<>(new Paging(0, 1), Comparator.<String>naturalOrder());
        for (int i = 0; i <= StoragePage.MAX_ENTRIES && selection.visit(); i++) { }
        var answer = selection.answer(List.<Map<String, Object>>of(), selection.page(), false);
        assertEquals(true, answer.get("truncated"));
        assertTrue(List.of("entries", "time").contains(answer.get("truncated_reason")));
        assertEquals(0, answer.get("total"));
    }
}
