/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.render;

import io.github.jvmmw.fallback.FallbackMap;

/**
 * Rain-on-water intensity: the {@code rainIntensity} uniform value for
 * the water shader (apps/openmw/mwrender/water.cpp:212-235,790-794 @
 * f4bec41), fed from the precipitation alpha exactly as
 * {@code RenderingManager::update} does (renderingmanager.cpp:657 @
 * f4bec41): the sky's precipitation alpha when rain ripples are
 * enabled for the supplying weather, else 0.
 * <p>
 * DIFFERS (underwater/interior): upstream zeroes nothing here — the
 * shader gate {@code rainIntensity > 0.01} (compatibility/water.frag:114
 * @ f4bec41) is the only cut, so ripples also stir the underside.
 * This port additionally returns 0 underwater and indoors, matching
 * the rain streaks (exterior, eye above the plane only); the shader
 * still clamps to [0, 1] itself (water.frag:115 @ f4bec41).
 * Pure logic, no GL: ForwardRenderer uploads the result per frame.
 */
public final class RainRipples {

    /**
     * Shader gate (water.frag:114 @ f4bec41): at or below this the
     * procedural ripple term is exactly zero. Applied here too so a
     * zero precip alpha uploads exactly 0.
     */
    public static final float INTENSITY_EPSILON = 0.01f;

    private RainRipples() {
    }

    /** Clamp to [0, 1] like the shader {@code clamp(rainIntensity, 0.0, 1.0)} (water.frag:115 @ f4bec41); NaN reads as 0. */
    public static float clamp01(float value) {
        if (Float.isNaN(value)) {
            return 0f;
        }
        if (value < 0f) {
            return 0f;
        }
        return Math.min(value, 1f);
    }

    /**
     * Whether the weather supplying precipitation may ripple the
     * surface (sky.cpp:510-522 @ f4bec41): rain weathers read
     * {@code Weather_Rain_Ripples} (files/openmw.cfg:232 @ f4bec41,
     * default on), snow reads {@code Weather_Snow_Ripples}
     * (openmw.cfg:257 @ f4bec41, default off); every other weather
     * has no rain node and never ripples. Pure overload for tests.
     */
    public static boolean enabledFor(int weather, boolean rainRipples, boolean snowRipples) {
        if (weather == WeatherState.RAIN || weather == WeatherState.THUNDERSTORM) {
            return rainRipples;
        }
        if (weather == WeatherState.SNOW) {
            return snowRipples;
        }
        return false;
    }

    /** Live-flag form: reads the two fallback keys (sky.cpp:256-257 @ f4bec41). */
    public static boolean enabledFor(int weather) {
        return enabledFor(weather,
                FallbackMap.shared().getBool("Weather_Rain_Ripples"),
                FallbackMap.shared().getBool("Weather_Snow_Ripples"));
    }

    /**
     * The uniform value: precipitation alpha clamped to [0, 1] when
     * ripples are enabled for the supplying weather, the cell is
     * exterior, and the eye is above the water plane; 0 otherwise
     * (renderingmanager.cpp:657 @ f4bec41 plus the gates above).
     * Monotonic non-decreasing in {@code precipAlpha}.
     */
    public static float intensity(float precipAlpha, boolean enabled, boolean exterior, boolean underwater) {
        if (!enabled || !exterior || underwater) {
            return 0f;
        }
        float clamped = clamp01(precipAlpha);
        return clamped <= INTENSITY_EPSILON ? 0f : clamped;
    }
}
