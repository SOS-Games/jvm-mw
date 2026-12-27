package io.github.jvmmw.save;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Batch AW W3 pure-rule pins for {@link GscrRemapRules}, mirroring
 * upstream {@code @ f4bec41}: the index map is
 * {@code buildContentFileIndexMap} ({@code statemanagerimp.cpp:80-99},
 * first case-insensitive match per save index), only content-file
 * refs remap ({@code esmreader.cpp:90-100}), and a miss clears the
 * target while the script row survives
 * ({@code globalscript.cpp:25-29}). No local order gates the remap
 * off with rows unchanged.
 */
class GscrRemapRulesTest {

    private static ScriptStateSection.SavedGlobal row(
            String id, String targetId, int index, int contentFile) {
        return new ScriptStateSection.SavedGlobal(id, true, targetId, index, contentFile,
            List.of(new ScriptStateSection.SavedVar("x", (byte) 1, 5, 0f)));
    }

    @Test
    void hitReordersContentFile() {
        List<String> save = List.of("Morrowind.esm", "Tribunal.esm", "Bloodmoon.esm");
        List<String> current = List.of("Bloodmoon.esm", "Morrowind.esm", "Tribunal.esm");

        assertEquals(Map.of(0, 1, 1, 2, 2, 0), GscrRemapRules.buildIndexMap(save, current));

        var result = GscrRemapRules.remapGlobals(
            List.of(row("ticker", "door_01", 42, 1)), save, current);
        assertFalse(result.gatedOff());
        assertEquals(1, result.remapped());
        assertEquals(0, result.unmapped());
        assertEquals(List.of(row("ticker", "door_01", 42, 2)), result.globals());
    }

    @Test
    void missClearsTargetButKeepsRow() {
        List<String> save = List.of("Morrowind.esm", "Tribunal.esm");
        List<String> current = List.of("Morrowind.esm");

        var result = GscrRemapRules.remapGlobals(
            List.of(row("ticker", "door_01", 42, 1)), save, current);
        assertFalse(result.gatedOff());
        assertEquals(0, result.remapped());
        assertEquals(1, result.unmapped());
        // Upstream miss (globalscript.cpp:27-28): target id cleared,
        // ref zeroed; locals/running survive on the kept row.
        assertEquals(List.of(row("ticker", "", 0, -1)), result.globals());
    }

    @Test
    void gatedOffWhenNoCurrentOrder() {
        List<ScriptStateSection.SavedGlobal> rows =
            List.of(row("ticker", "door_01", 42, 1));
        List<String> save = List.of("Morrowind.esm", "Tribunal.esm");

        var nullCurrent = GscrRemapRules.remapGlobals(rows, save, null);
        assertTrue(nullCurrent.gatedOff());
        assertEquals(0, nullCurrent.remapped());
        assertEquals(0, nullCurrent.unmapped());
        assertEquals(rows, nullCurrent.globals());

        var emptyCurrent = GscrRemapRules.remapGlobals(rows, save, List.of());
        assertTrue(emptyCurrent.gatedOff());
        assertEquals(rows, emptyCurrent.globals());
    }

    @Test
    void noContentFileRefPassesThrough() {
        // Generated ref (content -1): upstream's hasContentFile gate
        // leaves it untouched even with a current order present.
        var result = GscrRemapRules.remapGlobals(
            List.of(row("spawned", "chair", 7, -1)),
            List.of("Morrowind.esm"), List.of("Morrowind.esm"));
        assertFalse(result.gatedOff());
        assertEquals(0, result.remapped());
        assertEquals(0, result.unmapped());
        assertEquals(List.of(row("spawned", "chair", 7, -1)), result.globals());
    }

    @Test
    void caseInsensitivePathsAndFirstMatch() {
        assertEquals(Map.of(0, 1), GscrRemapRules.buildIndexMap(
            List.of("tribunal.ESM"),
            List.of("Morrowind.esm", "C:\\games\\Morrowind\\Tribunal.esm")));
        // Duplicate current names: the first local index wins, as in
        // the upstream inner-loop break (statemanagerimp.cpp:90-95).
        assertEquals(Map.of(0, 0), GscrRemapRules.buildIndexMap(
            List.of("Tribunal.esm"), List.of("Tribunal.esm", "tribunal.esm")));
    }

    @Test
    void outOfRangeSaveIndexIsAMiss() {
        var result = GscrRemapRules.remapGlobals(
            List.of(row("ticker", "door_01", 42, 7)),
            List.of("Morrowind.esm", "Tribunal.esm"),
            List.of("Tribunal.esm", "Morrowind.esm"));
        assertEquals(1, result.unmapped());
        assertEquals(List.of(row("ticker", "", 0, -1)), result.globals());
    }

    @Test
    void identityOrderStillCountsHit() {
        var result = GscrRemapRules.remapGlobals(
            List.of(row("ticker", "door_01", 42, 0)),
            List.of("Morrowind.esm"), List.of("Morrowind.esm"));
        assertEquals(1, result.remapped());
        assertEquals(List.of(row("ticker", "door_01", 42, 0)), result.globals());
    }
}
