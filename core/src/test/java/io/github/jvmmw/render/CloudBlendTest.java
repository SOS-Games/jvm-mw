package io.github.jvmmw.render;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Two-layer cloud crossfade maths (apps/openmw/mwworld/weather.cpp:228-232,
 * 1351-1370 and apps/openmw/mwrender/sky.cpp:790-797 @ f4bec41): layer
 * alphas are 1-blend and blend with blend clamped to 0..1, the shared
 * scroll speed lerps by the plain transition ratio, and layer two
 * draws only past blend zero. Clear cloud speed 1.25 and Rain 2 come
 * from the WeatherTable rows (files/openmw.cfg blocks @ f4bec41).
 */
class CloudBlendTest {

    private static final String CLEAR_TEX = "Tx_Sky_Clear.dds";
    private static final String RAIN_TEX = "Tx_Sky_Rainy.dds";

    @Test
    void blendZeroKeepsOldLayerFullAndNextHidden() {
        CloudBlend.Result r = CloudBlend.compute(CLEAR_TEX, RAIN_TEX, 1.25f, 2f, 0f, 0f);
        assertEquals(1f, r.currentAlpha, 1e-6f);
        assertEquals(0f, r.nextAlpha, 1e-6f);
        assertFalse(r.nextVisible);
        assertEquals(1.25f, r.blendedSpeed, 1e-6f);
    }

    @Test
    void blendOneSwapsFully() {
        CloudBlend.Result r = CloudBlend.compute(CLEAR_TEX, RAIN_TEX, 1.25f, 2f, 1f, 1f);
        assertEquals(0f, r.currentAlpha, 1e-6f);
        assertEquals(1f, r.nextAlpha, 1e-6f);
        assertTrue(r.nextVisible);
        assertEquals(2f, r.blendedSpeed, 1e-6f);
    }

    @Test
    void midBlendSplitsAlphasThatSumToOne() {
        CloudBlend.Result r = CloudBlend.compute(CLEAR_TEX, RAIN_TEX, 1.25f, 2f, 0.25f, 0.25f);
        assertEquals(0.75f, r.currentAlpha, 1e-6f);
        assertEquals(0.25f, r.nextAlpha, 1e-6f);
        assertEquals(1f, r.currentAlpha + r.nextAlpha, 1e-6f);
        assertTrue(r.nextVisible);
    }

    @Test
    void sameTextureBothSidesNeverDips() {
        // Same texture (any case) mid-blend: one full layer, no dip.
        CloudBlend.Result r = CloudBlend.compute(CLEAR_TEX, "tx_sky_clear.dds", 1.25f, 2f, 0.5f, 0.5f);
        assertEquals(1f, r.currentAlpha, 1e-6f);
        assertEquals(0f, r.nextAlpha, 1e-6f);
        assertFalse(r.nextVisible);
        assertEquals(1f, r.currentAlpha + r.nextAlpha, 1e-6f);
        // Speed still lerps by the transition ratio, as upstream does.
        assertEquals(1.625f, r.blendedSpeed, 1e-6f);
    }

    @Test
    void emptyNextTextureStaysOnCurrentLayer() {
        CloudBlend.Result empty = CloudBlend.compute(CLEAR_TEX, "", 1.25f, 2f, 0.8f, 0.8f);
        assertEquals(1f, empty.currentAlpha, 1e-6f);
        assertEquals(0f, empty.nextAlpha, 1e-6f);
        assertFalse(empty.nextVisible);
        assertEquals(1.25f, empty.blendedSpeed, 1e-6f);

        CloudBlend.Result nul = CloudBlend.compute(CLEAR_TEX, null, 1.25f, 2f, 0.8f, 0.8f);
        assertEquals(1f, nul.currentAlpha, 1e-6f);
        assertEquals(0f, nul.nextAlpha, 1e-6f);
        assertFalse(nul.nextVisible);
    }

    @Test
    void blendClampsOutsideRangeAndNaN() {
        CloudBlend.Result over = CloudBlend.compute(CLEAR_TEX, RAIN_TEX, 1.25f, 2f, 1.4f, 1.4f);
        assertEquals(0f, over.currentAlpha, 1e-6f);
        assertEquals(1f, over.nextAlpha, 1e-6f);
        assertEquals(2f, over.blendedSpeed, 1e-6f);

        CloudBlend.Result under = CloudBlend.compute(CLEAR_TEX, RAIN_TEX, 1.25f, 2f, -0.2f, -0.2f);
        assertEquals(1f, under.currentAlpha, 1e-6f);
        assertEquals(0f, under.nextAlpha, 1e-6f);
        assertFalse(under.nextVisible);
        assertEquals(1.25f, under.blendedSpeed, 1e-6f);

        CloudBlend.Result nan = CloudBlend.compute(CLEAR_TEX, RAIN_TEX, 1.25f, 2f, Float.NaN, Float.NaN);
        assertEquals(1f, nan.currentAlpha, 1e-6f);
        assertEquals(0f, nan.nextAlpha, 1e-6f);
        assertFalse(nan.nextVisible);
        assertEquals(1.25f, nan.blendedSpeed, 1e-6f);
        assertEquals(0f, CloudBlend.clampBlend(Float.NaN), 1e-6f);
    }

    @Test
    void speedInterpolationIsMonotonicBetweenEndpoints() {
        float prev = Float.NEGATIVE_INFINITY;
        for (float t = 0f; t <= 1.0001f; t += 0.125f) {
            float speed = CloudBlend.blendedSpeed(1.25f, 7.5f, Math.min(t, 1f));
            assertTrue(speed >= 1.25f - 1e-6f && speed <= 7.5f + 1e-6f, "speed in range t=" + t);
            assertTrue(speed >= prev, "monotonic t=" + t);
            prev = speed;
        }
        assertEquals(1.25f, CloudBlend.blendedSpeed(1.25f, 7.5f, 0f), 1e-6f);
        assertEquals(7.5f, CloudBlend.blendedSpeed(1.25f, 7.5f, 1f), 1e-6f);
        // Hand value: 1.25 + (7.5 - 1.25) * 0.5 = 4.375.
        assertEquals(4.375f, CloudBlend.blendedSpeed(1.25f, 7.5f, 0.5f), 1e-6f);
        // Slowing down is monotonic too.
        assertEquals(4.375f, CloudBlend.blendedSpeed(7.5f, 1.25f, 0.5f), 1e-6f);
    }

    @Test
    void timerForHourWrapsIntoZeroToFour() {
        assertEquals(0f, CloudBlend.timerForHour(0f, 1.25f), 1e-6f);
        // 6 h at 1.25: 6 * 1.25 / 6 = 1.25, no wrap.
        assertEquals(1.25f, CloudBlend.timerForHour(6f, 1.25f), 1e-6f);
        // 24 h at 1.25: 5.0 wraps to 1.0.
        assertEquals(1f, CloudBlend.timerForHour(24f, 1.25f), 1e-6f);
        for (float hour = 0f; hour < 24f; hour += 0.7f) {
            float timer = CloudBlend.timerForHour(hour, 7.5f);
            assertTrue(timer >= 0f && timer < 4f, "wrapped hour=" + hour + " timer=" + timer);
        }
        assertEquals(0f, CloudBlend.timerForHour(12f, Float.NaN), 1e-6f);
    }

    @Test
    void weatherStateSuppliesFactorsTheHelperConsumes() {
        // Integrator inputs, headless: Clear to Rain at delta .015.
        // 22 s: blend = .33; Rain clouds max .66, so cloud blend = .50.
        WeatherTable table = WeatherTable.fromFallback();
        WeatherState state = new WeatherState(table, new java.util.Random(3));
        state.forceWeather(WeatherState.CLEAR);
        state.queueWeather(WeatherState.RAIN);
        state.update(22f);
        assertTrue(state.inTransition());

        WeatherTable.Row cur = table.row(state.current());
        WeatherTable.Row nxt = table.row(state.next());
        CloudBlend.Result r = CloudBlend.compute(cur.cloudTexture, nxt.cloudTexture,
                cur.cloudSpeed, nxt.cloudSpeed, state.cloudBlend(), state.blendFactor());
        assertEquals(0.33f, state.blendFactor(), 0.01f);
        assertEquals(0.5f, state.cloudBlend(), 0.02f);
        assertEquals(0.5f, r.currentAlpha, 0.02f);
        assertEquals(0.5f, r.nextAlpha, 0.02f);
        assertTrue(r.nextVisible);
        // Speed lerps by blend .33, not by cloud blend .50: 1.25 + .75 * .33 = 1.4975.
        assertEquals(1.4975f, r.blendedSpeed, 0.02f);
    }

    @Test
    void idleWeatherHasNoNextLayer() {
        WeatherTable table = WeatherTable.fromFallback();
        WeatherState state = new WeatherState(table, new java.util.Random(3));
        assertFalse(state.inTransition());
        WeatherTable.Row cur = table.row(state.current());
        // Integrator passes no next texture while idle.
        CloudBlend.Result r = CloudBlend.compute(cur.cloudTexture, "", cur.cloudSpeed, cur.cloudSpeed,
                state.cloudBlend(), state.blendFactor());
        assertEquals(1f, r.currentAlpha, 1e-6f);
        assertEquals(0f, r.nextAlpha, 1e-6f);
        assertFalse(r.nextVisible);
        assertEquals(1.25f, r.blendedSpeed, 1e-6f);
    }
}
