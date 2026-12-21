/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * OpenMW physicssystem.cpp:889-895, worldimp.cpp:2100-2103,
 * movementsolver.cpp:157-165,205-214 @ f4bec41 swim physics helpers.
 * Level -1, halfZ 64 (full height 128) throughout, so the swim level
 * is -1 - 2*64*0.9 = -1 - 115.2 = -116.2.
 */
class SwimRulesTest {

    // R1 physicssystem.cpp:889-895: level - 2*halfZ*fSwimHeightScale
    // = -1 - 2*64*0.9 = -1 - 115.2 = -116.2.
    @Test
    void swimLevelFeetCase() {
        assertEquals(-116.2f, SwimRules.swimLevelFeet(-1f, 64f), 1e-4f);
    }

    // R2 worldimp.cpp:2100-2103 via WaterRules.isSwimming: the test
    // point feet + 0.9*128 = feet + 115.2 sits strictly below -1.
    // -116.2 + 115.2 = -1.0, not below; -116.21 + 115.2 = -1.01, below.
    @Test
    void isSwimmingFeetCases() {
        assertFalse(SwimRules.isSwimmingFeet(-116.2f, 64f, -1f, true));
        assertTrue(SwimRules.isSwimmingFeet(-116.21f, 64f, -1f, true));
        // No water surface in the cell: dry at any depth.
        assertFalse(SwimRules.isSwimmingFeet(-500f, 64f, -1f, false));
    }

    // R3 movementsolver.cpp:208-214: a non-flier below the swim level
    // whose next feet z would pass it is clamped back to the level.
    @Test
    void clampNextFeetZCases() {
        // Breach rejected: from -200 (below -116.2) to -100 (above) clamps.
        assertEquals(-116.2f, SwimRules.clampNextFeetZ(-200f, -100f, -116.2f, false), 1e-6f);
        // Fliers pass through the level unclamped.
        assertEquals(-100f, SwimRules.clampNextFeetZ(-200f, -100f, -116.2f, true), 1e-6f);
        // Already above the level: unchanged.
        assertEquals(-30f, SwimRules.clampNextFeetZ(-50f, -30f, -116.2f, false), 1e-6f);
        // Rising but still below the level: unchanged.
        assertEquals(-150f, SwimRules.clampNextFeetZ(-200f, -150f, -116.2f, false), 1e-6f);
        // Strict boundary: next == level is not >, so unchanged (-116.2).
        assertEquals(-116.2f, SwimRules.clampNextFeetZ(-200f, -116.2f, -116.2f, false), 1e-6f);
    }

    // R4 movementsolver.cpp:157-160: inert upward intent below the
    // swim level floats at 25; every broken condition reads 0.
    @Test
    void floatVelocityZCases() {
        assertEquals(25f, SwimRules.floatVelocityZ(true, 1f, -200f, -116.2f), 1e-6f);
        assertEquals(0f, SwimRules.floatVelocityZ(false, 1f, -200f, -116.2f), 1e-6f);
        assertEquals(0f, SwimRules.floatVelocityZ(true, 0f, -200f, -116.2f), 1e-6f);
        // -50 is above the -116.2 level: no float velocity.
        assertEquals(0f, SwimRules.floatVelocityZ(true, 1f, -50f, -116.2f), 1e-6f);
    }

    // R5 movementsolver.cpp:161-165: forwardSpeed * sin(pitch).
    // sin(+pi/2) = 1 and sin(-pi/2) = -1, so 100 * (+/-1) = +/-100.
    @Test
    void pitchVerticalCases() {
        assertEquals(100f, SwimRules.pitchVertical(100f, (float) (Math.PI / 2)), 1e-3f);
        assertEquals(0f, SwimRules.pitchVertical(100f, 0f), 1e-3f);
        assertEquals(-100f, SwimRules.pitchVertical(100f, (float) (-Math.PI / 2)), 1e-3f);
    }
}
