package io.github.jvmmw.ui;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Inventory grouping: raw taken ids in, display labels out. */
class InventorySummarizeTest {
    @Test
    void groupsCountsInFirstSeenOrder() {
        List<String> labels = InventoryScreen.summarize(
            List.of("gold_001", "iron dagger", "gold_001", "gold_001", "iron dagger"),
            id -> id);
        assertEquals(List.of("gold_001 x3", "iron dagger x2"), labels);
    }

    @Test
    void singlesHaveNoCountSuffixAndNamesResolve() {
        List<String> labels = InventoryScreen.summarize(
            List.of("a", "b"),
            id -> "a".equals(id) ? "Iron Dagger" : "Gold");
        assertEquals(List.of("Iron Dagger", "Gold"), labels);
    }

    @Test
    void emptyInEmptyOut() {
        assertTrue(InventoryScreen.summarize(List.of(), id -> id).isEmpty());
    }
}
