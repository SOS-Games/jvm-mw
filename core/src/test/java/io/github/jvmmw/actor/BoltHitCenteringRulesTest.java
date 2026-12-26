package io.github.jvmmw.actor;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BoltHitCenteringRulesTest {
    private static final float EPS = 0.001f;

    @Test
    void finiteHitPointIsUsableIncludingOrigin() {
        assertTrue(BoltHitCenteringRules.isUsableHitPoint(0f, 0f, 0f));
        assertTrue(BoltHitCenteringRules.isUsableHitPoint(100f, 130f, -50f));
        assertTrue(BoltHitCenteringRules.isUsableHitPoint(-100f, -0.5f, 50f));
    }

    @Test
    void nonFiniteHitPointIsMissing() {
        assertFalse(BoltHitCenteringRules.isUsableHitPoint(Float.NaN, 0f, 0f));
        assertFalse(BoltHitCenteringRules.isUsableHitPoint(0f, Float.NaN, 0f));
        assertFalse(BoltHitCenteringRules.isUsableHitPoint(0f, 0f, Float.NaN));
        assertFalse(BoltHitCenteringRules.isUsableHitPoint(Float.POSITIVE_INFINITY, 0f, 0f));
        assertFalse(BoltHitCenteringRules.isUsableHitPoint(0f, Float.NEGATIVE_INFINITY, 0f));
        assertFalse(BoltHitCenteringRules.isUsableHitPoint(0f, 0f, Float.POSITIVE_INFINITY));
    }

    @Test
    void usableHitCentersSplashOnHitPointInTesOrder() {
        float[] out = {9f, 9f, 9f};
        assertTrue(BoltHitCenteringRules.splashCenterTes(100f, 130f, -50f, 999f, 888f, 777f, out));
        assertEquals(100f, out[0], EPS);
        assertEquals(130f, out[1], EPS);
        assertEquals(50f, out[2], EPS);
    }

    @Test
    void originHitCentersSplashAtOriginNotFallback() {
        float[] out = {9f, 9f, 9f};
        assertTrue(BoltHitCenteringRules.splashCenterTes(0f, 0f, 0f, 200f, 64f, -300f, out));
        assertEquals(0f, out[0], EPS);
        assertEquals(0f, out[1], EPS);
        assertEquals(0f, out[2], EPS);
    }

    @Test
    void missingHitKeepsFallbackChestVerbatim() {
        float[] out = {9f, 9f, 9f};
        assertFalse(BoltHitCenteringRules.splashCenterTes(
            Float.NaN, Float.NaN, Float.NaN, 200f, 64f, -300f, out));
        assertEquals(200f, out[0], EPS);
        assertEquals(64f, out[1], EPS);
        assertEquals(-300f, out[2], EPS);
    }

    @Test
    void partlyMissingHitKeepsFallbackChestVerbatim() {
        float[] out = {9f, 9f, 9f};
        assertFalse(BoltHitCenteringRules.splashCenterTes(
            100f, Float.POSITIVE_INFINITY, -50f, 200f, 64f, -300f, out));
        assertEquals(200f, out[0], EPS);
        assertEquals(64f, out[1], EPS);
        assertEquals(-300f, out[2], EPS);
    }

    // combat.cpp:59-61 + spellcasting.hpp:39 @ f4bec41: a melee
    // when-strikes enchantment stamps the same mHitPosition a bolt
    // stamps (projectilemanager.cpp:598 @ f4bec41), and both explode
    // around it (spellcasting.cpp:96-97 @ f4bec41). The melee entry
    // is a delegate, so every input must match the bolt entry exactly.
    @Test
    void meleeEntryMatchesBoltEntryForUsableHit() {
        float[][] hits = {{100f, 130f, -50f}, {0f, 0f, 0f}, {-100f, -0.5f, 50f}};
        for (float[] hit : hits) {
            float[] boltOut = {9f, 9f, 9f};
            float[] meleeOut = {9f, 9f, 9f};
            boolean boltUsed = BoltHitCenteringRules.splashCenterTes(
                hit[0], hit[1], hit[2], 999f, 888f, 777f, boltOut);
            boolean meleeUsed = BoltHitCenteringRules.meleeSplashCenterTes(
                hit[0], hit[1], hit[2], 999f, 888f, 777f, meleeOut);
            assertTrue(meleeUsed);
            assertEquals(boltUsed, meleeUsed);
            assertEquals(boltOut[0], meleeOut[0], EPS);
            assertEquals(boltOut[1], meleeOut[1], EPS);
            assertEquals(boltOut[2], meleeOut[2], EPS);
            // GL (x, y, -z) converted to TES order (x, z-up, y).
            assertEquals(hit[0], meleeOut[0], EPS);
            assertEquals(hit[1], meleeOut[1], EPS);
            assertEquals(-hit[2], meleeOut[2], EPS);
        }
    }

    @Test
    void meleeEntryKeepsFallbackChestVerbatimWhenHitMissing() {
        float[] out = {9f, 9f, 9f};
        assertFalse(BoltHitCenteringRules.meleeSplashCenterTes(
            Float.NaN, Float.NaN, Float.NaN, 200f, 64f, -300f, out));
        assertEquals(200f, out[0], EPS);
        assertEquals(64f, out[1], EPS);
        assertEquals(-300f, out[2], EPS);

        float[] partialOut = {9f, 9f, 9f};
        assertFalse(BoltHitCenteringRules.meleeSplashCenterTes(
            100f, Float.POSITIVE_INFINITY, -50f, 200f, 64f, -300f, partialOut));
        assertEquals(200f, partialOut[0], EPS);
        assertEquals(64f, partialOut[1], EPS);
        assertEquals(-300f, partialOut[2], EPS);
    }

    @Test
    void meleeEntryBadOutputWritesNothing() {
        assertFalse(BoltHitCenteringRules.meleeSplashCenterTes(1f, 2f, 3f, 4f, 5f, 6f, null));
        float[] shortOut = {9f, 9f};
        assertFalse(BoltHitCenteringRules.meleeSplashCenterTes(1f, 2f, 3f, 4f, 5f, 6f, shortOut));
        assertEquals(9f, shortOut[0], EPS);
        assertEquals(9f, shortOut[1], EPS);
    }

    @Test
    void badOutputArrayWritesNothing() {
        assertFalse(BoltHitCenteringRules.splashCenterTes(1f, 2f, 3f, 4f, 5f, 6f, null));
        float[] shortOut = {9f, 9f};
        assertFalse(BoltHitCenteringRules.splashCenterTes(1f, 2f, 3f, 4f, 5f, 6f, shortOut));
        assertEquals(9f, shortOut[0], EPS);
        assertEquals(9f, shortOut[1], EPS);
    }
}
