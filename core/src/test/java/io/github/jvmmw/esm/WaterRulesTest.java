/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** OpenMW worldimp.cpp:2095-2134 @ f4bec41 water medium queries. */
class WaterRulesTest {

    // Level -1, half extents 64 (full height 128): swimming tests
    // feet + 0.9*128 = feet + 115.2 against -1, strictly below.
    @Test
    void swimmingCases() {
        assertTrue(WaterRules.isSwimming(-200f, 64f, -1f, true));
        // Exactly at the level: -116.2 + 115.2 = -1.0, not below.
        assertFalse(WaterRules.isSwimming(-116.2f, 64f, -1f, true));
        assertTrue(WaterRules.isSwimming(-116.21f, 64f, -1f, true));
        // Feet below the level but the test point above it: dry.
        assertFalse(WaterRules.isSwimming(-10f, 64f, -1f, true));
    }

    // Wading tests feet + 0.25*128 = feet + 32: knee-deep reads
    // wading while swimming still reads dry (the canFight B2 case).
    @Test
    void wadingCases() {
        assertTrue(WaterRules.isWading(-40f, 64f, -1f, true));
        assertFalse(WaterRules.isSwimming(-40f, 64f, -1f, true));
        // -33 + 32 = -1.0, not strictly below.
        assertFalse(WaterRules.isWading(-33f, 64f, -1f, true));
        // Swimming always implies wading (0.25 < 0.9 test point).
        assertTrue(WaterRules.isWading(-200f, 64f, -1f, true));
    }

    // Submerged tests feet + 128/0.9 = feet + 142.2.. (the head point).
    @Test
    void submergedCases() {
        assertTrue(WaterRules.isSubmerged(-200f, 64f, -1f, true));
        assertFalse(WaterRules.isSubmerged(-140f, 64f, -1f, true));
    }

    // No water surface in the cell: every medium reads dry.
    @Test
    void noWaterCellCases() {
        assertFalse(WaterRules.isSwimming(-500f, 64f, -1f, false));
        assertFalse(WaterRules.isWading(-500f, 64f, -1f, false));
        assertFalse(WaterRules.isSubmerged(-500f, 64f, -1f, false));
        // Interior level 500 with the surface flag: feet 400 tests 515.2, dry.
        assertFalse(WaterRules.isSwimming(400f, 64f, 500f, true));
        assertTrue(WaterRules.isSwimming(300f, 64f, 500f, true));
    }

    // Slice 3 exit boost (Java DIFFERS: no upstream boost; reproduces the
    // stepper effect at the ledge band only). Defaults below: halfZ 64,
    // water -1, hasWater true, stepUp 34, groundOffset 1. Swim cap:
    // feet + 0.9*128 = feet + 115.2 < -1, i.e. feet < -116.2. Ledge band:
    // dest > feet + 34 + 1 + 4 = feet + 39, and dest <= water + 34 = 33.
    @Test
    void waterExitBoostCases() {
        // R1: feet -120 swimming (-120 + 115.2 = -4.8 < -1);
        // dest -60 > -120 + 39 = -81 and -60 <= 33.
        assertTrue(WaterRules.shouldWaterExitBoost(-120f, 64f, -1f, true, -60f, 10f, 0f, 34f, 1f));
        // R2: dest -90 not > -81: inside the tryStep band, no boost.
        assertFalse(WaterRules.shouldWaterExitBoost(-120f, 64f, -1f, true, -90f, 10f, 0f, 34f, 1f));
        // R3: dest 200 > 33: cliff top above the waterline, refused.
        assertFalse(WaterRules.shouldWaterExitBoost(-120f, 64f, -1f, true, 200f, 10f, 0f, 34f, 1f));
        // R4: dest -500 not > -81: seabed below the feet.
        assertFalse(WaterRules.shouldWaterExitBoost(-120f, 64f, -1f, true, -500f, 10f, 0f, 34f, 1f));
        // R5: feet -110 above the swim cap (-110 + 115.2 = 5.2, not < -1).
        assertFalse(WaterRules.shouldWaterExitBoost(-110f, 64f, -1f, true, -60f, 10f, 0f, 34f, 1f));
        // R6: dry cell, non-finite dest, and zero horizontal move each refuse.
        assertFalse(WaterRules.shouldWaterExitBoost(-120f, 64f, -1f, false, -60f, 10f, 0f, 34f, 1f));
        assertFalse(WaterRules.shouldWaterExitBoost(-120f, 64f, -1f, true, Float.NaN, 10f, 0f, 34f, 1f));
        assertFalse(WaterRules.shouldWaterExitBoost(-120f, 64f, -1f, true, -60f, 0f, 0f, 34f, 1f));
        // R7: dest = feet + 39 = -81 exactly; strict > fails (motor threshold).
        assertFalse(WaterRules.shouldWaterExitBoost(-120f, 64f, -1f, true, -81f, 10f, 0f, 34f, 1f));
        // R8: interior water 100: feet -30 swimming (-30 + 115.2 = 85.2 < 100);
        // dest 110 > -30 + 39 = 9 and 110 <= 100 + 34 = 134.
        assertTrue(WaterRules.shouldWaterExitBoost(-30f, 64f, 100f, true, 110f, 10f, 0f, 34f, 1f));
    }
}
