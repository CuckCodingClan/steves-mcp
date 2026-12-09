package dev.ccc.stevesmcp.core.port;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class PageTest {

    private static final List<Integer> ALL = List.of(1, 2, 3, 4, 5);

    @Test
    void firstPageHasMore() {
        Page<Integer> page = Page.of(ALL, 0, 2);
        assertEquals(List.of(1, 2), page.items());
        assertEquals(5, page.total());
        assertEquals(0, page.offset());
        assertTrue(page.hasMore());
    }

    @Test
    void lastPageHasNoMore() {
        Page<Integer> page = Page.of(ALL, 3, 2);
        assertEquals(List.of(4, 5), page.items());
        assertFalse(page.hasMore());
    }

    @Test
    void exactFitHasNoMore() {
        assertFalse(Page.of(ALL, 0, 5).hasMore());
    }

    @Test
    void offsetPastTheEndIsEmpty() {
        Page<Integer> page = Page.of(ALL, 9, 2);
        assertTrue(page.items().isEmpty());
        assertEquals(5, page.total());
        assertFalse(page.hasMore());
    }

    @Test
    void hugeLimitDoesNotOverflow() {
        assertEquals(4, Page.of(ALL, 1, Integer.MAX_VALUE).items().size());
    }

    @Test
    void negativeValuesAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> Page.of(ALL, -1, 2));
        assertThrows(IllegalArgumentException.class, () -> Page.of(ALL, 0, -2));
    }
}
