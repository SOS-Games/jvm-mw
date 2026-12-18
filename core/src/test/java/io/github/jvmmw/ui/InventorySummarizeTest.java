package io.github.jvmmw.ui;

import io.github.jvmmw.esm.ItemModel;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Inventory grouping: raw taken ids in, display labels out. */
class InventorySummarizeTest {
    @Test
    void groupsCountsInFirstSeenOrder() {
        List<String> labels = ItemModel.summarizeLabels(
            List.of("gold_001", "iron dagger", "gold_001", "gold_001", "iron dagger"),
            id -> id);
        assertEquals(List.of("gold_001 x3", "iron dagger x2"), labels);
    }

    @Test
    void singlesHaveNoCountSuffixAndNamesResolve() {
        List<String> labels = ItemModel.summarizeLabels(
            List.of("a", "b"),
            id -> "a".equals(id) ? "Iron Dagger" : "Gold");
        assertEquals(List.of("Iron Dagger", "Gold"), labels);
    }

    @Test
    void emptyInEmptyOut() {
        assertTrue(ItemModel.summarizeLabels(List.of(), id -> id).isEmpty());
    }
}
