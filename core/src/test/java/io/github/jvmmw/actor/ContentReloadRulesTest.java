package io.github.jvmmw.actor;

import io.github.jvmmw.actor.ContentReloadRules.Action;
import io.github.jvmmw.actor.ContentReloadRules.CurrentCell;
import io.github.jvmmw.actor.ContentReloadRules.Plan;
import io.github.jvmmw.esm.PluginLoadOrder;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Hot load-order reload decisions: equality short-circuit,
 * rebuild/reload split by loaded state, exact requestLoad key
 * shapes, and validation rejection keeping the old order.
 */
class ContentReloadRulesTest {

    private static final List<String> BASE = List.of("Morrowind.esm", "Tribunal.esm");

    @Test
    void equalListsAreNoChange() {
        Plan plan = ContentReloadRules.decide(BASE, List.of("Morrowind.esm", "Tribunal.esm"),
            CurrentCell.interior("Balmora, Guild of Fighters"));
        assertEquals(Action.NO_CHANGE, plan.action());
        assertEquals(BASE, plan.orderedNames());
        assertNull(plan.reloadKey());
        assertFalse(plan.rebuild());
        assertFalse(plan.reloadCell());
        assertFalse(plan.reapplyGmsts());
        assertTrue(plan.violations().isEmpty());
    }

    @Test
    void caseOnlyDifferenceIsNoChange() {
        // Filename matching is case-insensitive upstream
        // (esmreader.cpp:78-80 @ f4bec41): MORROWIND.esm is the
        // same file, so nothing rebuilds and the old spelling stands.
        Plan plan = ContentReloadRules.decide(BASE, List.of("MORROWIND.ESM", "tribunal.esm"),
            CurrentCell.exterior(-3, 5));
        assertEquals(Action.NO_CHANGE, plan.action());
        assertEquals(BASE, plan.orderedNames());
        assertTrue(ContentReloadRules.sameOrder(BASE, List.of("MORROWIND.ESM", "Tribunal.esm")));
        assertFalse(ContentReloadRules.sameOrder(BASE, List.of("Tribunal.esm", "Morrowind.esm")));
    }

    @Test
    void reorderRebuildsAndReloadsInteriorByName() {
        Plan plan = ContentReloadRules.decide(BASE, List.of("Tribunal.esm", "Morrowind.esm"),
            CurrentCell.interior("Balmora, Guild of Fighters"));
        assertEquals(Action.REBUILD_AND_RELOAD_CELL, plan.action());
        assertEquals(List.of("Tribunal.esm", "Morrowind.esm"), plan.orderedNames());
        assertEquals("cell:Balmora, Guild of Fighters", plan.reloadKey());
        assertEquals(ContentReloadRules.CELL_PREFIX + "Balmora, Guild of Fighters", plan.reloadKey());
        assertTrue(plan.rebuild());
        assertTrue(plan.reloadCell());
        assertTrue(plan.reapplyGmsts());
        assertTrue(plan.violations().isEmpty());
    }

    @Test
    void addedFileRebuildsAndReloadsExteriorByGrid() {
        Plan plan = ContentReloadRules.decide(BASE,
            List.of("Morrowind.esm", "Tribunal.esm", "Bloodmoon.esm"),
            CurrentCell.exterior(-3, 5));
        assertEquals(Action.REBUILD_AND_RELOAD_CELL, plan.action());
        assertEquals(List.of("Morrowind.esm", "Tribunal.esm", "Bloodmoon.esm"), plan.orderedNames());
        assertEquals("ext:-3,5", plan.reloadKey());
        assertEquals(ContentReloadRules.EXT_PREFIX + "-3,5", plan.reloadKey());
        assertTrue(plan.reapplyGmsts());
    }

    @Test
    void removedFileRebuildsAndReloadsExteriorByGrid() {
        Plan plan = ContentReloadRules.decide(
            List.of("Morrowind.esm", "Tribunal.esm", "Bloodmoon.esm"), BASE,
            CurrentCell.exterior(2, -7));
        assertEquals(Action.REBUILD_AND_RELOAD_CELL, plan.action());
        assertEquals(BASE, plan.orderedNames());
        assertEquals("ext:2,-7", plan.reloadKey());
        assertTrue(plan.rebuild());
        assertTrue(plan.reloadCell());
    }

    @Test
    void noLoadedCellRebuildsOnly() {
        List<String> reordered = List.of("Tribunal.esm", "Morrowind.esm");
        Plan none = ContentReloadRules.decide(BASE, reordered, CurrentCell.none());
        assertEquals(Action.REBUILD_ONLY, none.action());
        assertEquals(reordered, none.orderedNames());
        assertNull(none.reloadKey());
        assertTrue(none.rebuild());
        assertFalse(none.reloadCell());
        assertTrue(none.reapplyGmsts());
        // A null descriptor reads as no cell loaded.
        Plan nullCell = ContentReloadRules.decide(BASE, reordered, null);
        assertEquals(Action.REBUILD_ONLY, nullCell.action());
        assertNull(nullCell.reloadKey());
    }

    @Test
    void blankInteriorNameHasNoReloadKey() {
        Plan plan = ContentReloadRules.decide(BASE, List.of("Tribunal.esm", "Morrowind.esm"),
            CurrentCell.interior("  "));
        assertEquals(Action.REBUILD_ONLY, plan.action());
        assertNull(plan.reloadKey());
        assertTrue(plan.reapplyGmsts());
        assertNull(CurrentCell.interior(null).reloadKey());
        assertNull(CurrentCell.none().reloadKey());
    }

    @Test
    void duplicateNamesRejectAndKeepOldOrder() {
        Plan plan = ContentReloadRules.decide(BASE,
            List.of("Morrowind.esm", "Tribunal.esm", "TRIBUNAL.esm"),
            CurrentCell.exterior(0, 0));
        assertEquals(Action.REJECTED_KEEP_OLD, plan.action());
        assertEquals(BASE, plan.orderedNames());
        assertNull(plan.reloadKey());
        assertFalse(plan.rebuild());
        assertFalse(plan.reapplyGmsts());
        assertEquals(1, plan.violations().size());
        assertEquals(PluginLoadOrder.ViolationKind.DUPLICATE_PLUGIN, plan.violations().get(0).kind());
    }

    @Test
    void lateMasterRejectsViaPluginOverload() {
        // Dependent ahead of its master: esmloader.cpp:50-55
        // @ f4bec41 rejects, so the edit keeps the old merge.
        List<PluginLoadOrder.Plugin> lateMaster = List.of(
            new PluginLoadOrder.Plugin("Patch.esp", List.of("Morrowind.esm")),
            PluginLoadOrder.Plugin.of("Morrowind.esm"));
        Plan plan = ContentReloadRules.decideEnabled(BASE, lateMaster,
            CurrentCell.interior("Vivec, Arena"));
        assertEquals(Action.REJECTED_KEEP_OLD, plan.action());
        assertEquals(BASE, plan.orderedNames());
        assertFalse(plan.rebuild());
        assertEquals(PluginLoadOrder.ViolationKind.MASTER_AFTER_DEPENDENT,
            plan.violations().get(0).kind());
        assertEquals("Patch.esp", plan.violations().get(0).plugin());
        // Same edit with the master first validates and rebuilds.
        List<PluginLoadOrder.Plugin> ordered = List.of(
            PluginLoadOrder.Plugin.of("Morrowind.esm"),
            new PluginLoadOrder.Plugin("Patch.esp", List.of("Morrowind.esm")));
        Plan ok = ContentReloadRules.decideEnabled(BASE, ordered, CurrentCell.exterior(1, 1));
        assertEquals(Action.REBUILD_AND_RELOAD_CELL, ok.action());
        assertEquals(List.of("Morrowind.esm", "Patch.esp"), ok.orderedNames());
        assertEquals("ext:1,1", ok.reloadKey());
        assertTrue(ok.reapplyGmsts());
        assertTrue(ok.violations().isEmpty());
    }

    @Test
    void emptyAndNullListsFollowTheCleanedView() {
        // Both empty: no difference, nothing rebuilds.
        Plan bothEmpty = ContentReloadRules.decide(List.of(), List.of(), CurrentCell.none());
        assertEquals(Action.NO_CHANGE, bothEmpty.action());
        assertTrue(bothEmpty.orderedNames().isEmpty());
        // Null reads as empty on both sides.
        Plan nulls = ContentReloadRules.decide(null, null, null);
        assertEquals(Action.NO_CHANGE, nulls.action());
        // Blank entries drop like the loader drops them.
        Plan blanks = ContentReloadRules.decide(BASE,
            java.util.Arrays.asList("Morrowind.esm", " ", "Tribunal.esm", null),
            CurrentCell.exterior(4, 4));
        assertEquals(Action.NO_CHANGE, blanks.action());
        assertEquals(BASE, blanks.orderedNames());
        // Empty old order gaining its first file is a rebuild.
        Plan firstFile = ContentReloadRules.decide(List.of(), List.of("Morrowind.esm"),
            CurrentCell.none());
        assertEquals(Action.REBUILD_ONLY, firstFile.action());
        assertEquals(List.of("Morrowind.esm"), firstFile.orderedNames());
        assertTrue(firstFile.reapplyGmsts());
    }
}
