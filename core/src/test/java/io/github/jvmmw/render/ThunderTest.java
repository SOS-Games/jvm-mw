package io.github.jvmmw.render;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Thunder maths (batch next30 slice 3), hand-computed from
 * apps/openmw/mwworld/weather.cpp:234-288 @ f4bec41 and
 * files/openmw.cfg Thunderstorm block: frequency 0.4, threshold
 * 0.6, flash decrement 4/s.
 */
class ThunderTest {

    @Test
    void chanceScalesPastThreshold() {
        // ((0.4*10)/60)*dt*scale; scale=(ratio-0.6)/0.4.
        assertEquals(0.0667f, Thunder.chance(0.4f, 0.6f, 1f, 1f), 1e-3f);
        assertEquals(0f, Thunder.chance(0.4f, 0.6f, 0.6f, 1f), 1e-6f);
        assertEquals(0.0333f, Thunder.chance(0.4f, 0.6f, 0.8f, 1f), 1e-3f);
    }

    @Test
    void strikeAddsByDistance() {
        Thunder thunder = new Thunder(0.4f, 0.6f, 4f);
        thunder.strike(0);
        assertEquals(1f, thunder.flash(), 1e-6f);
        thunder.strike(3);
        assertEquals(1.25f, thunder.flash(), 1e-6f);
    }

    @Test
    void flashDecaysToZeroNeverNegative() {
        Thunder thunder = new Thunder(0.4f, 0.6f, 4f);
        thunder.strike(0);
        thunder.flashDecrement(0.25f);
        assertEquals(0f, thunder.flash(), 1e-6f);
        thunder.flashDecrement(1f);
        assertEquals(0f, thunder.flash(), 1e-6f);
    }

    @Test
    void zeroFrequencyNeverFlashes() {
        Thunder thunder = new Thunder(0f, 0.6f, 4f);
        assertEquals(0f, thunder.update(10f, 1f, new Random(1), null), 1e-6f);
    }

    @Test
    void belowThresholdClearsFlash() {
        Thunder thunder = new Thunder(0.4f, 0.6f, 4f);
        thunder.strike(0);
        assertEquals(0f, thunder.update(0.016f, 0.5f, new Random(1), null), 1e-6f);
    }

    @Test
    void thunderstormRowCarriesCfgValues() {
        WeatherTable.Row row = WeatherTable.fromFallback().row(WeatherState.THUNDERSTORM);
        assertEquals(0.4f, row.thunderFrequency, 1e-6f);
        assertEquals(0.6f, row.thunderThreshold, 1e-6f);
        assertEquals(4f, row.flashDecrement, 1e-6f);
        assertEquals(0.030f, row.transitionDelta, 1e-6f);
        assertEquals(650, row.maxRaindrops);
        assertEquals("Thunder0", row.thunderSoundIds[0]);
        assertEquals("Thunder3", row.thunderSoundIds[3]);
        assertTrue(row.usingPrecip);
    }

    @Test
    void rainRowAndPrecipSwitch() {
        WeatherTable table = WeatherTable.fromFallback();
        WeatherState state = new WeatherState(table, new Random(42));
        // Idle Rain: full alpha, own params (weather.cpp:1272 @ f4bec41).
        state.forceWeather(WeatherState.RAIN);
        assertEquals(1f, state.precipitationAlpha(), 1e-6f);
        assertEquals(WeatherState.RAIN, state.precipSource());
        // Transition to Thunderstorm: factor still 0.99 (>= 0.6
        // threshold), so params already come from the next weather
        // and alpha ramps (weather.cpp:1396-1404 @ f4bec41).
        state.queueWeather(WeatherState.THUNDERSTORM);
        state.update(0.3f);
        assertEquals(WeatherState.THUNDERSTORM, state.precipSource());
        float expected = (state.factor() - 0.6f) / 0.4f;
        assertEquals(expected, state.precipitationAlpha(), 1e-5f);
        assertTrue(expected > 0.9f && expected <= 1f);
    }

    @Test
    void summedFlashDecaysWhenIdleStorm() {
        WeatherState state = new WeatherState(WeatherTable.fromFallback(), new Random(42));
        state.forceWeather(WeatherState.THUNDERSTORM);
        state.setThunderFlash(WeatherState.THUNDERSTORM, 1f);
        // Random(42) first roll 0.7276 > chance 0.0167: no strike,
        // flash decays 4*0.25 = 1.0 to 0.
        assertEquals(0f, state.updateThunder(0.25f), 1e-6f);
        // Clear never flashes.
        state.forceWeather(WeatherState.CLEAR);
        state.setThunderFlash(WeatherState.CLEAR, 1f);
        assertEquals(0f, state.updateThunder(0.016f), 1e-6f);
    }
}
