package io.github.jvmmw.render;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Rain maths (batch next30 slice 2), hand-computed from
 * apps/openmw/mwrender/sky.cpp:608-610,429,86-89 @ f4bec41 and
 * files/openmw.cfg Rain block: diameter 600, heights 200-700,
 * entrance 7, max 450, gravity 575.
 */
class RainEmitterTest {

    @Test
    void rainVelocitySlantsWithWind() {
        // a = -atan(15/50) = -0.2915 rad; vy = 575*sin(a) = -165.2;
        // vz = -575/cos(a) = -600.3.
        float[] v = RainEmitter.rainVelocity(15f, 575f, new float[3]);
        assertEquals(0f, v[0], 1e-6f);
        assertEquals(-165.2f, v[1], 2f);
        assertEquals(-600.3f, v[2], 2f);
        // No wind: straight down.
        float[] still = RainEmitter.rainVelocity(0f, 575f, new float[3]);
        assertEquals(0f, still[1], 1e-6f);
        assertEquals(-575f, still[2], 1e-3f);
    }

    @Test
    void emissionRateMatchesCounter() {
        // maxRaindrops/entranceSpeed*20 (sky.cpp:429 @ f4bec41).
        WeatherTable.Row rain = WeatherTable.fromFallback().row(WeatherState.RAIN);
        assertEquals(450f / 7f * 20f, RainEmitter.emissionRate(rain), 1e-3f);
        WeatherTable.Row stub = new WeatherTable.Row(rain.colors, 0f, 0f, 0f, 0f, 0f, 0f,
                true, 600f, 200f, 700f, 0.6f, 10f, 400, 0f, 0f, 0f, new String[0]);
        assertEquals(800f, RainEmitter.emissionRate(stub), 1e-3f);
    }

    @Test
    void wrapAroundCameraBox() {
        // Half 300, range 600 (sky.cpp:86-89 @ f4bec41).
        assertEquals(-299f, RainEmitter.wrapRelative(301f, 300f, 600f), 1e-4f);
        assertEquals(299f, RainEmitter.wrapRelative(-301f, 300f, 600f), 1e-4f);
        assertEquals(120f, RainEmitter.wrapRelative(120f, 300f, 600f), 1e-4f);
        assertEquals(-300f, RainEmitter.wrapRelative(-300f, 300f, 600f), 1e-4f);
    }

    @Test
    void spawnsAtRateAndDiesAfterOneSecond() {
        WeatherTable.Row rain = WeatherTable.fromFallback().row(WeatherState.RAIN);
        RainEmitter emitter = new RainEmitter(new Random(7));
        // Rate 450/7*20 = 1285.7/s; dt 0.05 spawns ~64.
        emitter.step(0.05f, 0f, 0f, 1000f, 0f, 1f, 0f, rain, 1f, 0f, 575f, true);
        int afterFirst = emitter.liveCount();
        assertTrue(afterFirst >= 60 && afterFirst <= 68, "spawned " + afterFirst);
        // 2 s more: every drop from the first batch is dead (life 1 s);
        // steady state stays bounded by rate*life.
        for (int i = 0; i < 40; i++) {
            emitter.step(0.05f, 0f, 0f, 1000f, 0f, 1f, 0f, rain, 1f, 0f, 575f, true);
        }
        assertTrue(emitter.liveCount() <= 1400, "live " + emitter.liveCount());
        assertTrue(emitter.liveCount() > 0);
    }

    @Test
    void rainNeverTouchesBurstSlots() {
        // Burst-pool starvation guard (contract risk): 10 s of rain
        // leaves the one-shot burst pool empty and untouched.
        WeatherTable.Row rain = WeatherTable.fromFallback().row(WeatherState.RAIN);
        RainEmitter emitter = new RainEmitter(new Random(3));
        ParticleBursts bursts = new ParticleBursts();
        for (int i = 0; i < 200; i++) {
            emitter.step(0.05f, 0f, 0f, 1000f, 0f, 1f, 0f, rain, 1f, 0f, 575f, true);
            bursts.step(0.05f);
        }
        assertEquals(0, bursts.liveParticleCount());
        assertEquals(16, ParticleBursts.BURST_SLOTS);
    }

    // Slice E: Snow reuses the streak system on the Snow_* keys
    // (800/400/700, entrance 6, max 750) at gravity scale .1, so the
    // fall speed is a tenth of rain at the same wind.
    @Test
    void snowSpawnsAtSnowRateWithSlowFall() {
        WeatherTable.Row snow = WeatherTable.fromFallback().row(WeatherState.SNOW);
        assertEquals(750f / 6f * 20f, RainEmitter.emissionRate(snow), 1e-3f);
        float[] v = RainEmitter.rainVelocity(0f, 575f * snow.precipGravityScale, new float[3]);
        assertEquals(-57.5f, v[2], 1e-3f);
        RainEmitter emitter = new RainEmitter(new Random(11));
        // Rate 2500/s; dt 0.05 spawns ~125.
        emitter.step(0.05f, 0f, 0f, 1000f, 0f, 1f, 0f, snow, 1f, 0f, 575f, true);
        int spawned = emitter.liveCount();
        assertTrue(spawned >= 120 && spawned <= 130, "spawned " + spawned);
    }

    @Test
    void ashBlightBlizzardRowsStayDry() {
        // No diameter/count keys upstream: the emitter gate stays shut
        // (particle NIF spawning is deferred, recorded on the row).
        WeatherTable table = WeatherTable.fromFallback();
        int[] dry = {WeatherState.ASHSTORM, WeatherState.BLIGHT, WeatherState.BLIZZARD};
        for (int w : dry) {
            RainEmitter emitter = new RainEmitter(new Random(13));
            emitter.step(0.05f, 0f, 0f, 1000f, 0f, 1f, 0f, table.row(w), 1f, 0f, 575f, true);
            assertEquals(0, emitter.liveCount(), "weather " + w);
            assertTrue(!table.row(w).particleEffect.isEmpty(), "particleEffect w=" + w);
        }
    }

    @Test
    void inactiveEmitterSpawnsNothing() {
        WeatherTable.Row rain = WeatherTable.fromFallback().row(WeatherState.RAIN);
        RainEmitter emitter = new RainEmitter(new Random(5));
        emitter.step(0.05f, 0f, 0f, 0f, 0f, 1f, 0f, rain, 1f, 0f, 575f, false);
        assertEquals(0, emitter.liveCount());
        // Non-precip row stays dry even when active.
        WeatherTable.Row clear = WeatherTable.fromFallback().row(WeatherState.CLEAR);
        emitter.step(0.05f, 0f, 0f, 0f, 0f, 1f, 0f, clear, 1f, 0f, 575f, true);
        assertEquals(0, emitter.liveCount());
    }
}
