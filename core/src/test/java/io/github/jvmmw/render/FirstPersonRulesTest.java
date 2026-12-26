package io.github.jvmmw.render;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pure FP-pass decisions. The collect split and the depth-cleared draw
 * themselves are GL-bound (no ForwardRenderer test drives a GL context
 * headless), so this pins the clamp and routing choice they share.
 */
class FirstPersonRulesTest {
    @Test
    void fovClampsToRange() {
        assertEquals(FirstPersonRules.DEFAULT_FOV, FirstPersonRules.clampFov(FirstPersonRules.DEFAULT_FOV));
        assertEquals(FirstPersonRules.MIN_FOV, FirstPersonRules.clampFov(-50f));
        assertEquals(FirstPersonRules.MIN_FOV, FirstPersonRules.clampFov(0f));
        assertEquals(FirstPersonRules.MIN_FOV, FirstPersonRules.clampFov(FirstPersonRules.MIN_FOV));
        assertEquals(FirstPersonRules.MAX_FOV, FirstPersonRules.clampFov(FirstPersonRules.MAX_FOV));
        assertEquals(FirstPersonRules.MAX_FOV, FirstPersonRules.clampFov(1e9f));
        assertEquals(FirstPersonRules.DEFAULT_FOV, FirstPersonRules.clampFov(Float.NaN));
        assertEquals(FirstPersonRules.DEFAULT_FOV, FirstPersonRules.clampFov(Float.POSITIVE_INFINITY));
        assertEquals(FirstPersonRules.DEFAULT_FOV, FirstPersonRules.clampFov(Float.NEGATIVE_INFINITY));
        assertEquals(75f, FirstPersonRules.clampFov(75f), 0f);
    }

    @Test
    void separateOnlyForMainViewWhenPassOn() {
        assertTrue(FirstPersonRules.shouldSeparate(true, false));
        assertFalse(FirstPersonRules.shouldSeparate(true, true));
        assertFalse(FirstPersonRules.shouldSeparate(false, false));
        assertFalse(FirstPersonRules.shouldSeparate(false, true));
    }
}
