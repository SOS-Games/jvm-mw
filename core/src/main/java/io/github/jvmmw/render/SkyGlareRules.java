package io.github.jvmmw.render;

import io.github.jvmmw.fallback.FallbackMap;

/**
 * Sun glare and sun flash fade maths, mirroring {@code SunGlareCallback}
 * and {@code SunFlashCallback} in
 * {@code apps/openmw/mwrender/skyutil.cpp} @ f4bec41.
 *
 * <p>The glare fade is
 * {@code angleFactor(angleToSun, Weather_Sun_Glare_Fader_Angle_Max)
 * * Weather_Sun_Glare_Fader_Max * timeOfDayFade * glareView
 * * visibleRatio} (skyutil.cpp:260-268 @ f4bec41), with the colour from
 * {@code Weather_Sun_Glare_Fader_Color} doubled and clamped like the
 * deliberate MW flaw upstream replicates (skyutil.cpp:246-255
 * @ f4bec41). Fallback defaults are
 * {@code files/openmw.cfg:227-229} @ f4bec41:
 * {@code Weather_Sun_Glare_Fader_Max,0.5},
 * {@code Weather_Sun_Glare_Fader_Angle_Max,30.0} degrees, and
 * {@code Weather_Sun_Glare_Fader_Color,222,095,039}.
 *
 * <p>DIFFERS from upstream in the degenerate inputs only: upstream
 * divides by the angle max and multiplies raw floats, so a zero max or
 * a NaN factor yields NaN. Here a non-positive or NaN angle max gives
 * an angle factor of 0, NaN fades read as 0, and results clamp to
 * 0..1. Every finite in-range input matches upstream exactly.
 */
public final class SkyGlareRules {
    /** {@code Weather_Sun_Glare_Fader_Max} default (openmw.cfg:227 @ f4bec41). */
    public static final float DEFAULT_GLARE_MAX = 0.5f;
    /** {@code Weather_Sun_Glare_Fader_Angle_Max} default, degrees (openmw.cfg:228 @ f4bec41). */
    public static final float DEFAULT_ANGLE_MAX_DEG = 30f;
    /** {@code Weather_Sun_Glare_Fader_Color} default red 222/255 (openmw.cfg:229 @ f4bec41). */
    public static final float DEFAULT_COLOR_R = 222f / 255f;
    /** {@code Weather_Sun_Glare_Fader_Color} default green 95/255 (openmw.cfg:229 @ f4bec41). */
    public static final float DEFAULT_COLOR_G = 95f / 255f;
    /** {@code Weather_Sun_Glare_Fader_Color} default blue 39/255 (openmw.cfg:229 @ f4bec41). */
    public static final float DEFAULT_COLOR_B = 39f / 255f;

    private SkyGlareRules() {
    }

    /**
     * {@code 1 - min(1, angle / maxAngle)} (skyutil.cpp:265 @ f4bec41).
     * Angle 0 (looking at the sun) gives 1, the max angle and beyond
     * give 0. A negative angle reads as 0; a non-positive or NaN max
     * gives 0 so the glare stays off instead of NaN.
     */
    public static float angleFactor(float angleRad, float maxAngleRad) {
        if (!(maxAngleRad > 0f) || Float.isNaN(angleRad)) {
            return 0f;
        }
        float angle = angleRad < 0f ? 0f : angleRad;
        float value = 1f - Math.min(1f, angle / maxAngleRad);
        return clamp01(value);
    }

    /**
     * Angle between camera forward and the sun direction in radians,
     * as {@code SunGlareCallback::getAngleToSunInRadians}
     * (skyutil.cpp:297-309 @ f4bec41): {@code acos} of the dot of the
     * two normalized vectors. A zero-length input gives
     * {@link Math#PI} (glare fully off) instead of upstream NaN.
     */
    public static float angleBetween(float forwardX, float forwardY, float forwardZ,
            float sunX, float sunY, float sunZ) {
        float fLen = (float) Math.sqrt(forwardX * forwardX + forwardY * forwardY
                + forwardZ * forwardZ);
        float sLen = (float) Math.sqrt(sunX * sunX + sunY * sunY + sunZ * sunZ);
        if (!(fLen > 0f) || !(sLen > 0f)) {
            return (float) Math.PI;
        }
        float dot = (forwardX * sunX + forwardY * sunY + forwardZ * sunZ) / (fLen * sLen);
        if (dot > 1f) {
            dot = 1f;
        } else if (dot < -1f) {
            dot = -1f;
        }
        return (float) Math.acos(dot);
    }

    /**
     * Pure glare fade core (skyutil.cpp:263-268 @ f4bec41):
     * {@code angleFactor(angle, maxAngle) * glareMax * timeOfDayFade
     * * glareView * visibleRatio}, clamped to 0..1. Any zero or NaN
     * factor gives 0.
     */
    public static float glareFade(float angleRad, float angleMaxRad, float glareMax,
            float timeOfDayFade, float glareView, float visibleRatio) {
        float fade = angleFactor(angleRad, angleMaxRad) * glareMax;
        fade *= timeOfDayFade * glareView * visibleRatio;
        return clamp01(fade);
    }

    /**
     * Glare fade with the fallback angle max and glare max
     * ({@code Weather_Sun_Glare_Fader_Angle_Max} degrees and
     * {@code Weather_Sun_Glare_Fader_Max}, skyutil.cpp:247-248 and
     * 263-268 @ f4bec41), falling back to the openmw.cfg defaults
     * when the keys are absent.
     *
     * <p>{@code timeOfDayFade} is the weather glare fade
     * ({@code WeatherManager::update} glareFade,
     * weather.cpp:885-894 @ f4bec41; {@code ClearCycle.glareFade(hour)}
     * in jvm-mw). {@code glareView} is the blended weather glare view
     * (sky.cpp:826-830 @ f4bec41) and {@code visibleRatio} the sun
     * occlusion ratio from {@link SunVisibility}.
     */
    public static float glareFade(float angleRad, float timeOfDayFade, float glareView,
            float visibleRatio) {
        float maxDeg = FallbackMap.f("Weather_Sun_Glare_Fader_Angle_Max", DEFAULT_ANGLE_MAX_DEG);
        float glareMax = FallbackMap.f("Weather_Sun_Glare_Fader_Max", DEFAULT_GLARE_MAX);
        float maxRad = (float) Math.toRadians(maxDeg);
        return glareFade(angleRad, maxRad, glareMax, timeOfDayFade, glareView, visibleRatio);
    }

    /**
     * Glare colour with the upstream MW flaw replicated: the fallback
     * colour times 2, each channel clamped to 1 (skyutil.cpp:250-255
     * @ f4bec41). With the default 222,95,039 only red clamps, so the
     * result is (1, 190/255, 78/255).
     */
    public static float[] glareColor(float red, float green, float blue) {
        return new float[] {
            clamp01(red * 2f),
            clamp01(green * 2f),
            clamp01(blue * 2f)
        };
    }

    /**
     * Glare colour from {@code Weather_Sun_Glare_Fader_Color}
     * (skyutil.cpp:246 @ f4bec41), defaulting to 222,095,039
     * (openmw.cfg:229 @ f4bec41) when the key is absent.
     */
    public static float[] glareColor() {
        float[] rgb = FallbackMap.color256("Weather_Sun_Glare_Fader_Color",
                new float[] {DEFAULT_COLOR_R, DEFAULT_COLOR_G, DEFAULT_COLOR_B});
        return glareColor(rgb[0], rgb[1], rgb[2]);
    }

    /**
     * Sun flash node scale from the visible ratio
     * ({@code SunFlashCallback}, skyutil.cpp:180-204 @ f4bec41):
     * ratio 0 hides the flash (scale 0, upstream skips the traverse),
     * below the 0.1 fade threshold the flash shrinks with the ratio,
     * between 0.1 and 1 it remaps onto 0.6..1
     * ({@code ratio * (1 - 0.6) + 0.6}, skyutil.cpp:193-194), and at 1
     * it is full size. NaN reads as 1 (unoccluded, fail-open).
     */
    public static float flashScale(float visibleRatio) {
        if (Float.isNaN(visibleRatio) || visibleRatio >= 1f) {
            return 1f;
        }
        if (visibleRatio <= 0f) {
            return 0f;
        }
        if (visibleRatio < 0.1f) {
            return visibleRatio;
        }
        return visibleRatio * 0.4f + 0.6f;
    }

    /**
     * Extra sun flash dimming below the 0.1 visible threshold
     * ({@code SunFlashCallback}, skyutil.cpp:182-189 @ f4bec41):
     * {@code 1 - (0.1 - ratio) / 0.1} inside the band, 1 at or above
     * it. The caller multiplies this by its glare view, as upstream
     * does ({@code fade * mGlareView}, skyutil.cpp:187). NaN reads
     * as 1 (unoccluded, fail-open).
     */
    public static float flashAlphaFactor(float visibleRatio) {
        if (Float.isNaN(visibleRatio) || visibleRatio >= 0.1f) {
            return 1f;
        }
        if (visibleRatio <= 0f) {
            return 0f;
        }
        return clamp01(1f - (0.1f - visibleRatio) / 0.1f);
    }

    private static float clamp01(float value) {
        if (Float.isNaN(value)) {
            return 0f;
        }
        if (value < 0f) {
            return 0f;
        }
        return value > 1f ? 1f : value;
    }
}
