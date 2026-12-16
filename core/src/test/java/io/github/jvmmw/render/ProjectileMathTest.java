package io.github.jvmmw.render;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Segment-versus-box fractions and the shooter ignore window (phase 82). */
class ProjectileMathTest {
    @Test
    void straightHitGivesEntryFraction() {
        float f = ProjectileMath.segmentAabbFraction(0, 0, 0, 10, 0, 0, 4, -1, -1, 6, 1, 1);
        assertEquals(0.4f, f, 1e-6f);
    }

    @Test
    void segmentAboveBoxMisses() {
        float f = ProjectileMath.segmentAabbFraction(0, 5, 0, 10, 5, 0, 4, -1, -1, 6, 1, 1);
        assertEquals(-1f, f, 0f);
    }

    @Test
    void segmentStartingInsideHitsAtZero() {
        float f = ProjectileMath.segmentAabbFraction(5, 0, 0, 10, 0, 0, 4, -1, -1, 6, 1, 1);
        assertEquals(0f, f, 0f);
    }

    @Test
    void negativeDirectionHitGivesEntryFraction() {
        float f = ProjectileMath.segmentAabbFraction(10, 0, 0, 0, 0, 0, 4, -1, -1, 6, 1, 1);
        assertEquals(0.4f, f, 1e-6f);
    }

    @Test
    void grazingAlongFaceHits() {
        float f = ProjectileMath.segmentAabbFraction(0, 1, 0, 10, 1, 0, 4, -1, -1, 6, 1, 1);
        assertEquals(0.4f, f, 1e-6f);
    }

    @Test
    void segmentStoppingShortMisses() {
        float f = ProjectileMath.segmentAabbFraction(0, 0, 0, 3, 0, 0, 4, -1, -1, 6, 1, 1);
        assertEquals(-1f, f, 0f);
    }

    @Test
    void ownerSkippedUntilIgnoreDistance() {
        assertTrue(ProjectileMath.ownerSkipped(0f));
        assertTrue(ProjectileMath.ownerSkipped(63.9f));
        assertFalse(ProjectileMath.ownerSkipped(64.0f));
        assertFalse(ProjectileMath.ownerSkipped(640f));
    }
}
