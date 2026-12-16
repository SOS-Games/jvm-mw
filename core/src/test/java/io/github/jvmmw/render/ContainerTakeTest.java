package io.github.jvmmw.render;

import io.github.jvmmw.esm.EsmObject;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Per-placement contents copies and take-out helpers. No game data needed. */
class ContainerTakeTest {
    private static ContainerOpen.Placed placedWith(List<EsmObject.ContItem> contents) {
        ContainerOpen.Placed placed = new ContainerOpen.Placed(new SceneNode(), "ref", null);
        for (EsmObject.ContItem item : contents) {
            placed.contents.add(new EsmObject.ContItem(item.item, item.count));
        }
        return placed;
    }

    @Test
    void copyIsolationAndTake() {
        List<EsmObject.ContItem> record = List.of(
            new EsmObject.ContItem("gold_001", 3),
            new EsmObject.ContItem("iron dagger", 1));
        ContainerOpen.Placed first = placedWith(record);
        ContainerOpen.Placed second = placedWith(record);

        List<String> taken = ContainerOpen.take(first, 0);
        assertEquals(List.of("gold_001", "gold_001", "gold_001"), taken);
        assertEquals(1, first.contents.size());
        // The other placement and the record list keep their copies.
        assertEquals(2, second.contents.size());
        assertEquals(2, record.size());
        assertEquals(3, second.contents.get(0).count);
    }

    @Test
    void corpseFactoryCopiesContentsTitleAndTakes() {
        List<EsmObject.ContItem> contents = List.of(
            new EsmObject.ContItem("iron dagger", 1),
            new EsmObject.ContItem("bread", 2));
        ContainerOpen.Placed corpse = ContainerOpen.corpse(
            new SceneNode(), "sellus gravius", "Sellus Gravius", contents);
        assertEquals("Sellus Gravius", corpse.title);
        assertEquals(2, corpse.contents.size());
        assertEquals(List.of("iron dagger"), ContainerOpen.take(corpse, 0));
        assertEquals(1, corpse.contents.size());
        assertEquals(2, contents.size());
        assertEquals(List.of("bread", "bread"), ContainerOpen.takeAll(corpse));
        assertTrue(corpse.contents.isEmpty());
    }

    @Test
    void takeAllEmptiesAndBadIndexIsSafe() {
        ContainerOpen.Placed placed = placedWith(List.of(
            new EsmObject.ContItem("gold_001", 2),
            new EsmObject.ContItem("flora_muckspur_01", 1)));
        assertTrue(ContainerOpen.take(placed, 5).isEmpty());
        assertTrue(ContainerOpen.take(placed, -1).isEmpty());
        assertEquals(2, placed.contents.size());

        List<String> taken = ContainerOpen.takeAll(placed);
        assertEquals(List.of("gold_001", "gold_001", "flora_muckspur_01"), taken);
        assertTrue(placed.contents.isEmpty());
        assertTrue(ContainerOpen.takeAll(null).isEmpty());
        assertTrue(ContainerOpen.take(null, 0).isEmpty());
    }
}
