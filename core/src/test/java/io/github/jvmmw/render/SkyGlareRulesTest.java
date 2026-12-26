package io.github.jvmmw.render;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Sun glare fade maths (apps/openmw/mwrender/skyutil.cpp:180-225 and
 * 260-268 @ f4bec41): the angle factor runs 1 at the sun to 0 at the
 * fallback angle max (files/openmw.cfg:227-229 @ f4bec41, 30 degrees
 * and glare max 0.5), every other factor multiplies through, and the
 * flash remaps its visible ratio onto scale and dimming bands.
 */
class SkyGlareRulesTest {

    private static final float MAX_RAD = (float) Math.toRadians(30f);

    @Test
    void angleFactorIsOneAtSunAndZeroAtMax() {
        assertEquals(1f, SkyGlareRules.angleFactor(0f, MAX_RAD), 1e-6f);
        assertEquals(0f, SkyGlareRules.angleFactor(MAX_RAD, MAX_RAD), 1e-6f);
        assertEquals(0.5f, SkyGlareRules.angleFactor(MAX_RAD * 0.5f, MAX_RAD), 1e-6f);
    }

    @Test
    void angleFactorStaysZeroBeyondMax() {
        assertEquals(0f, SkyGlareRules.angleFactor(MAX_RAD * 2f, MAX_RAD), 1e-6f);
        assertEquals(0f, SkyGlareRules.angleFactor((float) Math.PI, MAX_RAD), 1e-6f);
    }

    @Test
    void angleFactorGuardsDegenerateInputs() {
        // Zero or NaN max and NaN angle keep the glare off, never NaN.
        assertEquals(0f, SkyGlareRules.angleFactor(0f, 0f), 1e-6f);
        assertEquals(0f, SkyGlareRules.angleFactor(0f, -1f), 1e-6f);
        assertEquals(0f, SkyGlareRules.angleFactor(0f, Float.NaN), 1e-6f);
        assertEquals(0f, SkyGlareRules.angleFactor(Float.NaN, MAX_RAD), 1e-6f);
        // A negative angle reads as looking at the sun.
        assertEquals(1f, SkyGlareRules.angleFactor(-0.25f, MAX_RAD), 1e-6f);
    }

    @Test
    void glareFadeAtSunWithDefaultsIsGlareMax() {
        // Fallback defaults (openmw.cfg:227-228 @ f4bec41): 0.5 max.
        assertEquals(0.5f, SkyGlareRules.glareFade(0f, 1f, 1f, 1f), 1e-6f);
        assertEquals(0f, SkyGlareRules.glareFade(MAX_RAD, 1f, 1f, 1f), 1e-6f);
    }

    @Test
    void glareFadeMultipliesEveryFactor() {
        // Half angle (factor 0.5) * 0.5 max * 0.8 tod * 0.5 view * 0.5 ratio = 0.05.
        assertEquals(0.05f, SkyGlareRules.glareFade(MAX_RAD * 0.5f, 0.8f, 0.5f, 0.5f), 1e-6f);
        assertEquals(0.25f, SkyGlareRules.glareFade(0f, MAX_RAD, 0.5f, 0.5f, 1f, 1f), 1e-6f);
    }

    @Test
    void glareFadeZeroFactorsStayZero() {
        assertEquals(0f, SkyGlareRules.glareFade(0f, 0f, 1f, 1f), 1e-6f);
        assertEquals(0f, SkyGlareRules.glareFade(0f, 1f, 0f, 1f), 1e-6f);
        assertEquals(0f, SkyGlareRules.glareFade(0f, 1f, 1f, 0f), 1e-6f);
        assertEquals(0f, SkyGlareRules.glareFade(Float.NaN, 1f, 1f, 1f), 1e-6f);
    }

    @Test
    void angleBetweenSpansParallelToOpposite() {
        assertEquals(0f, SkyGlareRules.angleBetween(0f, 0f, -1f, 0f, 0f, -2f), 1e-6f);
        assertEquals((float) (Math.PI / 2), SkyGlareRules.angleBetween(0f, 0f, -1f, 1f, 0f, 0f), 1e-6f);
        assertEquals((float) Math.PI, SkyGlareRules.angleBetween(0f, 0f, -1f, 0f, 0f, 3f), 1e-6f);
        // A zero-length input reads as fully turned away (glare off).
        assertEquals((float) Math.PI, SkyGlareRules.angleBetween(0f, 0f, 0f, 0f, 0f, -1f), 1e-6f);
        // Unnormalized parallel inputs still give ~zero (acos near 1
        // amplifies float error; upstream has the same behaviour).
        assertEquals(0f, SkyGlareRules.angleBetween(2f, 4f, 6f, 1f, 2f, 3f), 1e-3f);
    }

    @Test
    void glareColorDoublesAndClampsLikeUpstream() {
        // Default 222,095,039 (openmw.cfg:229 @ f4bec41): only red clamps.
        float[] rgb = SkyGlareRules.glareColor(222f / 255f, 95f / 255f, 39f / 255f);
        assertEquals(1f, rgb[0], 1e-6f);
        assertEquals(190f / 255f, rgb[1], 1e-6f);
        assertEquals(78f / 255f, rgb[2], 1e-6f);
        assertEquals(0.2f, SkyGlareRules.glareColor(0.1f, 0f, -1f)[0], 1e-6f);
        float[] fallback = SkyGlareRules.glareColor();
        assertEquals(3, fallback.length);
        for (float channel : fallback) {
            assertTrue(channel >= 0f && channel <= 1f, "channel in range");
        }
    }

    @Test
    void flashScaleRemapsVisibleBands() {
        // skyutil.cpp:180-204 @ f4bec41: hidden at 0, shrinks below the
        // 0.1 threshold, remaps 0.1..1 onto 0.64..1, full at 1.
        assertEquals(0f, SkyGlareRules.flashScale(0f), 1e-6f);
        assertEquals(0f, SkyGlareRules.flashScale(-0.5f), 1e-6f);
        assertEquals(0.05f, SkyGlareRules.flashScale(0.05f), 1e-6f);
        assertEquals(0.64f, SkyGlareRules.flashScale(0.1f), 1e-6f);
        assertEquals(0.8f, SkyGlareRules.flashScale(0.5f), 1e-6f);
        assertEquals(1f, SkyGlareRules.flashScale(1f), 1e-6f);
        assertEquals(1f, SkyGlareRules.flashScale(2f), 1e-6f);
        assertEquals(1f, SkyGlareRules.flashScale(Float.NaN), 1e-6f);
    }

    @Test
    void sunglareWashPassConstantsMatchUpstream() {
        // PASS_SUN 4 / PASS_SUNGLARE 6 (files/shaders/lib/sky/passes.glsl:8,10 @ f4bec41).
        assertEquals(4, SkySun.PASS);
        assertEquals(6, SkySun.PASS_SUNGLARE);
        assertTrue(SkySun.PASS != SkySun.PASS_SUNGLARE, "wash must not reuse the flash pass");
    }

    @Test
    void sunglareWashFadeReuse() {
        // The post-present wash draws iff this fade is > 0 (upstream
        // culls at exactly 0, skyutil.cpp:270-274 @ f4bec41): full at
        // the sun (0.5 default max), off at the angle max.
        assertTrue(SkyGlareRules.glareFade(0f, 1f, 1f, 1f) > 0f);
        assertEquals(0f, SkyGlareRules.glareFade(MAX_RAD, 1f, 1f, 1f), 1e-6f);
        assertEquals(0f, SkyGlareRules.glareFade(0f, 1f, 1f, 0f), 1e-6f,
            "fully occluded sun: wash off, like the flash");
    }

    @Test
    void glareColorDefaultsExact() {
        // 222,095,039 doubled and clamped (skyutil.cpp:250-255 @ f4bec41):
        // (1, 190/255, 78/255).
        float[] rgb = SkyGlareRules.glareColor();
        assertEquals(1f, rgb[0], 1e-6f);
        assertEquals(190f / 255f, rgb[1], 1e-6f);
        assertEquals(78f / 255f, rgb[2], 1e-6f);
    }

    @Test
    void flashAlphaFactorDimsOnlyBelowThreshold() {
        // skyutil.cpp:182-189 @ f4bec41: 1 - (0.1 - ratio) / 0.1 in band.
        assertEquals(0f, SkyGlareRules.flashAlphaFactor(0f), 1e-6f);
        assertEquals(0.5f, SkyGlareRules.flashAlphaFactor(0.05f), 1e-6f);
        assertEquals(1f, SkyGlareRules.flashAlphaFactor(0.1f), 1e-6f);
        assertEquals(1f, SkyGlareRules.flashAlphaFactor(0.9f), 1e-6f);
        assertEquals(1f, SkyGlareRules.flashAlphaFactor(Float.NaN), 1e-6f);
    }
}
