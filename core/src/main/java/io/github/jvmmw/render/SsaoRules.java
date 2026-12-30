package io.github.jvmmw.render;

import java.util.Random;

/**
 * Pure SSAO constants and kernel math (no GL), so the tap layout and the
 * clamp ranges are testable headless. {@link ForwardRenderer} uploads
 * {@link #kernel()} once into the SSAO program and reads the radius,
 * strength, and bias uniforms per frame.
 *
 * <p>The kernel holds {@link #KERNEL_TAPS} hemisphere directions in
 * tangent space (+Z along the surface normal), each scaled from 0.1 at
 * the first tap to 1.0 at the last so near taps cluster at the surface.
 * Directions come from a fixed-seed generator: the same taps every run,
 * no screenshot lottery.
 *
 * <p>Radius is in TES units. View space here is world units (centimetres
 * at Morrowind scale, so the 90-unit default reaches about 0.9 m, the
 * range fade in the shader runs to three radii (about 2.7 m at the
 * default), and the 240-unit cap allows roughly 2.4 m of reach).
 */
public final class SsaoRules {
    /** Hemisphere taps per pixel in the SSAO pass. */
    public static final int KERNEL_TAPS = 16;
    /** Default sample radius in TES units. */
    public static final float DEFAULT_RADIUS = 90f;
    /** Default occlusion strength: 1 takes the full tap average off. */
    public static final float DEFAULT_STRENGTH = 0.6f;
    /** Smallest accepted radius in TES units. */
    public static final float MIN_RADIUS = 1f;
    /** Largest accepted radius in TES units. */
    public static final float MAX_RADIUS = 240f;
    /** Smallest accepted strength (0 = no darkening). */
    public static final float MIN_STRENGTH = 0f;
    /** Largest accepted strength; the shader clamps the result to 0..1. */
    public static final float MAX_STRENGTH = 0.8f;
    /** Default range fade: credit reaches zero at this many radii of depth difference. */
    public static final float DEFAULT_FADE = 3f;
    /** Smallest accepted fade (in radii). */
    public static final float MIN_FADE = 1f;
    /** Largest accepted fade (in radii). */
    public static final float MAX_FADE = 6f;
    /**
     * Surface offset in TES units: a tap counts as occluded only when the
     * real surface sits at least this far in front of the tap point, so a
     * flat floor does not self-occlude.
     */
    public static final float BIAS = 2f;

    private SsaoRules() {
    }

    /**
     * The {@link #KERNEL_TAPS} hemisphere taps as {@code x,y,z} triples
     * (length {@code KERNEL_TAPS * 3}). Each tap's direction is unit
     * length with z &gt;= 0, scaled by {@code 0.1 + 0.9 * (i + 0.5) / taps},
     * so tap lengths grow monotonically from about 0.1 to about 1.
     */
    public static float[] kernel() {
        Random rng = new Random(0x5492245762L);
        float[] out = new float[KERNEL_TAPS * 3];
        for (int i = 0; i < KERNEL_TAPS; i++) {
            float x = rng.nextFloat() * 2f - 1f;
            float y = rng.nextFloat() * 2f - 1f;
            float z = rng.nextFloat();
            float len = (float) Math.sqrt(x * x + y * y + z * z);
            if (len < 1e-6f) {
                x = 0f;
                y = 0f;
                z = 1f;
                len = 1f;
            }
            float scale = 0.1f + 0.9f * ((i + 0.5f) / KERNEL_TAPS);
            out[i * 3] = x / len * scale;
            out[i * 3 + 1] = y / len * scale;
            out[i * 3 + 2] = z / len * scale;
        }
        return out;
    }

    /** Radius clamped to [{@link #MIN_RADIUS}, {@link #MAX_RADIUS}]; non-finite takes the default. */
    public static float clampRadius(float radius) {
        return clampRadius(radius, MAX_RADIUS);
    }

    /**
     * Radius clamped to [{@link #MIN_RADIUS}, {@code cap}] (the menu's
     * ssao radius max); non-finite radius takes the default, non-finite
     * or sub-minimum cap falls back to {@link #MAX_RADIUS}.
     */
    public static float clampRadius(float radius, float cap) {
        if (!Float.isFinite(radius)) {
            return DEFAULT_RADIUS;
        }
        float hi = Float.isFinite(cap) && cap >= MIN_RADIUS ? cap : MAX_RADIUS;
        return Math.max(MIN_RADIUS, Math.min(hi, radius));
    }

    /** Strength clamped to [{@link #MIN_STRENGTH}, {@link #MAX_STRENGTH}]; non-finite takes the default. */
    public static float clampStrength(float strength) {
        return clampStrength(strength, MAX_STRENGTH);
    }

    /**
     * Strength clamped to [{@link #MIN_STRENGTH}, {@code cap}] (the
     * menu's ssao strength max); non-finite strength takes the default,
     * non-finite or negative cap falls back to {@link #MAX_STRENGTH}.
     */
    /** Fade clamped to [{@link #MIN_FADE}, {@link #MAX_FADE}]; non-finite takes the default. */
    public static float clampFade(float fade) {
        if (!Float.isFinite(fade)) {
            return DEFAULT_FADE;
        }
        return Math.max(MIN_FADE, Math.min(MAX_FADE, fade));
    }

    public static float clampStrength(float strength, float cap) {
        if (!Float.isFinite(strength)) {
            return DEFAULT_STRENGTH;
        }
        float hi = Float.isFinite(cap) && cap >= MIN_STRENGTH ? cap : MAX_STRENGTH;
        return Math.max(MIN_STRENGTH, Math.min(hi, strength));
    }
}
