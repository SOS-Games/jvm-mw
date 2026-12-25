package io.github.jvmmw.ui;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Journal book paging: spreads, clamped cursor, quest-index jumps. */
class JournalPagingTest {
    private static JournalPaging.Quest quest(String id, int... entries) {
        List<Integer> indices = new ArrayList<>(entries.length);
        for (int entry : entries) {
            indices.add(entry);
        }
        return new JournalPaging.Quest(id, indices);
    }

    private static List<Integer> flattened(JournalPaging paging) {
        List<Integer> all = new ArrayList<>();
        for (JournalPaging.Spread spread : paging.spreads()) {
            all.addAll(spread.leftPage());
            all.addAll(spread.rightPage());
        }
        return all;
    }

    @Test
    void emptyJournalHasNoPagesAndCursorStaysPut() {
        JournalPaging paging = JournalPaging.chunked(List.of(), 2);
        assertTrue(paging.isEmpty());
        assertEquals(0, paging.pageCount());
        assertEquals(0, paging.spreadCount());
        assertEquals(0, paging.totalEntries());
        assertTrue(paging.entriesByPage().isEmpty());
        assertTrue(paging.spreads().isEmpty());
        assertFalse(paging.canNext());
        assertFalse(paging.canPrev());
        assertFalse(paging.next());
        assertFalse(paging.prev());
        assertEquals(0, paging.currentSpread());
        assertEquals(0, paging.currentLeftPage());
        assertEquals(0, paging.goToLastSpread());
        assertEquals(-1, paging.pageOfEntry(0));
        assertEquals(-1, paging.spreadOfQuest("anything"));
        assertEquals(-1, paging.jumpToQuest("anything"));
        assertEquals(0, paging.currentSpread());
        assertThrows(IndexOutOfBoundsException.class, () -> paging.spreadAt(0));

        JournalPaging noEntries = JournalPaging.chunked(List.of(quest("quiet")), 2);
        assertTrue(noEntries.isEmpty());
        assertEquals(List.of("quiet"), noEntries.questIds());
        assertEquals(-1, noEntries.spreadOfQuest("quiet"));
    }

    @Test
    void singleQuestFillsPagesInOrder() {
        JournalPaging paging = JournalPaging.chunked(List.of(quest("main", 0, 1, 2, 3, 4)), 2);
        assertFalse(paging.isEmpty());
        assertEquals(3, paging.pageCount());
        assertEquals(2, paging.spreadCount());
        assertEquals(5, paging.totalEntries());
        assertEquals(List.of(List.of(0, 1), List.of(2, 3), List.of(4)), paging.entriesByPage());
        assertEquals(new JournalPaging.Spread(List.of(0, 1), List.of(2, 3)), paging.spreadAt(0));
        assertEquals(new JournalPaging.Spread(List.of(4), List.of()), paging.spreadAt(1));
        assertEquals(List.of(0, 1, 2, 3, 4), flattened(paging));
        assertEquals(0, paging.pageOfEntry(0));
        assertEquals(1, paging.pageOfEntry(3));
        assertEquals(2, paging.pageOfEntry(4));
        assertEquals(-1, paging.pageOfEntry(5));
        assertEquals(0, paging.spreadOfQuest("main"));
        assertEquals(List.of("main"), paging.questIds());
    }

    @Test
    void prevNextClampAtEnds() {
        JournalPaging paging = JournalPaging.chunked(List.of(quest("main", 0, 1, 2, 3, 4, 5)), 1);
        assertEquals(3, paging.spreadCount());
        assertEquals(0, paging.currentSpread());
        assertFalse(paging.canPrev());
        assertTrue(paging.canNext());
        assertFalse(paging.prev());
        assertEquals(0, paging.currentSpread());

        assertTrue(paging.next());
        assertEquals(1, paging.currentSpread());
        assertEquals(2, paging.currentLeftPage());
        assertTrue(paging.canPrev());
        assertTrue(paging.canNext());

        assertTrue(paging.next());
        assertEquals(2, paging.currentSpread());
        assertEquals(4, paging.currentLeftPage());
        assertFalse(paging.canNext());
        assertFalse(paging.next());
        assertEquals(2, paging.currentSpread());

        assertTrue(paging.prev());
        assertTrue(paging.prev());
        assertEquals(0, paging.currentSpread());
        assertFalse(paging.prev());
        assertEquals(0, paging.currentSpread());

        assertEquals(2, paging.goToSpread(99));
        assertEquals(0, paging.goToSpread(-3));
        assertEquals(2, paging.goToLastSpread());
    }

    @Test
    void jumpLandsOnSpreadContainingQuest() {
        JournalPaging paging = JournalPaging.chunked(List.of(
            quest("A", 0, 1),
            quest("B", 2, 3, 4),
            quest("C", 5)), 2);
        // Pages [0,1] [2,3] [4,5]; spreads (A | B start), (B end + C | -).
        assertEquals(List.of(List.of(0, 1), List.of(2, 3), List.of(4, 5)), paging.entriesByPage());
        assertEquals(0, paging.spreadOfQuest("A"));
        assertEquals(0, paging.spreadOfQuest("B"));
        assertEquals(1, paging.spreadOfQuest("C"));
        assertEquals(0, paging.spreadOfQuest("b"));

        assertEquals(1, paging.jumpToQuest("C"));
        assertEquals(1, paging.currentSpread());
        assertTrue(paging.spreadAt(paging.currentSpread()).leftPage().contains(5));

        assertEquals(0, paging.jumpToQuest("B"));
        assertEquals(0, paging.currentSpread());
        assertTrue(paging.spreadAt(paging.currentSpread()).rightPage().contains(2));

        assertEquals(-1, paging.spreadOfQuest("missing"));
        assertEquals(-1, paging.jumpToQuest("missing"));
        assertEquals(0, paging.currentSpread());
    }

    @Test
    void longQuestSpansSpreadsWithoutLosingEntries() {
        JournalPaging paging = JournalPaging.chunked(
            List.of(quest("epic", 0, 1, 2, 3, 4, 5, 6, 7, 8, 9)), 2);
        assertEquals(5, paging.pageCount());
        assertEquals(3, paging.spreadCount());
        assertEquals(List.of(0, 1, 2, 3, 4, 5, 6, 7, 8, 9), flattened(paging));
        for (int entry = 0; entry < 10; entry++) {
            int page = paging.pageOfEntry(entry);
            assertEquals(entry / 2, page);
            JournalPaging.Spread spread = paging.spreadAt(page / 2);
            assertTrue(spread.leftPage().contains(entry) || spread.rightPage().contains(entry),
                "entry " + entry + " missing from its spread");
        }
        assertEquals(0, paging.spreadOfQuest("epic"));
        assertEquals(0, paging.currentSpread());
        assertEquals(2, paging.goToLastSpread());
        assertEquals(new JournalPaging.Spread(List.of(8, 9), List.of()), paging.spreadAt(paging.currentSpread()));
    }

    @Test
    void explicitPagesKeepCallerAssignment() {
        JournalPaging paging = new JournalPaging(
            List.of(quest("A", 10, 11), quest("B", 12)),
            List.of(List.of(10), List.of(11, 12)));
        assertEquals(2, paging.pageCount());
        assertEquals(1, paging.spreadCount());
        assertEquals(3, paging.totalEntries());
        assertEquals(new JournalPaging.Spread(List.of(10), List.of(11, 12)), paging.spreadAt(0));
        assertEquals(List.of(10, 11, 12), flattened(paging));
        assertEquals(1, paging.pageOfEntry(12));
        assertEquals(0, paging.spreadOfQuest("B"));
        assertThrows(IndexOutOfBoundsException.class, () -> paging.spreadAt(1));
        assertThrows(IndexOutOfBoundsException.class, () -> paging.spreadAt(-1));
    }

    @Test
    void chunkedRejectsNonPositiveCapacity() {
        assertThrows(IllegalArgumentException.class, () -> JournalPaging.chunked(List.of(), 0));
        assertThrows(IllegalArgumentException.class, () -> JournalPaging.chunked(List.of(), -1));
    }
}
