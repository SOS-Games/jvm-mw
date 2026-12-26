package io.github.jvmmw.render;

/**
 * Pure bloom constants and math (no GL), so the threshold semantics,
 * the blur weights, and the clamp ranges are testable headless.
 * {@link ForwardRenderer} uploads {@link #blurWeights()} into the blur
 * program and reads the threshold, strength, and clamp uniforms per
 * frame.
 *
 * <p>Shape follows the pin's post-stack bloom shader
 * (files/data/shaders/bloomlinear.omwfx @ f4bec41): bright pixels over
 * a mean-luminance threshold are gamma-expanded, blurred, clamped by
 * luma, scaled by strength, and added. This port's scene target is
 * LDR, so the adaptation runs at half resolution (upstream renders
 * {@code rgb16f} targets at quarter resolution, bloomlinear.omwfx:
 * 94-125), uses a fixed 5-tap gaussian (upstream sizes the kernel from
 * uRadius per pixel, bloomlinear.omwfx:144-190), omits the sky factor
 * (bloomlinear.omwfx:135-136; the plain present path has no depth tap
 * to detect sky with), and adds in gamma space instead of adding in
 * linear light and re-encoding (bloomlinear.omwfx:210-213). Defaults
 * and ranges are the upstream shader defaults (bloomlinear.omwfx:1-48
 * @ f4bec41).
 */
public final class BloomRules {
    /** Separable blur taps per axis (offsets -2..2). */
    public static final int BLUR_TAPS = 5;
    /** Gamma the bright pass expands by and the add pass re-encodes by. */
    public static final float GAMMA = 2.2f;
    /** Default mean-luminance threshold (uThreshold default 0.35). */
    public static final float DEFAULT_THRESHOLD = 0.35f;
    /** Smallest accepted threshold. */
    public static final float MIN_THRESHOLD = 0f;
    /** Largest accepted threshold. */
    public static final float MAX_THRESHOLD = 1f;
    /** Default add strength (uStrength default 0.25). */
    public static final float DEFAULT_STRENGTH = 0.25f;
    /** Smallest accepted strength (0 = no bloom added). */
    public static final float MIN_STRENGTH = 0f;
    /** Largest accepted strength. */
    public static final float MAX_STRENGTH = 1f;
    /** Default bloom luma clamp (uClamp default 1.0). */
    public static final float DEFAULT_CLAMP = 1f;
    /** Smallest accepted clamp (0 = nothing added). */
    public static final float MIN_CLAMP = 0f;
    /** Largest accepted clamp. */
    public static final float MAX_CLAMP = 1f;

    private BloomRules() {
    }

    /**
     * The {@link #BLUR_TAPS} gaussian weights for offsets -2..2:
     * {@code exp(-x*x/2)} normalized to sum 1 (sigma 1). The shader
     * renormalizes by the tap sum as well, so a future weight change
     * stays safe.
     */
    public static float[] blurWeights() {
        float[] out = new float[BLUR_TAPS];
        float sum = 0f;
        for (int i = 0; i < BLUR_TAPS; i++) {
            float x = i - (BLUR_TAPS - 1) / 2f;
            out[i] = (float) Math.exp(-x * x / 2f);
            sum += out[i];
        }
        for (int i = 0; i < BLUR_TAPS; i++) {
            out[i] /= sum;
        }
        return out;
    }

    /**
     * Bright-pass factor for one pixel, mirroring the upstream cutoff
     * (bloomlinear.omwfx:138 @ f4bec41): 0 below the threshold mean
     * luminance, 1 at or above it. The threshold is clamped first, so
     * a threshold of 0 passes every pixel.
     */
    public static float brightFactor(float meanLuminance, float threshold) {
        return meanLuminance < clampThreshold(threshold) ? 0f : 1f;
    }

    /**
     * Luma-clamp scale for the add pass, mirroring the upstream clamp
     * (bloomlinear.omwfx:203-207 @ f4bec41): 0 when the clamp is 0,
     * {@code clamp / luma} when the bloom luma exceeds the clamp, else
     * 1. The clamp is clamped first.
     */
    public static float clampLumaScale(float luma, float clamp) {
        float c = clampClamp(clamp);
        if (c <= 0f) {
            return 0f;
        }
        return luma > c ? c / luma : 1f;
    }

    /** Half-resolution size for one axis, at least 1. */
    public static int halfSize(int dim) {
        return Math.max(1, dim / 2);
    }

    /** Threshold clamped to [{@link #MIN_THRESHOLD}, {@link #MAX_THRESHOLD}]; non-finite takes the default. */
    public static float clampThreshold(float threshold) {
        if (!Float.isFinite(threshold)) {
            return DEFAULT_THRESHOLD;
        }
        return Math.max(MIN_THRESHOLD, Math.min(MAX_THRESHOLD, threshold));
    }

    /** Strength clamped to [{@link #MIN_STRENGTH}, {@link #MAX_STRENGTH}]; non-finite takes the default. */
    public static float clampStrength(float strength) {
        if (!Float.isFinite(strength)) {
            return DEFAULT_STRENGTH;
        }
        return Math.max(MIN_STRENGTH, Math.min(MAX_STRENGTH, strength));
    }

    /** Clamp clamped to [{@link #MIN_CLAMP}, {@link #MAX_CLAMP}]; non-finite takes the default. */
    public static float clampClamp(float clamp) {
        if (!Float.isFinite(clamp)) {
            return DEFAULT_CLAMP;
        }
        return Math.max(MIN_CLAMP, Math.min(MAX_CLAMP, clamp));
    }
}
