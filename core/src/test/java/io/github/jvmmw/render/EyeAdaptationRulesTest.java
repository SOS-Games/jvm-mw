package io.github.jvmmw.render;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pure eye-adaptation exposure/smoothing checks, hand-computed from
 * the resolve.frag form {@code 1 - exp(-dt * speed)}. The GLSL tile
 * reduction and present multiply cannot run headless here (no GL
 * context in tests); EyeAdaptationRules.LUM_TILES and the Rec.709
 * weights are the contract both sides share (the shader hardcodes
 * the same tile count and weights).
 */
class EyeAdaptationRulesTest {
    private static final float KEY = 0.18f;
    private static final float LO = 0.35f;
    private static final float HI = 2.5f;

    @Test
    void luminanceUsesRec709Weights() {
        assertEquals(0.2126f, EyeAdaptationRules.luminance(1f, 0f, 0f), 1e-7f);
        assertEquals(0.7152f, EyeAdaptationRules.luminance(0f, 1f, 0f), 1e-7f);
        assertEquals(0.0722f, EyeAdaptationRules.luminance(0f, 0f, 1f), 1e-7f);
        // 0.2126 + 0.7152 + 0.0722 = 1.0000.
        assertEquals(1f, EyeAdaptationRules.luminance(1f, 1f, 1f), 1e-6f);
        assertEquals(0f, EyeAdaptationRules.luminance(0f, 0f, 0f));
        // Any non-finite channel reads as black.
        assertEquals(0f, EyeAdaptationRules.luminance(Float.NaN, 1f, 1f));
        assertEquals(0f, EyeAdaptationRules.luminance(1f, Float.POSITIVE_INFINITY, 1f));
    }

    @Test
    void averageTilesSkipsNonFinite() {
        assertEquals(0.25f, EyeAdaptationRules.averageTiles(new float[] {0.1f, 0.2f, 0.3f, 0.4f}), 1e-6f);
        assertEquals(0.2f, EyeAdaptationRules.averageTiles(new float[] {Float.NaN, 0.2f}), 1e-7f);
        assertEquals(0f, EyeAdaptationRules.averageTiles(new float[0]));
        assertEquals(0f, EyeAdaptationRules.averageTiles(null));
        assertEquals(0f, EyeAdaptationRules.averageTiles(new float[] {Float.NaN, Float.POSITIVE_INFINITY}));
    }

    @Test
    void targetExposureSteersMeanTowardKey() {
        // Full strength: key/avg clamped to [0.35, 2.5].
        assertEquals(1f, EyeAdaptationRules.targetExposure(0.18f, KEY, 1f, LO, HI), 1e-6f);
        assertEquals(2f, EyeAdaptationRules.targetExposure(0.09f, KEY, 1f, LO, HI), 1e-6f);
        assertEquals(0.5f, EyeAdaptationRules.targetExposure(0.36f, KEY, 1f, LO, HI), 1e-6f);
        // 0.18/0.045 = 4 clamps to 2.5; 0.18/0.72 = 0.25 clamps to 0.35.
        assertEquals(2.5f, EyeAdaptationRules.targetExposure(0.045f, KEY, 1f, LO, HI), 1e-6f);
        assertEquals(0.35f, EyeAdaptationRules.targetExposure(0.72f, KEY, 1f, LO, HI), 1e-6f);
    }

    @Test
    void targetExposureBlendsByStrength() {
        // Strength 0.5: 1 + 0.5 * (2 - 1) = 1.5 for avg 0.09.
        assertEquals(1.5f, EyeAdaptationRules.targetExposure(0.09f, KEY, 0.5f, LO, HI), 1e-6f);
        assertEquals(1f, EyeAdaptationRules.targetExposure(0.09f, KEY, 0f, LO, HI), 1e-6f);
        // Strength 0.5 at the clamps: 1 + 0.5 * (2.5 - 1) = 1.75,
        // 1 + 0.5 * (0.35 - 1) = 0.675.
        assertEquals(1.75f, EyeAdaptationRules.targetExposure(0.045f, KEY, 0.5f, LO, HI), 1e-6f);
        assertEquals(0.675f, EyeAdaptationRules.targetExposure(0.72f, KEY, 0.5f, LO, HI), 1e-6f);
        // Non-finite strength takes the 0.5 default.
        assertEquals(1.5f, EyeAdaptationRules.targetExposure(0.09f, KEY, Float.NaN, LO, HI), 1e-6f);
    }

    @Test
    void targetExposureBlackAndNonFiniteFailOpen() {
        // Black/negative floor at the epsilon: ratio far past the cap.
        assertEquals(2.5f, EyeAdaptationRules.targetExposure(0f, KEY, 1f, LO, HI), 1e-6f);
        assertEquals(2.5f, EyeAdaptationRules.targetExposure(-1f, KEY, 1f, LO, HI), 1e-6f);
        assertEquals(2.5f, EyeAdaptationRules.targetExposure(0.004f, KEY, 1f, LO, HI), 1e-6f);
        // Non-finite average fails open to no change.
        assertEquals(1f, EyeAdaptationRules.targetExposure(Float.NaN, KEY, 1f, LO, HI));
        assertEquals(1f, EyeAdaptationRules.targetExposure(Float.POSITIVE_INFINITY, KEY, 1f, LO, HI));
        // Non-finite key/limits take their defaults (0.18 / 0.35 / 2.5).
        assertEquals(2f, EyeAdaptationRules.targetExposure(0.09f, Float.NaN, 1f, LO, HI), 1e-6f);
        assertEquals(2.5f, EyeAdaptationRules.targetExposure(0.045f, KEY, 1f, Float.NaN, Float.NaN), 1e-6f);
    }

    @Test
    void smoothingAlphaMatchesResolveForm() {
        // 1 - exp(-0.1 * 0.9) = 1 - exp(-0.09) = 0.0860688.
        assertEquals(0.0860688f, EyeAdaptationRules.smoothingAlpha(0.1f, 0.9f), 1e-4f);
        // 1 - exp(-0.1 * 5) = 1 - exp(-0.5) = 0.3934693.
        assertEquals(0.3934693f, EyeAdaptationRules.smoothingAlpha(0.1f, 5f), 1e-4f);
        assertEquals(0f, EyeAdaptationRules.smoothingAlpha(0f, 0.9f));
        // Non-finite/negative dt moves nothing.
        assertEquals(0f, EyeAdaptationRules.smoothingAlpha(Float.NaN, 0.9f));
        assertEquals(0f, EyeAdaptationRules.smoothingAlpha(-1f, 0.9f));
        // dt clamps to 0.25: 1 - exp(-0.25 * 0.9) = 1 - exp(-0.225) = 0.2014838.
        assertEquals(0.2014838f, EyeAdaptationRules.smoothingAlpha(10f, 0.9f), 1e-4f);
        // Non-finite speed takes the 0.9 default.
        assertEquals(0.0860688f, EyeAdaptationRules.smoothingAlpha(0.1f, Float.NaN), 1e-4f);
    }

    @Test
    void smoothExposureMovesAtAttackAndReleaseRates() {
        // Rising (attack, rate 5): 1 + (2 - 1) * (1 - exp(-0.5)) = 1.3934693.
        assertEquals(1.3934693f,
            EyeAdaptationRules.smoothExposure(1f, 2f, 0.1f, 5f, 0.9f, LO, HI), 1e-4f);
        // Falling (release, rate 0.9): 2 + (1 - 2) * 0.0860688 = 1.9139312.
        assertEquals(1.9139312f,
            EyeAdaptationRules.smoothExposure(2f, 1f, 0.1f, 5f, 0.9f, LO, HI), 1e-4f);
        // Single-rate overload uses the same speed both ways.
        assertEquals(1.0860688f,
            EyeAdaptationRules.smoothExposure(1f, 2f, 0.1f, 0.9f, LO, HI), 1e-4f);
        // Zero dt holds position exactly.
        assertEquals(1.25f, EyeAdaptationRules.smoothExposure(1.25f, 2f, 0f, 0.9f, LO, HI));
    }

    @Test
    void smoothExposureSanitizesAndClamps() {
        // Non-finite current/target sanitize to 1.0 first.
        assertEquals(1.0860688f,
            EyeAdaptationRules.smoothExposure(Float.NaN, 2f, 0.1f, 0.9f, LO, HI), 1e-4f);
        assertEquals(1.9139312f,
            EyeAdaptationRules.smoothExposure(2f, Float.NaN, 0.1f, 0.9f, LO, HI), 1e-4f);
        // Target 100 sanitizes to the 2.5 cap; dt 10 clamps to 0.25 at
        // speed 10: alpha = 1 - exp(-2.5) = 0.9179150,
        // result = 1 + 1.5 * 0.9179150 = 2.3768725.
        assertEquals(2.3768725f,
            EyeAdaptationRules.smoothExposure(1f, 100f, 10f, 10f, LO, HI), 1e-4f);
        assertTrue(EyeAdaptationRules.smoothExposure(1f, 100f, 10f, 10f, LO, HI) <= HI);
        // Equal current/target stays put at any dt.
        assertEquals(1.5f, EyeAdaptationRules.smoothExposure(1.5f, 1.5f, 0.1f, 0.9f, LO, HI));
    }

    @Test
    void sanitizeExposureClampsToLimits() {
        assertEquals(1f, EyeAdaptationRules.sanitizeExposure(1f, LO, HI));
        assertEquals(2.5f, EyeAdaptationRules.sanitizeExposure(100f, LO, HI));
        assertEquals(0.35f, EyeAdaptationRules.sanitizeExposure(0.01f, LO, HI));
        assertEquals(1f, EyeAdaptationRules.sanitizeExposure(Float.NaN, LO, HI));
        assertEquals(1f, EyeAdaptationRules.sanitizeExposure(Float.POSITIVE_INFINITY, LO, HI));
        // Non-finite limits take defaults 0.35 / 2.5.
        assertEquals(2.5f, EyeAdaptationRules.sanitizeExposure(100f, Float.NaN, Float.NaN));
    }

    @Test
    void clampsTakeDefaultsOnNonFinite() {
        assertEquals(EyeAdaptationRules.DEFAULT_SPEED, EyeAdaptationRules.clampSpeed(0.9f));
        assertEquals(EyeAdaptationRules.MIN_SPEED, EyeAdaptationRules.clampSpeed(0f));
        assertEquals(EyeAdaptationRules.MAX_SPEED, EyeAdaptationRules.clampSpeed(99f));
        assertEquals(EyeAdaptationRules.DEFAULT_SPEED, EyeAdaptationRules.clampSpeed(Float.NaN));
        assertEquals(EyeAdaptationRules.DEFAULT_SPEED,
            EyeAdaptationRules.clampSpeed(Float.POSITIVE_INFINITY));

        assertEquals(EyeAdaptationRules.DEFAULT_STRENGTH, EyeAdaptationRules.clampStrength(0.5f));
        assertEquals(EyeAdaptationRules.MIN_STRENGTH, EyeAdaptationRules.clampStrength(-1f));
        assertEquals(EyeAdaptationRules.MAX_STRENGTH, EyeAdaptationRules.clampStrength(99f));
        assertEquals(EyeAdaptationRules.DEFAULT_STRENGTH, EyeAdaptationRules.clampStrength(Float.NaN));

        assertEquals(EyeAdaptationRules.DEFAULT_KEY_LUMINANCE,
            EyeAdaptationRules.clampKeyLuminance(0.18f));
        assertEquals(EyeAdaptationRules.MIN_KEY_LUMINANCE, EyeAdaptationRules.clampKeyLuminance(0f));
        assertEquals(EyeAdaptationRules.MAX_KEY_LUMINANCE, EyeAdaptationRules.clampKeyLuminance(99f));
        assertEquals(EyeAdaptationRules.DEFAULT_KEY_LUMINANCE,
            EyeAdaptationRules.clampKeyLuminance(Float.NaN));

        assertEquals(EyeAdaptationRules.DEFAULT_MIN_EXPOSURE, EyeAdaptationRules.clampMinExposure(0.35f));
        assertEquals(EyeAdaptationRules.ABS_MIN_EXPOSURE, EyeAdaptationRules.clampMinExposure(0f));
        assertEquals(1f, EyeAdaptationRules.clampMinExposure(99f));
        assertEquals(EyeAdaptationRules.DEFAULT_MIN_EXPOSURE,
            EyeAdaptationRules.clampMinExposure(Float.NaN));

        assertEquals(EyeAdaptationRules.DEFAULT_MAX_EXPOSURE, EyeAdaptationRules.clampMaxExposure(2.5f));
        assertEquals(1f, EyeAdaptationRules.clampMaxExposure(0f));
        assertEquals(EyeAdaptationRules.ABS_MAX_EXPOSURE, EyeAdaptationRules.clampMaxExposure(99f));
        assertEquals(EyeAdaptationRules.DEFAULT_MAX_EXPOSURE,
            EyeAdaptationRules.clampMaxExposure(Float.NaN));
    }

    @Test
    void clampDtFloorsAndCaps() {
        assertEquals(0.1f, EyeAdaptationRules.clampDt(0.1f));
        assertEquals(0f, EyeAdaptationRules.clampDt(-1f));
        assertEquals(0f, EyeAdaptationRules.clampDt(Float.NaN));
        assertEquals(0f, EyeAdaptationRules.clampDt(Float.POSITIVE_INFINITY));
        assertEquals(EyeAdaptationRules.MAX_DT, EyeAdaptationRules.clampDt(10f));
    }
}
