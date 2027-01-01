package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Far-ring radius derivation ({@link EsmFile#farRadiusFor}): distant
 * tiles reach at most {@link EsmFile#FAR_RADIUS_CAP} cells out,
 * whatever the view distance asks for.
 */
class FarRadiusTest {

    @Test
    void farRingCapsAtFiveCells() {
        // Default-shape inputs: full radius 4, view distance 4 cells.
        assertEquals(5, EsmFile.farRadiusFor(4, 32768));
        // Large view distances still stop at the cap.
        assertEquals(5, EsmFile.farRadiusFor(4, 163840));
        assertEquals(5, EsmFile.farRadiusFor(2, 65536));
    }

    @Test
    void farRingTracksViewDistanceBelowCap() {
        assertEquals(3, EsmFile.farRadiusFor(2, 7168));
        assertEquals(4, EsmFile.farRadiusFor(2, 32768));
        assertEquals(5, EsmFile.farRadiusFor(2, 40960));
    }

    @Test
    void farRingStaysPastFullRadius() {
        // A full-detail radius past the cap keeps its far ring one out.
        assertEquals(8, EsmFile.farRadiusFor(7, 7168));
    }
}
