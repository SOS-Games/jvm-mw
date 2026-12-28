package io.github.jvmmw.render;

import io.github.jvmmw.esm.ContainerStore;
import io.github.jvmmw.esm.EsmObject;
import io.github.jvmmw.esm.ItemUnit;
import io.github.jvmmw.save.CellRespawnState;
import io.github.jvmmw.save.CellStateRemainders;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Batch BE W1: {@link ContainerOpen#runRespawnPass} and
 * {@link ContainerOpen.Placed#resetStore} over placement state
 * only (no GL, no game data). Stamp 7.5h day 1234 at 1 month is
 * due strictly after 7.6h day 1264 (720h/month, AY/BA boundary);
 * exactly 7.5h day 1264 is not due. A placement is "touched"
 * once filled (first loot open); upstream's custom-data gate
 * (container.cpp:101 @ f4bec41) is approximated by that flag.
 */
class ContainerRespawnPassTest {
    private static final String KEY = "I:vault";

    private static CellStateRemainders.CellScalars vault() {
        return new CellStateRemainders.CellScalars(KEY,
            false, 0f, false, 0, true, 7.5f, 1234,
            false, 0f, 0f, 0f, 0f, false, 0f, false, 0f, 0f, List.of());
    }

    private static CellRespawnState seededVault() {
        CellRespawnState state = new CellRespawnState();
        state.seed(KEY, vault());
        return state;
    }

    private static ContainerOpen.Placed placed(int flags, boolean filled,
                                               List<EsmObject.ContItem> contents) {
        ContainerOpen.Placed placed = new ContainerOpen.Placed(new SceneNode(), "ref", null);
        placed.containerFlags = flags;
        for (EsmObject.ContItem item : contents) {
            placed.template.add(new EsmObject.ContItem(item.item, item.count));
        }
        if (filled) {
            placed.ensureFilled(null, null);
        }
        return placed;
    }

    private static List<EsmObject.ContItem> template() {
        return List.of(new EsmObject.ContItem("gold_001", 50),
            new EsmObject.ContItem("iron_dagger", 1),
            new EsmObject.ContItem("gold_001", 3));
    }

    /** Live contents as "id=count" in entry order (gold folds on fill). */
    private static List<String> sig(ContainerOpen.Placed placed) {
        List<String> out = new ArrayList<>();
        for (ItemUnit unit : placed.store.liveEntries()) {
            out.add(unit.recordId + "=" + unit.getCount(false));
        }
        return out;
    }

    private static List<String> templateSig() {
        return List.of("gold_001=53", "iron_dagger=1");
    }

    /** Loot the dagger out and stash a foreign scroll in. */
    private static void mutate(ContainerOpen.Placed placed) {
        ContainerOpen.take(placed, placed.store.liveEntries().indexOf(
            placed.store.search("iron_dagger")));
        ContainerOpen.putBack(placed, new ItemUnit("scroll_01", null, 1), 1, null);
    }

    @Test
    void resetStoreDiscardsLiveItemsToTemplate() {
        ContainerOpen.Placed placed = placed(2, true, template());
        assertEquals(templateSig(), sig(placed));
        mutate(placed);
        assertEquals(List.of("gold_001=53", "scroll_01=1"), sig(placed));

        assertTrue(placed.resetStore(null, null));
        assertEquals(templateSig(), sig(placed));
        assertTrue(placed.isFilled());
        // The template itself is untouched by the reset (fresh copies).
        assertEquals(3, placed.template.size());

        // A second loot/reset cycle restores the template again.
        ContainerOpen.takeAll(placed);
        assertTrue(sig(placed).isEmpty());
        assertTrue(placed.resetStore(null, null));
        assertEquals(templateSig(), sig(placed));
    }

    @Test
    void resetStoreRefusesSharedActorStore() {
        ContainerStore shared = new ContainerStore(false);
        shared.add("gold_001", 7, null);
        ContainerOpen.Placed pane = ContainerOpen.pickpocket(
            new SceneNode(), "npc", "Npc", shared);
        assertFalse(pane.resetStore(null, null));
        assertEquals(7, shared.count("gold_001"));
        assertEquals(1, shared.liveEntries().size());
    }

    @Test
    void passResetsFlaggedTouchedWhenDueAndStampsFirst() {
        CellRespawnState state = seededVault();
        ContainerOpen.Placed flagged = placed(2, true, template());
        ContainerOpen.Placed flaggedOrganic = placed(3, true, template());
        mutate(flagged);
        mutate(flaggedOrganic);

        int reset = ContainerOpen.runRespawnPass(
            List.of(flagged, flaggedOrganic), state, KEY, 7.6f, 1264, 1, null, null);
        assertEquals(2, reset);
        assertEquals(templateSig(), sig(flagged));
        assertEquals(templateSig(), sig(flaggedOrganic));
        // Stamp-first (cellstore.cpp:1227 @ f4bec41): consumed at once.
        assertEquals(new CellRespawnState.Stamp(7.6f, 1264),
            state.lastStamp(KEY).orElseThrow());

        // Same instant again: no longer due, new looting survives.
        mutate(flagged);
        assertEquals(0, ContainerOpen.runRespawnPass(
            List.of(flagged), state, KEY, 7.6f, 1264, 1, null, null));
        assertEquals(List.of("gold_001=53", "scroll_01=1"), sig(flagged));
    }

    @Test
    void passSkipsUntouchedButStillStamps() {
        CellRespawnState state = seededVault();
        ContainerOpen.Placed untouched = placed(2, false, template());
        assertFalse(untouched.isFilled());

        assertEquals(0, ContainerOpen.runRespawnPass(
            List.of(untouched), state, KEY, 7.6f, 1264, 1, null, null));
        // Not eagerly filled: upstream untouched containers need nothing.
        assertFalse(untouched.isFilled());
        assertTrue(untouched.store.liveEntries().isEmpty());
        assertEquals(new CellRespawnState.Stamp(7.6f, 1264),
            state.lastStamp(KEY).orElseThrow());
    }

    @Test
    void passSkipsUnflaggedTouched() {
        CellRespawnState state = seededVault();
        ContainerOpen.Placed organic = placed(1, true, template());
        ContainerOpen.Placed plain = placed(0, true, template());
        mutate(organic);
        mutate(plain);

        assertEquals(0, ContainerOpen.runRespawnPass(
            List.of(organic, plain), state, KEY, 7.6f, 1264, 1, null, null));
        assertEquals(List.of("gold_001=53", "scroll_01=1"), sig(organic));
        assertEquals(List.of("gold_001=53", "scroll_01=1"), sig(plain));
        // The cell stamp still records the due pass (once, :1227).
        assertEquals(new CellRespawnState.Stamp(7.6f, 1264),
            state.lastStamp(KEY).orElseThrow());
    }

    @Test
    void passNotDueIsNoOp() {
        CellRespawnState state = seededVault();
        ContainerOpen.Placed placed = placed(2, true, template());
        mutate(placed);

        // Exactly 720h at 1 month: strict > means not due.
        assertEquals(0, ContainerOpen.runRespawnPass(
            List.of(placed), state, KEY, 7.5f, 1264, 1, null, null));
        assertEquals(List.of("gold_001=53", "scroll_01=1"), sig(placed));
        assertEquals(new CellRespawnState.Stamp(7.5f, 1234),
            state.lastStamp(KEY).orElseThrow());
    }

    @Test
    void passNullsFailOpen() {
        CellRespawnState state = seededVault();
        ContainerOpen.Placed placed = placed(2, true, template());
        mutate(placed);
        List<String> before = sig(placed);

        assertEquals(0, ContainerOpen.runRespawnPass(
            null, state, KEY, 7.6f, 1264, 1, null, null));
        assertEquals(0, ContainerOpen.runRespawnPass(
            List.of(placed), null, KEY, 7.6f, 1264, 1, null, null));
        assertEquals(0, ContainerOpen.runRespawnPass(
            List.of(placed), state, null, 7.6f, 1264, 1, null, null));
        assertEquals(before, sig(placed));
        assertEquals(new CellRespawnState.Stamp(7.5f, 1234),
            state.lastStamp(KEY).orElseThrow());

        // Null entries in the list are skipped, not fatal.
        List<ContainerOpen.Placed> withNull = new ArrayList<>();
        withNull.add(null);
        withNull.add(placed);
        assertEquals(1, ContainerOpen.runRespawnPass(
            withNull, state, KEY, 7.6f, 1264, 1, null, null));
        assertEquals(templateSig(), sig(placed));
    }
}
