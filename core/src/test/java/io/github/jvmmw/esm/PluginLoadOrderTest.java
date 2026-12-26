package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Load-order pure rules (PluginLoadOrder): masters-first
 * validation/repair, missing/duplicate/cycle handling, moves,
 * and the saved-order merge seam.
 *
 * <p>Upstream anchors @ f4bec41: content loaded in list order,
 * missing throws (worldimp.cpp:2784-2798); master resolves only
 * against earlier files (esmreader.cpp:67-88), own-index sentinel
 * throws "wrong order" (esmloader.cpp:48-55); duplicate content
 * aborts (main.cpp:113-121); later files override earlier
 * (store.cpp:213-215).
 */
class PluginLoadOrderTest {

    private static PluginLoadOrder.Plugin plugin(String name, String... masters) {
        return new PluginLoadOrder.Plugin(name, List.of(masters));
    }

    private static List<String> names(List<PluginLoadOrder.Plugin> plugins) {
        return PluginLoadOrder.contentNames(plugins);
    }

    private static List<PluginLoadOrder.ViolationKind> kinds(PluginLoadOrder.Validation validation) {
        return validation.violations().stream().map(PluginLoadOrder.Violation::kind).toList();
    }

    @Test
    void mastersFirstOrderIsValid() {
        var order = List.of(
            plugin("Morrowind.esm"),
            plugin("Tribunal.esm", "Morrowind.esm"),
            plugin("Mod.esp", "Tribunal.esm", "Morrowind.esm"));
        PluginLoadOrder.Validation validation = PluginLoadOrder.validate(order);
        assertTrue(validation.isValid(), validation.violations().toString());
    }

    @Test
    void lateMasterIsDetected() {
        var order = List.of(
            plugin("Mod.esp", "Morrowind.esm"),
            plugin("Morrowind.esm"));
        PluginLoadOrder.Validation validation = PluginLoadOrder.validate(order);
        assertFalse(validation.isValid());
        assertEquals(List.of(PluginLoadOrder.ViolationKind.MASTER_AFTER_DEPENDENT), kinds(validation));
        assertEquals("Mod.esp", validation.violations().get(0).plugin());
        assertEquals("Morrowind.esm", validation.violations().get(0).master());
    }

    @Test
    void missingMasterIsDetectedCaseInsensitively() {
        var order = List.of(plugin("Mod.esp", "MORROWIND.ESM"));
        PluginLoadOrder.Validation validation = PluginLoadOrder.validate(order);
        assertEquals(List.of(PluginLoadOrder.ViolationKind.MISSING_MASTER), kinds(validation));
        // Same master, different case/path spelling, present: no violation.
        var present = List.of(plugin("Morrowind.esm"), plugin("Mod.esp", "data\\morrowind.ESM"));
        assertTrue(PluginLoadOrder.validate(present).isValid());
    }

    @Test
    void duplicatePluginIsDetected() {
        var order = List.of(plugin("Morrowind.esm"), plugin("morrowind.ESM"));
        PluginLoadOrder.Validation validation = PluginLoadOrder.validate(order);
        assertEquals(List.of(PluginLoadOrder.ViolationKind.DUPLICATE_PLUGIN), kinds(validation));
    }

    @Test
    void selfMasterIsDetected() {
        var order = List.of(plugin("Mod.esp", "Mod.esp"));
        PluginLoadOrder.Validation validation = PluginLoadOrder.validate(order);
        assertEquals(List.of(PluginLoadOrder.ViolationKind.SELF_MASTER), kinds(validation));
    }

    @Test
    void masterCycleIsDetected() {
        var order = List.of(
            plugin("A.esp", "B.esp"),
            plugin("B.esp", "A.esp"));
        List<PluginLoadOrder.ViolationKind> found = kinds(PluginLoadOrder.validate(order));
        assertTrue(found.contains(PluginLoadOrder.ViolationKind.CYCLE), found.toString());
    }

    @Test
    void repairPutsMastersFirstStably() {
        var order = List.of(
            plugin("Mod.esp", "Tribunal.esm"),
            plugin("Morrowind.esm"),
            plugin("Tribunal.esm", "Morrowind.esm"),
            plugin("Other.esp"));
        PluginLoadOrder.Repair repair = PluginLoadOrder.repair(order);
        assertEquals(
            List.of("Morrowind.esm", "Tribunal.esm", "Mod.esp", "Other.esp"),
            names(repair.order()));
        assertTrue(repair.remaining().isEmpty(), repair.remaining().toString());
    }

    @Test
    void repairKeepsValidOrderUnchanged() {
        var order = List.of(
            plugin("Morrowind.esm"),
            plugin("A.esp", "Morrowind.esm"),
            plugin("B.esp", "Morrowind.esm"));
        assertEquals(names(order), names(PluginLoadOrder.repair(order).order()));
    }

    @Test
    void repairLeavesMissingMasterReported() {
        var order = List.of(
            plugin("Mod.esp", "Missing.esm"),
            plugin("Morrowind.esm"));
        PluginLoadOrder.Repair repair = PluginLoadOrder.repair(order);
        assertEquals(List.of("Mod.esp", "Morrowind.esm"), names(repair.order()));
        assertTrue(repair.remaining().stream()
            .anyMatch(v -> v.kind() == PluginLoadOrder.ViolationKind.MISSING_MASTER
                && v.plugin().equals("Mod.esp") && v.master().equals("Missing.esm")));
    }

    @Test
    void repairDropsDuplicatesAndReportsThem() {
        var order = List.of(
            plugin("Morrowind.esm"),
            plugin("MORROWIND.esm"),
            plugin("Mod.esp", "Morrowind.esm"));
        PluginLoadOrder.Repair repair = PluginLoadOrder.repair(order);
        assertEquals(List.of("Morrowind.esm", "Mod.esp"), names(repair.order()));
        assertEquals(1, repair.remaining().size());
        assertEquals(PluginLoadOrder.ViolationKind.DUPLICATE_PLUGIN, repair.remaining().get(0).kind());
    }

    @Test
    void repairLeavesCycleInOriginalOrderAndReportsIt() {
        var order = List.of(
            plugin("A.esp", "B.esp"),
            plugin("B.esp", "A.esp"),
            plugin("Morrowind.esm"));
        PluginLoadOrder.Repair repair = PluginLoadOrder.repair(order);
        // Morrowind has no cycle edge and stays ready; the cycle tail keeps input order.
        assertEquals(List.of("Morrowind.esm", "A.esp", "B.esp"), names(repair.order()));
        assertTrue(repair.remaining().stream()
            .anyMatch(v -> v.kind() == PluginLoadOrder.ViolationKind.CYCLE));
    }

    @Test
    void movesSwapAndClamp() {
        var order = List.of(plugin("A.esp"), plugin("B.esp"), plugin("C.esp"));
        assertEquals(List.of("B.esp", "A.esp", "C.esp"), names(PluginLoadOrder.moveUp(order, "b.ESP")));
        assertEquals(List.of("A.esp", "C.esp", "B.esp"), names(PluginLoadOrder.moveDown(order, "B.esp")));
        assertEquals(List.of("A.esp", "B.esp", "C.esp"), names(PluginLoadOrder.moveUp(order, "A.esp")));
        assertEquals(List.of("A.esp", "B.esp", "C.esp"), names(PluginLoadOrder.moveDown(order, "C.esp")));
        assertEquals(List.of("A.esp", "B.esp", "C.esp"), names(PluginLoadOrder.moveUp(order, "Nope.esp")));
    }

    @Test
    void moveToEndsAtClampedIndex() {
        var order = List.of(plugin("A.esp"), plugin("B.esp"), plugin("C.esp"));
        assertEquals(List.of("B.esp", "C.esp", "A.esp"), names(PluginLoadOrder.moveTo(order, "A.esp", 2)));
        assertEquals(List.of("C.esp", "A.esp", "B.esp"), names(PluginLoadOrder.moveTo(order, "C.esp", 0)));
        assertEquals(List.of("B.esp", "C.esp", "A.esp"), names(PluginLoadOrder.moveTo(order, "A.esp", 99)));
        assertEquals(List.of("C.esp", "A.esp", "B.esp"), names(PluginLoadOrder.moveTo(order, "C.esp", -5)));
        assertEquals(List.of("A.esp", "B.esp", "C.esp"), names(PluginLoadOrder.moveTo(order, "Nope.esp", 0)));
    }

    @Test
    void normalizeAndPluginFileRules() {
        assertEquals("morrowind.esm", PluginLoadOrder.normalize("  Morrowind.ESM "));
        assertEquals("morrowind.esm", PluginLoadOrder.normalize("\"data/Morrowind.esm\""));
        assertEquals("mod.esp", PluginLoadOrder.normalize("C:\\games\\Mod.esp"));
        assertEquals("", PluginLoadOrder.normalize(null));
        assertTrue(PluginLoadOrder.isPluginFile("A.esp"));
        assertTrue(PluginLoadOrder.isPluginFile("A.ESM"));
        assertTrue(PluginLoadOrder.isPluginFile("A.omwaddon"));
        assertTrue(PluginLoadOrder.isPluginFile("A.omwgame"));
        assertFalse(PluginLoadOrder.isPluginFile("builtin.omwscripts"));
        assertFalse(PluginLoadOrder.isPluginFile("notes.txt"));
    }

    @Test
    void enabledOrderFiltersByNameOrKey() {
        var all = List.of(plugin("Morrowind.esm"), plugin("Tribunal.esm"), plugin("Mod.esp"));
        assertEquals(names(all), names(PluginLoadOrder.enabledOrder(all, null)));
        assertEquals(List.of(), names(PluginLoadOrder.enabledOrder(all, Set.of())));
        assertEquals(List.of("Morrowind.esm", "Mod.esp"),
            names(PluginLoadOrder.enabledOrder(all, Set.of("MORROWIND.ESM", "Mod.esp"))));
    }

    @Test
    void mergeSavedOrderPrefersSavedThenAppendsDiscovered() {
        var discovered = List.of(
            plugin("Morrowind.esm"),
            plugin("Tribunal.esm"),
            plugin("New.esp"));
        var merged = PluginLoadOrder.mergeSavedOrder(discovered,
            List.of("Tribunal.esm", "Gone.esp", "tribunal.ESM", "Morrowind.esm"));
        assertEquals(List.of("Tribunal.esm", "Morrowind.esm", "New.esp"), names(merged));
        // No saved order: discovery order stands.
        assertEquals(names(discovered), names(PluginLoadOrder.mergeSavedOrder(discovered, null)));
        assertEquals(names(discovered), names(PluginLoadOrder.mergeSavedOrder(discovered, List.of())));
    }

    @Test
    void nullAndEmptyInputsAreQuiet() {
        assertTrue(PluginLoadOrder.validate(null).isValid());
        assertEquals(List.of(), names(PluginLoadOrder.repair(null).order()));
        assertEquals(List.of(), PluginLoadOrder.contentNames(null));
        assertEquals(PluginLoadOrder.Plugin.of("A.esp"),
            new PluginLoadOrder.Plugin("A.esp", null));
    }
}
