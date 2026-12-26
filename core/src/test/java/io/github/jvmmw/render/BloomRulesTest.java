package io.github.jvmmw.render;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pure bloom weight/clamp checks. The GLSL itself cannot compile
 * headless here (no validator, no GL context in tests); the blur
 * shader hardcodes the same 5-tap count as {@link BloomRules#BLUR_TAPS}
 * and renormalizes by the tap sum.
 */
class BloomRulesTest {
    @Test
    void blurWeightsAreNormalizedGaussian() {
        // exp(-x*x/2) for x = -2..2 is
        // [0.135335, 0.606531, 1, 0.606531, 0.135335], sum 2.483732;
        // normalized by hand: 0.054489, 0.244201, 0.402620, ...
        float[] want = {0.054489f, 0.244201f, 0.402620f, 0.244201f, 0.054489f};
        float[] weights = BloomRules.blurWeights();
        assertEquals(BloomRules.BLUR_TAPS, weights.length);
        float sum = 0f;
        for (int i = 0; i < weights.length; i++) {
            assertEquals(want[i], weights[i], 1e-4f, "tap " + i);
            sum += weights[i];
        }
        assertEquals(1f, sum, 1e-6f, "weights sum to 1");
    }

    @Test
    void blurWeightsAreSymmetricAndPeakAtCenter() {
        float[] w = BloomRules.blurWeights();
        assertEquals(w[0], w[4], 1e-7f);
        assertEquals(w[1], w[3], 1e-7f);
        assertTrue(w[2] > w[1] && w[1] > w[0], "weights fall off from center");
    }

    @Test
    void brightFactorCutsBelowThreshold() {
        assertEquals(0f, BloomRules.brightFactor(0.34f, 0.35f));
        assertEquals(1f, BloomRules.brightFactor(0.35f, 0.35f));
        assertEquals(1f, BloomRules.brightFactor(0.9f, 0.35f));
        assertEquals(1f, BloomRules.brightFactor(0f, 0f));
        // Threshold clamps first: 2.0 to 1 (0.5 below), -1 to 0 (0 passes).
        assertEquals(0f, BloomRules.brightFactor(0.5f, 2f));
        assertEquals(1f, BloomRules.brightFactor(0.5f, -1f));
        // Non-finite threshold takes the 0.35 default.
        assertEquals(0f, BloomRules.brightFactor(0.2f, Float.NaN));
        assertEquals(1f, BloomRules.brightFactor(0.4f, Float.NaN));
    }

    @Test
    void clampLumaScaleHonorsClamp() {
        assertEquals(1f, BloomRules.clampLumaScale(0.5f, 1f));
        assertEquals(1f, BloomRules.clampLumaScale(1f, 1f));
        assertEquals(0.5f, BloomRules.clampLumaScale(2f, 1f));
        assertEquals(0.25f, BloomRules.clampLumaScale(2f, 0.5f));
        assertEquals(0f, BloomRules.clampLumaScale(0.5f, 0f));
        assertEquals(1f, BloomRules.clampLumaScale(0f, 0.5f));
        // Non-finite clamp takes the 1.0 default.
        assertEquals(0.5f, BloomRules.clampLumaScale(2f, Float.NaN));
    }

    @Test
    void halfSizeRoundsDownToAtLeastOne() {
        assertEquals(960, BloomRules.halfSize(1920));
        assertEquals(540, BloomRules.halfSize(1080));
        assertEquals(1, BloomRules.halfSize(3));
        assertEquals(1, BloomRules.halfSize(1));
        assertEquals(1, BloomRules.halfSize(0));
        assertEquals(1, BloomRules.halfSize(-4));
    }

    @Test
    void thresholdClampsToRange() {
        assertEquals(BloomRules.DEFAULT_THRESHOLD, BloomRules.clampThreshold(BloomRules.DEFAULT_THRESHOLD));
        assertEquals(BloomRules.MIN_THRESHOLD, BloomRules.clampThreshold(-1f));
        assertEquals(BloomRules.MAX_THRESHOLD, BloomRules.clampThreshold(99f));
        assertEquals(BloomRules.DEFAULT_THRESHOLD, BloomRules.clampThreshold(Float.NaN));
        assertEquals(BloomRules.DEFAULT_THRESHOLD, BloomRules.clampThreshold(Float.POSITIVE_INFINITY));
    }

    @Test
    void strengthClampsToRange() {
        assertEquals(BloomRules.DEFAULT_STRENGTH, BloomRules.clampStrength(BloomRules.DEFAULT_STRENGTH));
        assertEquals(BloomRules.MIN_STRENGTH, BloomRules.clampStrength(-1f));
        assertEquals(BloomRules.MAX_STRENGTH, BloomRules.clampStrength(99f));
        assertEquals(BloomRules.DEFAULT_STRENGTH, BloomRules.clampStrength(Float.NaN));
    }

    @Test
    void clampClampsToRange() {
        assertEquals(BloomRules.DEFAULT_CLAMP, BloomRules.clampClamp(BloomRules.DEFAULT_CLAMP));
        assertEquals(BloomRules.MIN_CLAMP, BloomRules.clampClamp(-1f));
        assertEquals(BloomRules.MAX_CLAMP, BloomRules.clampClamp(99f));
        assertEquals(BloomRules.DEFAULT_CLAMP, BloomRules.clampClamp(Float.NaN));
    }
}
