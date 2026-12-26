package io.github.jvmmw.render;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Weather particle selection and lifecycle (slice H), driven
 * headless like RainEmitterTest: selection mirrors
 * weather.cpp:664-667 @ f4bec41 (ashcloud / blightcloud / snow /
 * blizzard models; snow stays on the rain streaks per slice E),
 * storm drift mirrors weather.cpp:48-61,139-143 @ f4bec41.
 */
class WeatherParticlesTest {

    private static WeatherTable.Row row(int weather) {
        return WeatherTable.fromFallback().row(weather);
    }

    private static void stepAsh(WeatherParticles emitter, int frames) {
        WeatherTable.Row ash = row(WeatherState.ASHSTORM);
        for (int i = 0; i < frames; i++) {
            emitter.step(0.05f, 0f, 0f, 1000f, 0f, 1f, 0f, ash, 1f, 10f, true);
        }
    }

    @Test
    void selectionMatchesWeatherModels() {
        WeatherTable table = WeatherTable.fromFallback();
        assertEquals("meshes/ashcloud.nif",
                WeatherParticles.effectForWeather(table, WeatherState.ASHSTORM));
        assertEquals("meshes/blightcloud.nif",
                WeatherParticles.effectForWeather(table, WeatherState.BLIGHT));
        assertEquals("meshes/blizzard.nif",
                WeatherParticles.effectForWeather(table, WeatherState.BLIZZARD));
        // Rain / snow / clear (and the rest) select no weather
        // particles here: snow rides the RainEmitter streaks.
        int[] none = {WeatherState.CLEAR, WeatherState.CLOUDY, WeatherState.FOGGY,
                WeatherState.OVERCAST, WeatherState.RAIN, WeatherState.THUNDERSTORM,
                WeatherState.SNOW};
        for (int w : none) {
            assertEquals("", WeatherParticles.effectForWeather(table, w), "weather " + w);
        }
        assertEquals("", WeatherParticles.effectFor(null));
    }

    @Test
    void spawnsWhileAshActive() {
        WeatherParticles emitter = new WeatherParticles(new Random(7));
        // Ash rate 110/s (provisional v1 kind); dt 0.05 spawns ~5.
        emitter.step(0.05f, 0f, 0f, 1000f, 0f, 1f, 0f, row(WeatherState.ASHSTORM), 1f, 10f, true);
        int first = emitter.liveCount();
        assertTrue(first >= 4 && first <= 7, "spawned " + first);
        assertEquals("meshes/ashcloud.nif", emitter.activeEffect());
        // 5 s in: steady state near rate*life, well under the cap.
        stepAsh(emitter, 99);
        assertTrue(emitter.liveCount() > 200, "live " + emitter.liveCount());
        assertTrue(emitter.liveCount() <= WeatherParticles.MAX_PARTICLES);
    }

    @Test
    void stopsAndCleansUpOnWeatherChange() {
        WeatherParticles emitter = new WeatherParticles(new Random(3));
        stepAsh(emitter, 100);
        int ashLive = emitter.liveCount();
        assertTrue(ashLive > 200, "ash live " + ashLive);
        // Ash -> clear row: every particle dies with the old effect.
        emitter.step(0.05f, 0f, 0f, 1000f, 0f, 1f, 0f, row(WeatherState.CLEAR), 1f, 10f, true);
        assertEquals(0, emitter.liveCount());
        assertEquals("", emitter.activeEffect());
        // Ash -> blight swap: old stock gone, one frame of blight only.
        stepAsh(emitter, 100);
        emitter.step(0.05f, 0f, 0f, 1000f, 0f, 1f, 0f, row(WeatherState.BLIGHT), 1f, 10f, true);
        assertEquals("meshes/blightcloud.nif", emitter.activeEffect());
        assertTrue(emitter.liveCount() <= 15, "after swap " + emitter.liveCount());
        assertTrue(emitter.liveCount() < ashLive / 4, "after swap " + emitter.liveCount());
    }

    @Test
    void poolReuseNeverExceedsCap() {
        // Blizzard is the fastest kind (280/s x ~3 s life); 20 s of
        // steps must stay inside the fixed pool (ring reuse, no growth).
        WeatherParticles emitter = new WeatherParticles(new Random(11));
        WeatherTable.Row blizzard = row(WeatherState.BLIZZARD);
        for (int i = 0; i < 400; i++) {
            emitter.step(0.05f, 0f, 0f, 1000f, 0f, 1f, 0f, blizzard, 1f, 20f, true);
            assertTrue(emitter.liveCount() <= WeatherParticles.MAX_PARTICLES,
                    "live " + emitter.liveCount());
        }
        assertTrue(emitter.liveCount() > 0);
        assertEquals("meshes/blizzard.nif", emitter.activeEffect());
    }

    @Test
    void stormDirectionBlowsAwayFromRedMountain() {
        float[] out = new float[3];
        // Ash/blight: normalize(player - (25000,70000)) (weather.cpp:54-58).
        WeatherParticles.stormDirection("meshes/ashcloud.nif", 0f, 0f, out);
        assertEquals(-0.3363f, out[0], 1e-3f);
        assertEquals(-0.9418f, out[1], 1e-3f);
        assertEquals(0f, out[2], 1e-6f);
        WeatherParticles.stormDirection("meshes/blightcloud.nif", 0f, 0f, out);
        assertEquals(-0.3363f, out[0], 1e-3f);
        assertEquals(-0.9418f, out[1], 1e-3f);
        // Blizzard: default direction (0,1,0) (weather.cpp:139-143).
        WeatherParticles.stormDirection("meshes/blizzard.nif", 0f, 0f, out);
        assertEquals(0f, out[0], 1e-6f);
        assertEquals(1f, out[1], 1e-6f);
        // Standing on the mountain falls back to the default.
        WeatherParticles.stormDirection("meshes/ashcloud.nif", 25000f, 70000f, out);
        assertEquals(0f, out[0], 1e-6f);
        assertEquals(1f, out[1], 1e-6f);
    }

    @Test
    void inactiveSpawnsNothingAndClears() {
        WeatherParticles emitter = new WeatherParticles(new Random(5));
        WeatherTable.Row ash = row(WeatherState.ASHSTORM);
        emitter.step(0.05f, 0f, 0f, 1000f, 0f, 1f, 0f, ash, 1f, 10f, false);
        assertEquals(0, emitter.liveCount());
        emitter.step(0.05f, 0f, 0f, 1000f, 0f, 1f, 0f, ash, 0f, 10f, true);
        assertEquals(0, emitter.liveCount());
        emitter.step(0f, 0f, 0f, 1000f, 0f, 1f, 0f, ash, 1f, 10f, true);
        assertEquals(0, emitter.liveCount());
        // Going inactive mid-storm kills the stock (sky.cpp:588-592).
        stepAsh(emitter, 20);
        assertTrue(emitter.liveCount() > 0);
        emitter.step(0.05f, 0f, 0f, 1000f, 0f, 1f, 0f, ash, 1f, 10f, false);
        assertEquals(0, emitter.liveCount());
        assertEquals("", emitter.activeEffect());
    }

    /** Synthetic ash definition: 20/s, 10 s life (provisional ash is 110/s, 4 s). */
    private static NifParticleRules.Definition syntheticAsh(float rate, float lifetime) {
        return NifParticleRules.point(rate, lifetime, 0f, 30f, 25f, 25f, 1f, 1f, 1f, 1f);
    }

    @Test
    void emitterDrivenAshUsesDataRateAndLifetime() {
        // Rate derivation mirrors the upstream counter
        // (nifloader.cpp:1306-1313 @ f4bec41); ash effect
        // selection mirrors weather.cpp:664-667 @ f4bec41.
        WeatherParticles emitter = new WeatherParticles(new Random(7));
        NifParticleRules.Definition def = syntheticAsh(20f, 10f);
        emitter.bindEmitter(WeatherParticles.EFFECT_ASH, def);
        assertSame(def, emitter.boundEmitter(WeatherParticles.EFFECT_ASH));
        assertNull(emitter.boundEmitter(WeatherParticles.EFFECT_BLIZZARD));

        WeatherTable.Row ash = row(WeatherState.ASHSTORM);
        // 20/s x 0.05 s = 1 per frame from the data, not ~5 provisional.
        emitter.step(0.05f, 0f, 0f, 1000f, 0f, 1f, 0f, ash, 1f, 10f, true);
        assertEquals(1, emitter.liveCount());
        for (int i = 0; i < 9; i++) {
            emitter.step(0.05f, 0f, 0f, 1000f, 0f, 1f, 0f, ash, 1f, 10f, true);
        }
        assertEquals(10, emitter.liveCount());
        assertEquals("meshes/ashcloud.nif", emitter.activeEffect());

        // Short data lifetime (0.5 s) caps the stock near rate x life.
        WeatherParticles shortLived = new WeatherParticles(new Random(7));
        shortLived.bindEmitter(WeatherParticles.EFFECT_ASH, syntheticAsh(20f, 0.5f));
        for (int i = 0; i < 20; i++) {
            shortLived.step(0.05f, 0f, 0f, 1000f, 0f, 1f, 0f, ash, 1f, 10f, true);
        }
        assertTrue(shortLived.liveCount() >= 8 && shortLived.liveCount() <= 12,
            "live " + shortLived.liveCount());
    }

    @Test
    void unboundEffectsKeepProvisionalFallback() {
        WeatherParticles emitter = new WeatherParticles(new Random(7));
        emitter.bindEmitter(WeatherParticles.EFFECT_ASH, syntheticAsh(20f, 10f));
        // Clearing the binding restores provisional ash (110/s: ~5 in one frame).
        emitter.bindEmitter(WeatherParticles.EFFECT_ASH, null);
        assertNull(emitter.boundEmitter(WeatherParticles.EFFECT_ASH));
        emitter.step(0.05f, 0f, 0f, 1000f, 0f, 1f, 0f, row(WeatherState.ASHSTORM), 1f, 10f, true);
        int ashFirst = emitter.liveCount();
        assertTrue(ashFirst >= 4 && ashFirst <= 7, "provisional ash spawned " + ashFirst);

        // A binding for ash never leaks into blizzard (280/s provisional: ~14).
        WeatherParticles other = new WeatherParticles(new Random(7));
        other.bindEmitter(WeatherParticles.EFFECT_ASH, syntheticAsh(20f, 10f));
        other.step(0.05f, 0f, 0f, 1000f, 0f, 1f, 0f, row(WeatherState.BLIZZARD), 1f, 10f, true);
        int blizzardFirst = other.liveCount();
        assertTrue(blizzardFirst >= 13 && blizzardFirst <= 15,
            "provisional blizzard spawned " + blizzardFirst);

        assertThrows(IllegalArgumentException.class,
            () -> emitter.bindEmitter("meshes/raincloud.nif", syntheticAsh(20f, 10f)));
    }

    @Test
    void transitionHardSwitchesEffectAtThreshold() {
        // The emitter reads ClearCycle.precipRow, which follows
        // WeatherState.precipSource (weather.cpp:1376-1399 @ f4bec41).
        // Per the shipped convention (ThunderTest.rainRowAndPrecipSwitch):
        // while factor >= next threshold the precip params already come
        // from the NEXT weather and alpha ramps down across the switch,
        // so Blizzard particles end as soon as the Clear transition
        // starts supplying params.
        WeatherTable table = WeatherTable.fromFallback();
        WeatherState state = new WeatherState(table, new Random(1));
        state.forceWeather(WeatherState.BLIZZARD);
        assertEquals(WeatherState.BLIZZARD, state.precipSource());
        assertEquals("meshes/blizzard.nif",
                WeatherParticles.effectFor(table.row(state.precipSource())));
        state.queueWeather(WeatherState.CLEAR);
        state.update(10f); // factor 0.85: params already from Clear, alpha ramping
        assertEquals(WeatherState.CLEAR, state.precipSource());
        assertEquals("", WeatherParticles.effectFor(table.row(state.precipSource())));
        assertEquals(0.7f, state.precipitationAlpha(), 1e-5f);
    }
}
