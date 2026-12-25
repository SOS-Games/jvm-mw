package io.github.jvmmw.render;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Rain-ripple intensity maths (renderingmanager.cpp:657,
 * sky.cpp:256-257,510-522, water.frag:114-115 @ f4bec41): precip
 * alpha clamped to [0, 1], gated by the supplying weather's
 * fallback flag, exterior only, eye above the plane only.
 */
class RainRipplesTest {

    @Test
    void precipZeroGivesZero() {
        assertEquals(0f, RainRipples.intensity(0f, true, true, false), 0f);
        // At/below the shader gate (water.frag:114) the term is zero.
        assertEquals(0f, RainRipples.intensity(RainRipples.INTENSITY_EPSILON, true, true, false), 0f);
        assertEquals(0f, RainRipples.clamp01(0f), 0f);
    }

    @Test
    void intensityMonotonicAndClamped() {
        float prev = -1f;
        for (float alpha = -0.5f; alpha <= 1.5001f; alpha += 0.05f) {
            float value = RainRipples.intensity(alpha, true, true, false);
            assertTrue(value >= 0f && value <= 1f, "alpha " + alpha + " -> " + value);
            assertTrue(value >= prev, "not monotonic at alpha " + alpha);
            prev = value;
        }
        // Full precip saturates at exactly 1; below zero stays 0.
        assertEquals(1f, RainRipples.intensity(1f, true, true, false), 0f);
        assertEquals(1f, RainRipples.intensity(2f, true, true, false), 0f);
        assertEquals(0f, RainRipples.intensity(-1f, true, true, false), 0f);
        // Mid alphas pass through unchanged (no curve upstream).
        assertEquals(0.5f, RainRipples.intensity(0.5f, true, true, false), 1e-6f);
        assertEquals(0f, RainRipples.intensity(Float.NaN, true, true, false), 0f);
    }

    @Test
    void underwaterDisables() {
        assertEquals(0f, RainRipples.intensity(1f, true, true, true), 0f);
    }

    @Test
    void interiorDisables() {
        assertEquals(0f, RainRipples.intensity(1f, true, false, false), 0f);
    }

    @Test
    void disabledFlagDisables() {
        assertEquals(0f, RainRipples.intensity(1f, false, true, false), 0f);
    }

    @Test
    void enabledForIsKeyedByWeatherKind() {
        // Rain weathers read Weather_Rain_Ripples (sky.cpp:515-517).
        assertTrue(RainRipples.enabledFor(WeatherState.RAIN, true, false));
        assertFalse(RainRipples.enabledFor(WeatherState.RAIN, false, true));
        assertTrue(RainRipples.enabledFor(WeatherState.THUNDERSTORM, true, false));
        assertFalse(RainRipples.enabledFor(WeatherState.THUNDERSTORM, false, false));
        // Snow reads Weather_Snow_Ripples (sky.cpp:518-520).
        assertTrue(RainRipples.enabledFor(WeatherState.SNOW, false, true));
        assertFalse(RainRipples.enabledFor(WeatherState.SNOW, true, false));
        // No precip node: never ripples (sky.cpp:521-522).
        assertFalse(RainRipples.enabledFor(WeatherState.CLEAR, true, true));
        assertFalse(RainRipples.enabledFor(WeatherState.OVERCAST, true, true));
        assertFalse(RainRipples.enabledFor(WeatherState.BLIZZARD, true, true));
        assertFalse(RainRipples.enabledFor(WeatherState.ASHSTORM, true, true));
    }
}
