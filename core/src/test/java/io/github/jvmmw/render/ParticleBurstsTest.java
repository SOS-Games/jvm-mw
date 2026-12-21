package io.github.jvmmw.render;

import io.github.jvmmw.debug.DebugVars;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Burst emitter math (particle.cpp @ f4bec41) and the GL-free pool
 * lifecycle: spawn fills a slot, stepping past every life empties
 * it, and the 17th burst reuses the oldest slot (cap 16 x 24).
 */
class ParticleBurstsTest {

    @Test
    void emitterMath() {
        assertEquals(90f, ParticleBursts.shooterSpeed(40f, 140f, 0.5f), 1e-6f);
        assertEquals(40f, ParticleBursts.shooterSpeed(40f, 140f, 0f), 1e-6f);

        float[] dir = new float[3];
        ParticleBursts.coneDirection(0f, 0f, 0f, 0f, 0.5f, 0.5f, dir);
        assertEquals(0f, dir[0], 1e-6f);
        assertEquals(0f, dir[1], 1e-6f);
        assertEquals(1f, dir[2], 1e-6f);

        float[] plus = new float[3];
        float[] minus = new float[3];
        ParticleBursts.coneDirection(0f, 0f, 0f, (float) (Math.PI / 2), 0.5f, 1f, plus);
        ParticleBursts.coneDirection(0f, 0f, 0f, (float) (Math.PI / 2), 0.5f, 0f, minus);
        assertEquals(1f, plus[0], 1e-5f);
        assertEquals(0f, plus[1], 1e-5f);
        assertEquals(-1f, minus[0], 1e-5f);

        assertEquals(0.5f, ParticleBursts.burstLifetime(0.5f, 0f, 0.75f), 1e-6f);
        assertEquals(1.1920929E-7f, ParticleBursts.burstLifetime(0f, 0f, 0.5f), 0f);
        assertEquals(0.4f, ParticleBursts.burstLifetime(0.35f, 0.1f, 0.5f), 1e-6f);

        assertEquals(250f, ParticleBursts.autoRate(100, 0.35f, 0.1f), 1e-4f);
        assertEquals(0f, ParticleBursts.autoRate(100, 0f, 0f), 0f);

        assertEquals(0f, ParticleBursts.growFadeSize(10f, 0f, 1f, 0.05f, 0.15f), 1e-6f);
        assertEquals(10f, ParticleBursts.growFadeSize(10f, 0.05f, 1f, 0.05f, 0.15f), 1e-6f);
        assertEquals(10f, ParticleBursts.growFadeSize(10f, 0.5f, 1f, 0.05f, 0.15f), 1e-6f);
        assertEquals(5f, ParticleBursts.growFadeSize(10f, 0.925f, 1f, 0.05f, 0.15f), 1e-5f);

        assertEquals(1.6f, ParticleBursts.gravityStep(10f, 0f, 0f, 0.1f), 1e-6f);
    }

    @Test
    void poolLifecycleHeadless() {
        boolean was = DebugVars.particles;
        DebugVars.particles = true;
        try {
            ParticleBursts bursts = new ParticleBursts();
            assertEquals(0, bursts.liveParticleCount());
            bursts.spawnBurst(0f, 0f, 0f, 0, 0f, 0f, 0f, 10f);
            assertEquals(ParticleBursts.PARTS_PER_BURST, bursts.liveParticleCount());
            bursts.step(0.5f);
            assertEquals(0, bursts.liveParticleCount());

            for (int i = 0; i < 17; i++) {
                bursts.spawnBurst(i, 0f, 0f, 1, 0f, 0f, 0f, 10f);
            }
            assertEquals(ParticleBursts.BURST_SLOTS * ParticleBursts.PARTS_PER_BURST,
                bursts.liveParticleCount());
            bursts.step(0.5f);
            assertEquals(0, bursts.liveParticleCount());
        } finally {
            DebugVars.particles = was;
        }
    }

    @Test
    void toggleOffSpawnsNothing() {
        boolean was = DebugVars.particles;
        DebugVars.particles = false;
        try {
            ParticleBursts bursts = new ParticleBursts();
            bursts.spawnBurst(0f, 0f, 0f, 0, 0f, 0f, 0f, 10f);
            assertEquals(0, bursts.liveParticleCount());
        } finally {
            DebugVars.particles = was;
        }
        assertTrue(DebugVars.particles == was);
    }
}
