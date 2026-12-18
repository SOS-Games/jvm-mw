package io.github.jvmmw.render;

import io.github.jvmmw.esm.EsmObject;
import io.github.jvmmw.esm.ItemUnit;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Per-placement contents copies and take-out helpers. No game data needed. */
class ContainerTakeTest {
    private static ContainerOpen.Placed placedWith(List<EsmObject.ContItem> contents) {
        ContainerOpen.Placed placed = new ContainerOpen.Placed(new SceneNode(), "ref", null);
        for (EsmObject.ContItem item : contents) {
            placed.template.add(new EsmObject.ContItem(item.item, item.count));
        }
        placed.ensureFilled(null, null);
        return placed;
    }

    private static List<String> ids(List<ItemUnit> units) {
        List<String> out = new ArrayList<>();
        for (ItemUnit unit : units) {
            out.add(unit.recordId);
        }
        return out;
    }

    @Test
    void copyIsolationAndTake() {
        List<EsmObject.ContItem> record = List.of(
            new EsmObject.ContItem("gold_001", 3),
            new EsmObject.ContItem("iron dagger", 1));
        ContainerOpen.Placed first = placedWith(record);
        ContainerOpen.Placed second = placedWith(record);

        List<ItemUnit> taken = ContainerOpen.take(first, 0);
        assertEquals(List.of("gold_001"), ids(taken));
        // Gold folds into one entry of three on fill; the unit carries it.
        assertEquals(3, taken.get(0).getCount(false));
        assertEquals(1, first.store.liveEntries().size());
        // The other placement and the record list keep their copies.
        assertEquals(2, second.store.liveEntries().size());
        assertEquals(2, record.size());
        assertEquals(3, second.store.liveEntries().get(0).getCount(false));
    }

    @Test
    void corpseFactoryCopiesContentsTitleAndTakes() {
        List<EsmObject.ContItem> contents = List.of(
            new EsmObject.ContItem("iron dagger", 1),
            new EsmObject.ContItem("bread", 2));
        ContainerOpen.Placed corpse = ContainerOpen.corpse(
            new SceneNode(), "sellus gravius", "Sellus Gravius", contents);
        corpse.ensureFilled(null, null);
        assertEquals("Sellus Gravius", corpse.title);
        assertEquals(2, corpse.store.liveEntries().size());
        assertEquals(List.of("iron dagger"), ids(ContainerOpen.take(corpse, 0)));
        assertEquals(1, corpse.store.liveEntries().size());
        assertEquals(2, contents.size());
        List<ItemUnit> rest = ContainerOpen.takeAll(corpse);
        assertEquals(List.of("bread"), ids(rest));
        assertEquals(2, rest.get(0).getCount(false));
        assertTrue(corpse.store.liveEntries().isEmpty());
    }

    @Test
    void takeAllEmptiesAndBadIndexIsSafe() {
        ContainerOpen.Placed placed = placedWith(List.of(
            new EsmObject.ContItem("gold_001", 2),
            new EsmObject.ContItem("flora_muckspur_01", 1)));
        assertTrue(ContainerOpen.take(placed, 5).isEmpty());
        assertTrue(ContainerOpen.take(placed, -1).isEmpty());
        assertEquals(2, placed.store.liveEntries().size());

        List<ItemUnit> taken = ContainerOpen.takeAll(placed);
        assertEquals(List.of("gold_001", "flora_muckspur_01"), ids(taken));
        assertTrue(placed.store.liveEntries().isEmpty());
        assertTrue(ContainerOpen.takeAll(null).isEmpty());
        assertTrue(ContainerOpen.take(null, 0).isEmpty());
    }
}
