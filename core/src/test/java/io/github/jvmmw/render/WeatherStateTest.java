package io.github.jvmmw.render;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.jvmmw.debug.DebugVars;

/**
 * Slice-1 weather maths (batch next30), hand-computed from
 * apps/openmw/mwworld/weather.cpp @ f4bec41 and files/openmw.cfg
 * Weather blocks: Transition_Delta 0.015/s for Clear and Overcast, so
 * a full blend takes 1/0.015 = 66.7 s; Overcast day sky
 * (143,146,149), Clear day sky (95,135,203); Overcast fog depth .70
 * and Glare_View 0.
 */
class WeatherStateTest {

    @Test
    void factorTimingAndPromotion() {
        WeatherState state = new WeatherState(WeatherTable.fromFallback());
        assertEquals(WeatherState.CLEAR, state.current());
        assertFalse(state.inTransition());
        assertEquals(0f, state.factor(), 1e-6f);

        state.queueWeather(WeatherState.OVERCAST);
        assertTrue(state.inTransition());
        assertEquals(WeatherState.OVERCAST, state.next());
        assertEquals(1f, state.factor(), 1e-6f);

        // 33.3 s at delta .015: factor = 1 - .015*33.3 = .5005, blend .4995.
        assertFalse(state.update(33.3f));
        assertEquals(0.5005f, state.factor(), 0.002f);
        assertEquals(0.4995f, state.blendFactor(), 0.002f);

        // 33.4 s more (66.7 total > 66.67 needed): promotes, factor idles at 0.
        assertTrue(state.update(33.4f));
        assertEquals(WeatherState.OVERCAST, state.current());
        assertEquals(-1, state.next());
        assertEquals(0f, state.factor(), 1e-6f);
    }

    @Test
    void forceWeatherSnapsWithoutTransition() {
        WeatherState state = new WeatherState(WeatherTable.fromFallback());
        state.queueWeather(WeatherState.OVERCAST);
        state.update(10f);
        state.forceWeather(WeatherState.RAIN);
        assertEquals(WeatherState.RAIN, state.current());
        assertEquals(-1, state.next());
        assertEquals(-1, state.queued());
        assertEquals(0f, state.factor(), 1e-6f);
    }

    @Test
    void queueOverwriteKeepsLastQueued() {
        WeatherState state = new WeatherState(WeatherTable.fromFallback());
        state.forceWeather(WeatherState.CLEAR);
        state.queueWeather(WeatherState.OVERCAST);
        state.update(1f);
        state.queueWeather(WeatherState.CLOUDY);
        assertEquals(WeatherState.CLOUDY, state.queued());
        state.queueWeather(WeatherState.FOGGY);
        assertEquals(WeatherState.FOGGY, state.queued());
        // Re-queuing the active next target leaves the queue alone.
        state.queueWeather(WeatherState.OVERCAST);
        assertEquals(WeatherState.FOGGY, state.queued());
    }

    @Test
    void cloudBlendDividesByNextCloudsMaximum() {
        WeatherTable.Row clear = WeatherTable.fromFallback().row(WeatherState.CLEAR);
        WeatherTable.Row rainStub = new WeatherTable.Row(clear.colors,
            0.66f, 0.66f, 0.4f, 0.66f, 0.015f, 0.3f);
        WeatherTable.Row[] rows = new WeatherTable.Row[WeatherState.WEATHER_COUNT];
        rows[WeatherState.CLEAR] = clear;
        rows[WeatherState.RAIN] = rainStub;
        WeatherState state = new WeatherState(new WeatherTable(rows));
        state.forceWeather(WeatherState.CLEAR);
        state.queueWeather(WeatherState.RAIN);
        // 22 s at delta .015: blend = .33; cloudBlend = .33 / .66 = .50.
        state.update(22f);
        assertEquals(0.33f, state.blendFactor(), 0.01f);
        assertEquals(0.5f, state.cloudBlend(), 0.02f);
    }

    @Test
    void clearCycleMixesColoursMidTransition() {
        ClearCycle cycle = new ClearCycle();
        cycle.hour = 13f;
        cycle.evaluate();
        // Idle Clear at noon plateau: shipped colours, no fog, full glare.
        assertEquals(95 / 255f, cycle.sky[0], 0.004f);
        assertEquals(135 / 255f, cycle.sky[1], 0.004f);
        assertEquals(203 / 255f, cycle.sky[2], 0.004f);
        assertEquals(0f, cycle.fogDensity, 1e-6f);
        assertEquals(1f, cycle.glareView, 1e-6f);

        int forcedBefore = DebugVars.weatherForce;
        try {
            DebugVars.weatherForce = WeatherState.OVERCAST;
            // 33.333 s: blend = .015 * 33.333 = .5000. Sky mixes halfway:
            // (95+143)/2=119, (135+146)/2=140.5, (203+149)/2=176 (of 255).
            cycle.tickWeather(33.333f);
            cycle.evaluate();
            assertEquals(119 / 255f, cycle.sky[0], 0.01f);
            assertEquals(140.5 / 255f, cycle.sky[1], 0.01f);
            assertEquals(176 / 255f, cycle.sky[2], 0.01f);
            assertEquals(0.5f, cycle.glareView, 0.01f);
            assertEquals(0.35f, cycle.fogDensity, 0.01f);

            // Finish the transition: full Overcast day values.
            cycle.tickWeather(40f);
            cycle.evaluate();
            assertEquals(WeatherState.OVERCAST, cycle.weather().current());
            assertEquals(143 / 255f, cycle.sky[0], 0.004f);
            assertEquals(146 / 255f, cycle.sky[1], 0.004f);
            assertEquals(149 / 255f, cycle.sky[2], 0.004f);
            assertEquals(0f, cycle.glareView, 1e-6f);
            assertEquals(0f, cycle.sunVis, 1e-6f);
            assertEquals(0.70f, cycle.fogDensity, 0.01f);
        } finally {
            DebugVars.weatherForce = forcedBefore;
        }
    }

    // Slice E rows (files/openmw.cfg Cloudy/Foggy/Snow/Blizzard blocks
    // and Morrowind.ini [Weather Ashstorm]/[Weather Blight] @ f4bec41):
    // hand-checked spot values from those blocks.
    @Test
    void sliceERowsResolveWithSaneParameters() {
        WeatherTable table = WeatherTable.fromFallback();
        int[] sliceE = {WeatherState.CLOUDY, WeatherState.FOGGY, WeatherState.ASHSTORM,
            WeatherState.BLIGHT, WeatherState.SNOW, WeatherState.BLIZZARD};
        for (int w : sliceE) {
            WeatherTable.Row row = table.row(w);
            assertTrue(row != null, "row " + w);
            assertEquals(4, row.colors.length);
            for (int ch = 0; ch < 4; ch++) {
                assertEquals(4, row.colors[ch].length);
                for (int ph = 0; ph < 4; ph++) {
                    assertEquals(3, row.colors[ch][ph].length);
                    for (float c : row.colors[ch][ph]) {
                        assertTrue(Float.isFinite(c) && c >= 0f && c <= 1f,
                                "colour w=" + w + " ch=" + ch + " ph=" + ph + " c=" + c);
                    }
                }
            }
            assertTrue(row.transitionDelta > 0f, "delta w=" + w);
            assertTrue(row.cloudsMax > 0f, "cloudsMax w=" + w);
            assertTrue(row.fogDepthDay >= 0f && row.fogDepthNight >= 0f, "fog w=" + w);
            assertTrue(row.glareView >= 0f && row.glareView <= 1f, "glare w=" + w);
            assertTrue(row.cloudTexture != null && !row.cloudTexture.isEmpty(), "texture w=" + w);
            assertTrue(row.cloudSpeed > 0f, "cloudSpeed w=" + w);
            assertEquals(0f, row.thunderFrequency, 1e-6f);
        }
        // Spot values transcribed from the source blocks.
        WeatherTable.Row cloudy = table.row(WeatherState.CLOUDY);
        assertEquals(0.72f, cloudy.fogDepthDay, 1e-6f);
        assertEquals(1f, cloudy.glareView, 1e-6f);
        assertEquals(245 / 255f, cloudy.colors[1][1][0], 1e-6f);
        WeatherTable.Row foggy = table.row(WeatherState.FOGGY);
        assertEquals(1.0f, foggy.fogDepthDay, 1e-6f);
        assertEquals(1.9f, foggy.fogDepthNight, 1e-6f);
        assertEquals(0.25f, foggy.glareView, 1e-6f);
        assertEquals(0f, foggy.windSpeed, 1e-6f);
        WeatherTable.Row ash = table.row(WeatherState.ASHSTORM);
        assertEquals(0.035f, ash.transitionDelta, 1e-6f);
        assertEquals(0.8f, ash.windSpeed, 1e-6f);
        assertEquals(124 / 255f, ash.colors[1][1][0], 1e-6f);
        assertEquals("meshes/ashcloud.nif", ash.particleEffect);
        WeatherTable.Row blight = table.row(WeatherState.BLIGHT);
        assertEquals(0.040f, blight.transitionDelta, 1e-6f);
        assertEquals(128 / 255f, blight.colors[1][1][0], 1e-6f);
        assertEquals(19 / 255f, blight.colors[1][1][1], 1e-6f);
        assertEquals("meshes/blightcloud.nif", blight.particleEffect);
        WeatherTable.Row snow = table.row(WeatherState.SNOW);
        assertTrue(snow.usingPrecip);
        assertEquals(800f, snow.rainDiameter, 1e-6f);
        assertEquals(400f, snow.rainMinHeight, 1e-6f);
        assertEquals(700f, snow.rainMaxHeight, 1e-6f);
        assertEquals(0.5f, snow.rainThreshold, 1e-6f);
        assertEquals(6f, snow.rainEntranceSpeed, 1e-6f);
        assertEquals(750, snow.maxRaindrops);
        assertEquals(0.1f, snow.precipGravityScale, 1e-6f);
        WeatherTable.Row blizzard = table.row(WeatherState.BLIZZARD);
        assertEquals(2.8f, blizzard.fogDepthDay, 1e-6f);
        assertEquals(3.0f, blizzard.fogDepthNight, 1e-6f);
        assertEquals(0.030f, blizzard.transitionDelta, 1e-6f);
        assertEquals(7.5f, blizzard.cloudSpeed, 1e-6f);
        assertEquals("meshes/blizzard.nif", blizzard.particleEffect);
        // Non-precip slice E rows stay dry in the rain emitter gate.
        assertFalse(cloudy.usingPrecip);
        assertFalse(foggy.usingPrecip);
        assertFalse(ash.usingPrecip);
        assertFalse(blight.usingPrecip);
        assertFalse(blizzard.usingPrecip);
    }

    @Test
    void blendsTowardSliceETypesStayFinite() {
        int[] sliceE = {WeatherState.CLOUDY, WeatherState.FOGGY, WeatherState.ASHSTORM,
            WeatherState.BLIGHT, WeatherState.SNOW, WeatherState.BLIZZARD};
        int forcedBefore = DebugVars.weatherForce;
        try {
            for (int target : sliceE) {
                ClearCycle cycle = new ClearCycle();
                cycle.hour = 13f;
                cycle.evaluate();
                DebugVars.weatherForce = target;
                float delta = WeatherTable.fromFallback().transitionDelta(target);
                cycle.tickWeather(0.5f / delta);
                cycle.evaluate();
                for (float[] ch : new float[][] {cycle.sky, cycle.fog, cycle.ambient, cycle.sun}) {
                    for (float c : ch) {
                        assertTrue(Float.isFinite(c), "finite colour target=" + target);
                    }
                }
                assertTrue(Float.isFinite(cycle.fogDensity) && cycle.fogDensity >= 0f,
                        "fogDensity target=" + target + " v=" + cycle.fogDensity);
                assertTrue(Float.isFinite(cycle.glareView)
                        && cycle.glareView >= 0f && cycle.glareView <= 1f,
                        "glareView target=" + target);
                assertTrue(Float.isFinite(cycle.precipAlpha)
                        && cycle.precipAlpha >= 0f && cycle.precipAlpha <= 1f,
                        "precipAlpha target=" + target);
                // Finish: promotion lands exactly on the target.
                cycle.tickWeather(2f / delta);
                cycle.evaluate();
                assertEquals(target, cycle.weather().current());
                assertTrue(Float.isFinite(cycle.fogDensity) && cycle.fogDensity >= 0f);
            }
        } finally {
            DebugVars.weatherForce = forcedBefore;
        }
    }

    // Regression: Lua core.weather install reads weatherTable()
    // before any evaluate()/weather() call; the getter must build
    // the lazy fallback table instead of returning null.
    @Test
    void weatherTableGetterBuildsFallback() {
        ClearCycle cycle = new ClearCycle();
        WeatherTable table = cycle.weatherTable();
        assertTrue(table != null, "weatherTable() returned null on a fresh cycle");
        assertTrue(table.row(WeatherState.CLEAR) != null);
        assertTrue(table.row(WeatherState.WEATHER_COUNT - 1) != null);
    }
}
