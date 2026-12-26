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

    @Test
    void badOutputArrayWritesNothing() {
        assertFalse(BoltHitCenteringRules.splashCenterTes(1f, 2f, 3f, 4f, 5f, 6f, null));
        float[] shortOut = {9f, 9f};
        assertFalse(BoltHitCenteringRules.splashCenterTes(1f, 2f, 3f, 4f, 5f, 6f, shortOut));
        assertEquals(9f, shortOut[0], EPS);
        assertEquals(9f, shortOut[1], EPS);
    }
}
