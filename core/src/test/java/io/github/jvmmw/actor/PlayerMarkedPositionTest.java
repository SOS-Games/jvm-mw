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
}
