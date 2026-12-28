package io.github.jvmmw.actor;

import io.github.jvmmw.esm.MagicRules;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** PlayerMarkedPosition: set/get/clear (player.cpp:240-251 @ f4bec41), Mark gates (spelleffects.cpp:497-505), worldspace plotting (mapwindow.cpp:737-752, cell.hpp:51). */
class PlayerMarkedPositionTest {
    private static PlayerMarkedPosition.MarkedPosition exterior(float x, float y, String worldSpace) {
        return new PlayerMarkedPosition.MarkedPosition(x, y, 0f, 0f, "exterior cell", worldSpace, false);
    }

    private static PlayerMarkedPosition.MarkedPosition interior(String cellId) {
        return new PlayerMarkedPosition.MarkedPosition(10f, 20f, 0f, 0f, cellId, "", true);
    }

    @Test
    void setGetOverwriteAndClear() {
        PlayerMarkedPosition state = new PlayerMarkedPosition();
        assertNull(state.getMarkedPosition());
        assertFalse(state.hasMarkedPosition());
        PlayerMarkedPosition.MarkedPosition first = exterior(100f, 200f, "");
        state.markPosition(first);
        assertEquals(first, state.getMarkedPosition());
        assertTrue(state.hasMarkedPosition());
        PlayerMarkedPosition.MarkedPosition second = interior("Balmora, Crown Office");
        state.markPosition(second);
        assertEquals(second, state.getMarkedPosition());
        state.markPosition(null);
        assertNull(state.getMarkedPosition());
        state.markPosition(first);
        state.clearMarkedPosition();
        assertNull(state.getMarkedPosition());
        assertFalse(state.hasMarkedPosition());
    }

    @Test
    void tryMarkGates() {
        PlayerMarkedPosition state = new PlayerMarkedPosition();
        PlayerMarkedPosition.MarkedPosition candidate = exterior(1f, 2f, "");
        // Wrong effect lands nothing.
        assertFalse(state.tryMark(MagicRules.EFFECT_RECALL, true, true, candidate));
        assertFalse(state.tryMark(MagicRules.EFFECT_LIGHT, true, true, candidate));
        assertNull(state.getMarkedPosition());
        // Non-player target is invalid upstream (spelleffects.cpp:499-500).
        assertFalse(state.tryMark(MagicRules.EFFECT_MARK, false, true, candidate));
        assertNull(state.getMarkedPosition());
        // Teleport disabled lands nothing (spelleffects.cpp:501-504).
        assertFalse(state.tryMark(MagicRules.EFFECT_MARK, true, false, candidate));
        assertNull(state.getMarkedPosition());
        // Null candidate lands nothing.
        assertFalse(state.tryMark(MagicRules.EFFECT_MARK, true, true, null));
        assertNull(state.getMarkedPosition());
        // Player Mark with teleporting enabled stores the candidate.
        assertTrue(state.tryMark(MagicRules.EFFECT_MARK, true, true, candidate));
        assertEquals(candidate, state.getMarkedPosition());
        // A failed re-cast keeps the earlier mark.
        assertFalse(state.tryMark(MagicRules.EFFECT_MARK, true, false, exterior(9f, 9f, "")));
        assertEquals(candidate, state.getMarkedPosition());
    }

    @Test
    void worldSpaceOfMatchesCellHeader() {
        // cell.hpp:51: exterior -> parent, interior -> own id; null reads empty.
        assertEquals("", PlayerMarkedPosition.worldSpaceOf("cell", "", false));
        assertEquals("tribunal", PlayerMarkedPosition.worldSpaceOf("cell", "Tribunal", false));
        assertEquals("balmora, crown office",
            PlayerMarkedPosition.worldSpaceOf("Balmora, Crown Office", "ignored", true));
        assertEquals("", PlayerMarkedPosition.worldSpaceOf(null, null, false));
        assertEquals("", PlayerMarkedPosition.worldSpaceOf(null, null, true));
    }

    @Test
    void shouldPlotWorldspaceMatrix() {
        // No mark, no plot.
        assertFalse(PlayerMarkedPosition.shouldPlot(null, "cell", "", false));
        assertFalse(PlayerMarkedPosition.shouldPlot(null, "cell", "", true));
        // Exterior in the same (main, empty) worldspace plots on any exterior cell.
        assertTrue(PlayerMarkedPosition.shouldPlot(exterior(0f, 0f, ""), "other cell", "", false));
        assertTrue(PlayerMarkedPosition.shouldPlot(exterior(0f, 0f, null), "other cell", null, false));
        // Exterior in a different parent worldspace does not plot.
        assertFalse(PlayerMarkedPosition.shouldPlot(exterior(0f, 0f, "Tribunal"), "cell", "", false));
        assertTrue(PlayerMarkedPosition.shouldPlot(exterior(0f, 0f, "Tribunal"), "cell", "tribunal", false));
        // Interior plots only in the same cell, case-insensitively.
        assertTrue(PlayerMarkedPosition.shouldPlot(
            interior("Balmora, Crown Office"), "balmora, crown office", "", true));
        assertFalse(PlayerMarkedPosition.shouldPlot(
            interior("Balmora, Crown Office"), "Ald'ruhn, Guild of Fighters", "", true));
        // Interior and exterior never share a worldspace.
        assertFalse(PlayerMarkedPosition.shouldPlot(interior("cell"), "cell", "", false));
        assertFalse(PlayerMarkedPosition.shouldPlot(exterior(0f, 0f, ""), "cell", "", true));
    }

    @Test
    void iconTextureAndSize() {
        assertEquals("textures\\menu_map_smark.dds", PlayerMarkedPosition.ICON_TEXTURE);
        assertEquals(8, PlayerMarkedPosition.MARKER_SIZE);
    }

    @Test
    void playerStatsHoldsMarkedState() {
        PlayerStats stats = new PlayerStats();
        PlayerMarkedPosition.MarkedPosition candidate = exterior(5f, 6f, "");
        assertTrue(stats.markedPosition().tryMark(MagicRules.EFFECT_MARK, true, true, candidate));
        assertEquals(candidate, stats.markedPosition().getMarkedPosition());
        stats.markedPosition().clearMarkedPosition();
        assertNull(stats.markedPosition().getMarkedPosition());
    }

    // Recall landing (spelleffects.cpp:506-530 @ f4bec41): player-only
    // target, teleporting-enabled gate, marked cell required.
    @Test
    void recallDecisionMatrix() {
        PlayerMarkedPosition state = new PlayerMarkedPosition();
        PlayerMarkedPosition.MarkedPosition candidate = interior("Balmora, Crown Office");
        state.markPosition(candidate);
        // Not a Recall line: nothing happens.
        var notRecall = state.decideRecall(MagicRules.EFFECT_MARK, true, true);
        assertEquals(PlayerMarkedPosition.RecallOutcome.NOT_RECALL, notRecall.outcome());
        assertFalse(notRecall.teleports());
        assertNull(notRecall.target());
        assertEquals(PlayerMarkedPosition.RecallOutcome.NOT_RECALL,
            state.decideRecall(MagicRules.EFFECT_LIGHT, true, true).outcome());
        // Non-player target is invalid upstream (:508-509), checked
        // before the teleporting gate (:510).
        var invalid = state.decideRecall(MagicRules.EFFECT_RECALL, false, true);
        assertEquals(PlayerMarkedPosition.RecallOutcome.INVALID_TARGET, invalid.outcome());
        assertNull(invalid.target());
        assertEquals(PlayerMarkedPosition.RecallOutcome.INVALID_TARGET,
            state.decideRecall(MagicRules.EFFECT_RECALL, false, false).outcome());
        // Teleporting disabled: no teleport (:510, message :528-529).
        var disabled = state.decideRecall(MagicRules.EFFECT_RECALL, true, false);
        assertEquals(PlayerMarkedPosition.RecallOutcome.TELEPORT_DISABLED, disabled.outcome());
        assertNull(disabled.target());
        // Player + enabled + mark: teleport to the marked cell/position (:518-520).
        var teleport = state.decideRecall(MagicRules.EFFECT_RECALL, true, true);
        assertEquals(PlayerMarkedPosition.RecallOutcome.TELEPORT, teleport.outcome());
        assertTrue(teleport.teleports());
        assertEquals(candidate, teleport.target());
        // Pure decision: the mark is not consumed.
        assertEquals(candidate, state.getMarkedPosition());
        // Player + enabled + no mark: silent no-op (:515-526).
        PlayerMarkedPosition bare = new PlayerMarkedPosition();
        var noMark = bare.decideRecall(MagicRules.EFFECT_RECALL, true, true);
        assertEquals(PlayerMarkedPosition.RecallOutcome.NO_MARK, noMark.outcome());
        assertNull(noMark.target());
        // Static form agrees on an explicit null mark.
        assertEquals(PlayerMarkedPosition.RecallOutcome.NO_MARK,
            PlayerMarkedPosition.decideRecall(null, MagicRules.EFFECT_RECALL, true, true).outcome());
    }

    @Test
    void exteriorGridDerivation() {
        // floorDiv((int) v, 8192), as CreatureTravelRules.
        assertEquals(0, PlayerMarkedPosition.exteriorGridX(0f));
        assertEquals(0, PlayerMarkedPosition.exteriorGridX(8191f));
        assertEquals(1, PlayerMarkedPosition.exteriorGridX(8192f));
        assertEquals(-1, PlayerMarkedPosition.exteriorGridY(-100f));
        assertEquals(-1, PlayerMarkedPosition.exteriorGridX(-1f));
        assertEquals(-1, PlayerMarkedPosition.exteriorGridX(-8192f));
        assertEquals(-2, PlayerMarkedPosition.exteriorGridX(-8193f));
        // (int) truncates toward zero first: -0.5 reads grid 0.
        assertEquals(0, PlayerMarkedPosition.exteriorGridX(-0.5f));
    }

    // Load drop (mwworld/player.cpp:393-397 @ f4bec41): a mark whose
    // cell no longer exists drops silently.
    @Test
    void loadValidationDropsStaleCells() {
        java.util.function.Predicate<String> interiors =
            name -> "balmora, crown office".equalsIgnoreCase(name);
        java.util.function.BiPredicate<Integer, Integer> exteriors =
            (gx, gy) -> gx == 1 && gy == -1;
        PlayerMarkedPosition.MarkedPosition interiorMark = interior("Balmora, Crown Office");
        assertTrue(PlayerMarkedPosition.isValidForLoad(interiorMark, interiors, exteriors));
        assertEquals(java.util.Optional.of(interiorMark),
            PlayerMarkedPosition.validatedForLoad(interiorMark, interiors, exteriors));
        PlayerMarkedPosition.MarkedPosition staleInterior = interior("Ghostgate, Tower");
        assertFalse(PlayerMarkedPosition.isValidForLoad(staleInterior, interiors, exteriors));
        assertEquals(java.util.Optional.empty(),
            PlayerMarkedPosition.validatedForLoad(staleInterior, interiors, exteriors));
        // Null lookup fail-closed drops the mark.
        assertFalse(PlayerMarkedPosition.isValidForLoad(interiorMark, null, exteriors));
        // Exterior validates by the grid derived from x/y: (9000, -100) is (1, -1).
        PlayerMarkedPosition.MarkedPosition exteriorMark =
            new PlayerMarkedPosition.MarkedPosition(9000f, -100f, 0f, 0f, "", "", false);
        assertTrue(PlayerMarkedPosition.isValidForLoad(exteriorMark, interiors, exteriors));
        assertFalse(PlayerMarkedPosition.isValidForLoad(
            exteriorMark, interiors, (gx, gy) -> gx == 0 && gy == 0));
        assertFalse(PlayerMarkedPosition.isValidForLoad(exteriorMark, interiors, null));
        assertFalse(PlayerMarkedPosition.isValidForLoad(null, interiors, exteriors));
    }
}
