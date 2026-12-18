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
}
