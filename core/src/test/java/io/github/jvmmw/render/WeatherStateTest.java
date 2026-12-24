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
