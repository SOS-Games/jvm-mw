package io.github.jvmmw.render;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pure SSAO kernel/clamp checks. The GLSL itself cannot compile headless
 * here (no validator, no GL context in tests); the shader hardcodes the
 * same 16-tap count as {@link SsaoRules#KERNEL_TAPS}.
 */
class SsaoRulesTest {
    @Test
    void kernelIsSixteenHemisphereTaps() {
        float[] kernel = SsaoRules.kernel();
        assertEquals(SsaoRules.KERNEL_TAPS * 3, kernel.length);
        for (int i = 0; i < SsaoRules.KERNEL_TAPS; i++) {
            float x = kernel[i * 3];
            float y = kernel[i * 3 + 1];
            float z = kernel[i * 3 + 2];
            assertTrue(z >= 0f, "tap " + i + " leaves the normal hemisphere");
            float len = (float) Math.sqrt(x * x + y * y + z * z);
            float want = 0.1f + 0.9f * ((i + 0.5f) / SsaoRules.KERNEL_TAPS);
            assertEquals(want, len, 1e-5f, "tap " + i + " length");
        }
    }

    @Test
    void kernelIsDeterministicAndGrowsOutward() {
        float[] first = SsaoRules.kernel();
        assertArrayEquals(first, SsaoRules.kernel());
        float prev = 0f;
        for (int i = 0; i < SsaoRules.KERNEL_TAPS; i++) {
            float x = first[i * 3];
            float y = first[i * 3 + 1];
            float z = first[i * 3 + 2];
            float len = (float) Math.sqrt(x * x + y * y + z * z);
            assertTrue(len >= prev, "tap lengths grow monotonically");
            prev = len;
        }
    }

    @Test
    void radiusClampsToRange() {
        assertEquals(SsaoRules.DEFAULT_RADIUS, SsaoRules.clampRadius(SsaoRules.DEFAULT_RADIUS));
        assertEquals(SsaoRules.MIN_RADIUS, SsaoRules.clampRadius(-50f));
        assertEquals(SsaoRules.MAX_RADIUS, SsaoRules.clampRadius(1e9f));
        assertEquals(SsaoRules.DEFAULT_RADIUS, SsaoRules.clampRadius(Float.NaN));
        assertEquals(SsaoRules.DEFAULT_RADIUS, SsaoRules.clampRadius(Float.POSITIVE_INFINITY));
    }

    @Test
    void radiusClampsToMenuCap() {
        assertEquals(120f, SsaoRules.clampRadius(120f, 480f));
        assertEquals(480f, SsaoRules.clampRadius(900f, 480f));
        assertEquals(SsaoRules.MIN_RADIUS, SsaoRules.clampRadius(-5f, 480f));
        assertEquals(SsaoRules.DEFAULT_RADIUS, SsaoRules.clampRadius(Float.NaN, 480f));
        assertEquals(30f, SsaoRules.clampRadius(120f, 30f));
    }

    @Test
    void strengthClampsToMenuCap() {
        assertEquals(0.9f, SsaoRules.clampStrength(0.9f, 1.5f));
        assertEquals(1.5f, SsaoRules.clampStrength(9f, 1.5f));
        assertEquals(SsaoRules.MIN_STRENGTH, SsaoRules.clampStrength(-1f, 1.5f));
        assertEquals(SsaoRules.DEFAULT_STRENGTH, SsaoRules.clampStrength(Float.NaN, 1.5f));
    }

    @Test
    void fadeClampsToRange() {
        assertEquals(SsaoRules.DEFAULT_FADE, SsaoRules.clampFade(SsaoRules.DEFAULT_FADE));
        assertEquals(SsaoRules.MIN_FADE, SsaoRules.clampFade(0f));
        assertEquals(SsaoRules.MAX_FADE, SsaoRules.clampFade(99f));
        assertEquals(SsaoRules.DEFAULT_FADE, SsaoRules.clampFade(Float.NaN));
    }

    @Test
    void strengthClampsToRange() {
        assertEquals(SsaoRules.DEFAULT_STRENGTH, SsaoRules.clampStrength(SsaoRules.DEFAULT_STRENGTH));
        assertEquals(SsaoRules.MIN_STRENGTH, SsaoRules.clampStrength(-1f));
        assertEquals(SsaoRules.MAX_STRENGTH, SsaoRules.clampStrength(99f));
        assertEquals(SsaoRules.DEFAULT_STRENGTH, SsaoRules.clampStrength(Float.NaN));
    }
}
