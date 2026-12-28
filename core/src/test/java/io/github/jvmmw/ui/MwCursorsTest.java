package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.WindowChrome;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * MwCursors.resizeCursorAt against the MW_Window border Pointer
 * bindings (openmw_windows.skin.xml @ f4bec41): TB_L/TB_R hresize,
 * TB_T/TB_B vresize, TB_TL/TB_BR dresize, TB_TR/TB_BL dresize2,
 * corner strips expanded 10px along each edge. Window 200x150,
 * scene2d coords (y up): edge zones are the outer 8px (outer 4px
 * border ring + inner ring at inset 4), corner zones reach 14px
 * along an edge. Expectations hand-derived per case.
 */
class MwCursorsTest {

    private static String at(float x, float y) {
        return MwCursors.resizeCursorAt(x, y, 200f, 150f);
    }

    // Straight edges, both rings: (4,75) outer left, (6,75) inner
    // left -> hresize; (196,75) right; (100,4) bottom and
    // (100,146) top -> vresize (TB_L/TB_R/TB_B/TB_T Pointers).
    @Test
    void straightEdges() {
        assertEquals("hresize", at(4f, 75f));
        assertEquals("hresize", at(6f, 75f));
        assertEquals("hresize", at(196f, 75f));
        assertEquals("vresize", at(100f, 4f));
        assertEquals("vresize", at(100f, 146f));
    }

    // Corners: TL (4,146) and BR (196,4) -> dresize; TR (196,146)
    // and BL (4,4) -> dresize2 (TB_TL/TB_BR vs TB_TR/TB_BL).
    @Test
    void corners() {
        assertEquals("dresize", at(4f, 146f));
        assertEquals("dresize", at(196f, 4f));
        assertEquals("dresize2", at(196f, 146f));
        assertEquals("dresize2", at(4f, 4f));
    }

    // Expanded corner strips reach 14px along an edge at edge
    // depth: (12,146) along the top from TL, (4,140) down the
    // left from TL -> dresize; (12,4) and (4,12) from BL ->
    // dresize2; (188,146) from TR -> dresize2. Past the strip the
    // straight-edge pointer returns: (20,4) -> vresize,
    // (4,20) -> hresize.
    @Test
    void expandedCornerStrips() {
        assertEquals("dresize", at(12f, 146f));
        assertEquals("dresize", at(4f, 140f));
        assertEquals("dresize2", at(12f, 4f));
        assertEquals("dresize2", at(4f, 12f));
        assertEquals("dresize2", at(188f, 146f));
        assertEquals("vresize", at(20f, 4f));
        assertEquals("hresize", at(4f, 20f));
    }

    // Interior and zone boundaries keep the current pointer
    // (null): centre, exactly 8px in on either axis, and the
    // diagonal notch (12,140) that is inside both 14px corner
    // reaches but in neither edge strip upstream.
    @Test
    void interiorAndBoundariesAreNull() {
        assertNull(at(100f, 75f));
        assertNull(at(8f, 75f));
        assertNull(at(192f, 75f));
        assertNull(at(12f, 140f));
    }

    // Engine-zone mapping (WindowChrome.Edge from zoneAt, same
    // 8px/14px geometry): LEFT/RIGHT hresize, TOP/BOTTOM vresize,
    // TOP_LEFT/BOTTOM_RIGHT dresize, TOP_RIGHT/BOTTOM_LEFT
    // dresize2; NONE and null keep the current pointer.
    @Test
    void cursorForZoneMapsEngineZones() {
        assertEquals("hresize", MwCursors.cursorForZone(WindowChrome.Edge.LEFT));
        assertEquals("hresize", MwCursors.cursorForZone(WindowChrome.Edge.RIGHT));
        assertEquals("vresize", MwCursors.cursorForZone(WindowChrome.Edge.TOP));
        assertEquals("vresize", MwCursors.cursorForZone(WindowChrome.Edge.BOTTOM));
        assertEquals("dresize", MwCursors.cursorForZone(WindowChrome.Edge.TOP_LEFT));
        assertEquals("dresize", MwCursors.cursorForZone(WindowChrome.Edge.BOTTOM_RIGHT));
        assertEquals("dresize2", MwCursors.cursorForZone(WindowChrome.Edge.TOP_RIGHT));
        assertEquals("dresize2", MwCursors.cursorForZone(WindowChrome.Edge.BOTTOM_LEFT));
        assertNull(MwCursors.cursorForZone(WindowChrome.Edge.NONE));
        assertNull(MwCursors.cursorForZone(null));
    }

    // Suppression: while an item drag is active every zone maps
    // to null so the caller leaves the drop_ground pointer
    // (DragAndDrop startDrag) untouched; inactive maps as above.
    @Test
    void cursorForZoneSuppressedWhileItemDragActive() {
        for (WindowChrome.Edge zone : WindowChrome.Edge.values()) {
            assertNull(MwCursors.cursorForZone(zone, true), zone.toString());
        }
        assertEquals("hresize", MwCursors.cursorForZone(WindowChrome.Edge.LEFT, false));
        assertEquals("dresize", MwCursors.cursorForZone(WindowChrome.Edge.TOP_LEFT, false));
        assertNull(MwCursors.cursorForZone(WindowChrome.Edge.NONE, false));
    }

    // The two routes agree: engine zoneAt -> cursorForZone gives
    // the same name as resizeCursorAt at the same points
    // (window 200x150, cases from the rows above).
    @Test
    void engineZonesAgreeWithResizeCursorAt() {
        float[][] points = {
            {4f, 75f}, {196f, 75f}, {100f, 4f}, {100f, 146f},
            {4f, 146f}, {196f, 4f}, {196f, 146f}, {4f, 4f},
            {12f, 146f}, {20f, 4f}, {4f, 20f},
            {100f, 75f}, {8f, 75f}, {12f, 140f},
        };
        for (float[] p : points) {
            assertEquals(at(p[0], p[1]),
                    MwCursors.cursorForZone(WindowChrome.zoneAt(p[0], p[1], 200f, 150f)),
                    "at (" + p[0] + "," + p[1] + ")");
        }
    }

    // Outside the window and degenerate sizes map to null.
    @Test
    void outsideAndDegenerateAreNull() {
        assertNull(at(-1f, 75f));
        assertNull(at(201f, 75f));
        assertNull(at(100f, -1f));
        assertNull(at(100f, 151f));
        assertNull(MwCursors.resizeCursorAt(4f, 4f, 0f, 150f));
        assertNull(MwCursors.resizeCursorAt(4f, 4f, 200f, 0f));
    }
}
