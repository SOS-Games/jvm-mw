package io.github.jvmmw.render;

/**
 * Pure eye-adaptation (auto-exposure) constants and math (no GL), so
 * the exposure curve, the attack/release smoothing, and the clamp
 * ranges are testable headless. {@link ForwardRenderer} estimates the
 * scene mean luminance per frame, maps it through
 * {@link #targetExposure}, smooths it with {@link #smoothExposure},
 * and uploads the result to the composite/present shaders.
 *
 * <p>Shape follows the pin's HDR post stack
 * (apps/openmw/mwrender/luminancecalculator.cpp @ f4bec41), adapted
 * to this LDR pipeline: upstream averages log luminance over mipmaps
 * (files/shaders/compatibility/luminance/luminance.frag:10-13
 * @ f4bec41), temporally resolves it with
 * {@code prev + (avg - prev) * (1 - exp(-dt * hdrExposureTime))}
 * (files/shaders/compatibility/luminance/resolve.frag:17 @ f4bec41),
 * and feeds the result to post passes as a texture
 * (apps/openmw/mwrender/pingpongcanvas.cpp:240-242 @ f4bec41). The
 * speed is the {@code auto exposure speed} setting (default 0.9,
 * files/settings-default.cfg:1276-1277 @ f4bec41; floor 0.0001,
 * components/settings/categories/postprocessing.hpp:23-24
 * @ f4bec41), documented there as having "no effect when HDR is not
 * being utilized" — this port has no HDR target, so the adapted
 * luminance becomes a plain exposure multiplier on the LDR present
 * instead of a scene-texture value for tonemapping passes. The
 * log encoding (files/shaders/lib/luminance/constants.glsl:4-8
 * @ f4bec41) is dropped: at LDR 0..1 the tile average is already
 * linear, so only the epsilon floor is kept.
 *
 * <p>Defaults and ranges are the upstream speed where one exists;
 * key luminance, strength, and the exposure limits are port choices
 * (the upstream tonemapping passes that consumed the adapted value
 * are not ported). Every entry point fails open: non-finite input
 * collapses to exposure 1.0 (no change), matching the bloom/ssao
 * "plain present" fallback in ForwardRenderer.
 */
public final class EyeAdaptationRules {
    /** Rec.709 luma weights, mirroring luminance.frag:10 @ f4bec41. */
    public static final float LUM_R = 0.2126f;
    public static final float LUM_G = 0.7152f;
    public static final float LUM_B = 0.0722f;
    /** Luminance floor, the upstream epsilon (constants.glsl:8 @ f4bec41). */
    public static final float EPSILON_LUMINANCE = 0.004f;
    /** Tiles per axis in the renderer's luminance reduction target. */
    public static final int LUM_TILES = 16;
    /** Default adaptation speed per second (auto exposure speed 0.9). */
    public static final float DEFAULT_SPEED = 0.9f;
    /** Smallest accepted speed (upstream sanitizer floor 0.0001). */
    public static final float MIN_SPEED = 0.0001f;
    /** Largest accepted speed; port cap so a typo cannot snap exposure. */
    public static final float MAX_SPEED = 10f;
    /** Default curve strength: 1 is the full key/avg exposure. */
    public static final float DEFAULT_STRENGTH = 0.5f;
    /** Smallest accepted strength (0 = exposure pinned to 1). */
    public static final float MIN_STRENGTH = 0f;
    /** Largest accepted strength. */
    public static final float MAX_STRENGTH = 1f;
    /** Default key luminance the exposure curve steers toward. */
    public static final float DEFAULT_KEY_LUMINANCE = 0.18f;
    /** Smallest accepted key luminance. */
    public static final float MIN_KEY_LUMINANCE = 0.01f;
    /** Largest accepted key luminance. */
    public static final float MAX_KEY_LUMINANCE = 1f;
    /** Default dimmest exposure limit (bright scenes). */
    public static final float DEFAULT_MIN_EXPOSURE = 0.35f;
    /** Default brightest exposure limit (dark scenes). */
    public static final float DEFAULT_MAX_EXPOSURE = 2.5f;
    /** Absolute floor for the dimmest limit parameter. */
    public static final float ABS_MIN_EXPOSURE = 0.05f;
    /** Absolute cap for the brightest limit parameter. */
    public static final float ABS_MAX_EXPOSURE = 8f;
    /** Largest frame dt the smoothing consumes; longer stalls clamp. */
    public static final float MAX_DT = 0.25f;

    private EyeAdaptationRules() {
    }

    /** Rec.709 luma of one pixel; any non-finite channel reads as 0. */
    public static float luminance(float r, float g, float b) {
        if (!Float.isFinite(r) || !Float.isFinite(g) || !Float.isFinite(b)) {
            return 0f;
        }
        return LUM_R * r + LUM_G * g + LUM_B * b;
    }

    /**
     * Mean of the finite tile luminances; null, empty, or all
     * non-finite reads as 0 (a black frame, which the curve maps to
     * the brightest limit).
     */
    public static float averageTiles(float[] tiles) {
        if (tiles == null || tiles.length == 0) {
            return 0f;
        }
        float sum = 0f;
        int n = 0;
        for (float tile : tiles) {
            if (Float.isFinite(tile)) {
                sum += tile;
                n++;
            }
        }
        return n == 0 ? 0f : sum / n;
    }

    /**
     * Exposure the curve wants for one frame's mean luminance:
     * {@code key / avg} clamped to the exposure limits, then blended
     * from 1.0 by strength (0 pins 1.0, 1 takes the clamped ratio).
     * A non-finite average fails open to 1.0; an average at or below
     * the epsilon floor (including negatives and true black) takes
     * the brightest limit. All parameters are clamped first, so a
     * non-finite parameter takes its default.
     */
    public static float targetExposure(float avgLuminance, float keyLuminance, float strength,
            float minExposure, float maxExposure) {
        if (!Float.isFinite(avgLuminance)) {
            return 1f;
        }
        float lo = clampMinExposure(minExposure);
        float hi = clampMaxExposure(maxExposure);
        float avg = Math.max(avgLuminance, EPSILON_LUMINANCE);
        float raw = clampKeyLuminance(keyLuminance) / avg;
        float clamped = Math.max(lo, Math.min(hi, raw));
        return 1f + clampStrength(strength) * (clamped - 1f);
    }

    /**
     * Temporal smoothing factor for one frame, mirroring resolve.frag:
     * {@code 1 - exp(-dt * speed)} with dt clamped to [0, {@link #MAX_DT}]
     * (non-finite or negative dt moves nothing) and speed clamped.
     */
    public static float smoothingAlpha(float dt, float speed) {
        return 1f - (float) Math.exp(-clampDt(dt) * clampSpeed(speed));
    }

    /**
     * Move the current exposure toward the target by one frame at the
     * given dt. The attack speed applies while the target sits above
     * the current exposure (scene got darker, exposure rises), the
     * release speed below it. Non-finite current/target sanitize to
     * 1.0, both clamp into the exposure limits, and the result is
     * clamped there too.
     */
    public static float smoothExposure(float current, float target, float dt,
            float attackSpeed, float releaseSpeed, float minExposure, float maxExposure) {
        float lo = clampMinExposure(minExposure);
        float hi = clampMaxExposure(maxExposure);
        float from = sanitizeExposure(current, lo, hi);
        float to = sanitizeExposure(target, lo, hi);
        float speed = to > from ? attackSpeed : releaseSpeed;
        float result = from + (to - from) * smoothingAlpha(dt, speed);
        return Math.max(lo, Math.min(hi, result));
    }

    /** Single-rate variant: one speed for attack and release. */
    public static float smoothExposure(float current, float target, float dt, float speed,
            float minExposure, float maxExposure) {
        return smoothExposure(current, target, dt, speed, speed, minExposure, maxExposure);
    }

    /** Exposure clamped to the (already clamped) limits; non-finite takes 1.0. */
    public static float sanitizeExposure(float exposure, float minExposure, float maxExposure) {
        float lo = clampMinExposure(minExposure);
        float hi = clampMaxExposure(maxExposure);
        if (!Float.isFinite(exposure)) {
            return 1f;
        }
        return Math.max(lo, Math.min(hi, exposure));
    }

    /** Speed clamped to [{@link #MIN_SPEED}, {@link #MAX_SPEED}]; non-finite takes the default. */
    public static float clampSpeed(float speed) {
        if (!Float.isFinite(speed)) {
            return DEFAULT_SPEED;
        }
        return Math.max(MIN_SPEED, Math.min(MAX_SPEED, speed));
    }

    /** Strength clamped to [{@link #MIN_STRENGTH}, {@link #MAX_STRENGTH}]; non-finite takes the default. */
    public static float clampStrength(float strength) {
        if (!Float.isFinite(strength)) {
            return DEFAULT_STRENGTH;
        }
        return Math.max(MIN_STRENGTH, Math.min(MAX_STRENGTH, strength));
    }

    /** Key luminance clamped to [{@link #MIN_KEY_LUMINANCE}, {@link #MAX_KEY_LUMINANCE}]; non-finite takes the default. */
    public static float clampKeyLuminance(float key) {
        if (!Float.isFinite(key)) {
            return DEFAULT_KEY_LUMINANCE;
        }
        return Math.max(MIN_KEY_LUMINANCE, Math.min(MAX_KEY_LUMINANCE, key));
    }

    /** Dimmest limit clamped to [{@link #ABS_MIN_EXPOSURE}, 1]; non-finite takes the default. */
    public static float clampMinExposure(float minExposure) {
        if (!Float.isFinite(minExposure)) {
            return DEFAULT_MIN_EXPOSURE;
        }
        return Math.max(ABS_MIN_EXPOSURE, Math.min(1f, minExposure));
    }

    /** Brightest limit clamped to [1, {@link #ABS_MAX_EXPOSURE}]; non-finite takes the default. */
    public static float clampMaxExposure(float maxExposure) {
        if (!Float.isFinite(maxExposure)) {
            return DEFAULT_MAX_EXPOSURE;
        }
        return Math.max(1f, Math.min(ABS_MAX_EXPOSURE, maxExposure));
    }

    /** Frame dt clamped to [0, {@link #MAX_DT}]; non-finite or negative reads as 0. */
    public static float clampDt(float dt) {
        if (!Float.isFinite(dt) || dt < 0f) {
            return 0f;
        }
        return Math.min(MAX_DT, dt);
    }
}
