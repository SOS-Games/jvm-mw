package io.github.jvmmw.render;

import com.badlogic.gdx.math.Quaternion;
import io.github.jvmmw.debug.DebugVars;
import io.github.jvmmw.nif.NifFile;
import io.github.jvmmw.nif.NiGravity;
import io.github.jvmmw.nif.NiParticleGrowFade;
import io.github.jvmmw.nif.NiParticleSystemController;
import io.github.jvmmw.nif.NiParticleNode;
import io.github.jvmmw.nif.NiParticlesData;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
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

    /** Distinctive synthetic definition: 7 per burst, 5 s life (constants are 24 / 0.35 s). */
    private static NifParticleRules.Definition syntheticDefinition() {
        NifParticleRules.Definition def =
            NifParticleRules.point(3f, 5f, 0f, 33f, 0f, 0f, 1f, 1f, 1f, 1f);
        def.burstCount = 7;
        def.quota = 55;
        def.growTime = 0.2f;
        def.fadeTime = 1f;
        return def;
    }

    @Test
    void definitionFromControllerResolvesRateShooterAndModifierChain() {
        // Counter/shooter/placer derivation mirrors
        // nifloader.cpp:1296-1335 @ f4bec41; GrowFade/gravity
        // operators mirror nifloader.cpp:1181-1190 @ f4bec41.
        NiParticleSystemController controller = new NiParticleSystemController();
        controller.modifier = 1;
        controller.speed = 100f;
        controller.speedVariation = 40f;
        controller.planarAngle = 0.5f;
        controller.planarAngleVariation = 0.2f;
        controller.declination = 1f;
        controller.declinationVariation = 0.3f;
        controller.lifetime = 2f;
        controller.lifetimeVariation = 0.5f;
        controller.initialSize = 33f;
        controller.initialColor[0] = 1f;
        controller.initialColor[1] = 0.5f;
        controller.initialColor[2] = 0.25f;
        controller.initialColor[3] = 1f;
        controller.emitterDimensions[0] = 10f;
        controller.emitterDimensions[1] = 20f;
        controller.emitterDimensions[2] = 30f;
        controller.numParticles = 99;
        for (int i = 0; i < 8; i++) {
            controller.particles.add(new NiParticleSystemController.ParticleInfo());
        }
        NiParticleGrowFade growFade = new NiParticleGrowFade();
        growFade.next = 2;
        growFade.growTime = 0.25f;
        growFade.fadeTime = 0.75f;
        NiGravity gravity = new NiGravity();
        gravity.next = -1;
        gravity.force = 12f;
        gravity.decay = 0.5f;
        gravity.type = NiGravity.FORCE_POINT;
        gravity.position[0] = 1f;
        gravity.position[1] = 2f;
        gravity.position[2] = 3f;
        gravity.direction[2] = 1f;
        NiParticlesData data = new NiParticlesData();
        data.activeCount = 7;
        data.numParticles = 55;
        NiParticleNode node = new NiParticleNode();
        node.controller = 0;
        node.data = 4;
        NifFile file = new NifFile();
        file.records.add(controller);
        file.records.add(growFade);
        file.records.add(gravity);
        file.records.add(node);
        file.records.add(data);

        NifParticleRules.Definition def = NifParticleRules.bind(file.records, node);
        // Auto-rate: particles.size() / (lifetime + variation/2).
        assertEquals(8f / 2.25f, def.rate, 1e-6f);
        assertEquals(7, def.burstCount);
        assertEquals(55, def.quota);
        assertEquals(80f, def.speedMin, 1e-6f);
        assertEquals(120f, def.speedMax, 1e-6f);
        assertEquals(2f, def.lifetime, 1e-6f);
        assertEquals(0.5f, def.lifetimeVariation, 1e-6f);
        assertEquals(0.5f, def.planarAngle, 1e-6f);
        assertEquals(0.2f, def.planarAngleVariation, 1e-6f);
        assertEquals(1f, def.declination, 1e-6f);
        assertEquals(0.3f, def.declinationVariation, 1e-6f);
        assertEquals(33f, def.initialSize, 1e-6f);
        assertEquals(0.25f, def.initialColor[2], 1e-6f);
        assertEquals(10f, def.halfExtents[1], 1e-6f);
        assertEquals(0.25f, def.growTime, 1e-6f);
        assertEquals(0.75f, def.fadeTime, 1e-6f);
        assertEquals(1, def.gravities.size());
        assertEquals(12f, def.gravities.get(0).force, 1e-6f);
        assertEquals(0.5f, def.gravities.get(0).decay, 1e-6f);
        assertEquals(NiGravity.FORCE_POINT, def.gravities.get(0).type);
        assertEquals(3f, def.gravities.get(0).position[2], 1e-6f);

        // No-auto-adjust passes birthRate through (nifloader.cpp:1307-1308).
        controller.emitFlags = NiParticleSystemController.EMIT_FLAG_NO_AUTO_ADJUST;
        controller.birthRate = 42f;
        assertEquals(42f,
            NifParticleRules.fromController(controller, data).rate,
            1e-6f);
        // Controller alone: modifiers unresolved, no gravity.
        NifParticleRules.Definition bare =
            NifParticleRules.fromController(controller, null);
        assertTrue(bare.gravities.isEmpty());
        assertEquals(0f, bare.growTime, 1e-6f);
        // A node without a particle controller binds nothing.
        NiParticleNode bareNode = new NiParticleNode();
        bareNode.controller = -1;
        assertNull(NifParticleRules.bind(file.records, bareNode));
    }

    @Test
    void spawnFromEmitterUsesDataCountsAndLifetime() {
        boolean was = DebugVars.particles;
        DebugVars.particles = true;
        try {
            ParticleBursts bursts = new ParticleBursts();
            bursts.spawnFromEmitter(syntheticDefinition(), 0f, 0f, 0f, new Quaternion(),
                0, 0f, 0f, 0f, 0f);
            // burstCount 7 from the data, not the provisional 24.
            assertEquals(7, bursts.liveParticleCount());
            // Lifetime 5 s from the data: provisional 0.35+0.1 would be dead.
            bursts.step(0.5f);
            assertEquals(7, bursts.liveParticleCount());
            bursts.step(4.6f);
            assertEquals(0, bursts.liveParticleCount());

            // Counts above the slot size clamp to the pool slot.
            NifParticleRules.Definition big =
                NifParticleRules.point(0f, 5f, 0f, 33f, 0f, 0f, 1f, 1f, 1f, 1f);
            big.burstCount = 99;
            big.quota = 99;
            bursts.spawnFromEmitter(big, 0f, 0f, 0f, 0, 0f, 0f, 0f, 0f);
            assertEquals(ParticleBursts.PARTS_PER_BURST, bursts.liveParticleCount());
        } finally {
            DebugVars.particles = was;
        }
    }

    @Test
    void boundEmitterDrivesSpawnBurstAndUnbindRestoresFallback() {
        boolean was = DebugVars.particles;
        DebugVars.particles = true;
        try {
            ParticleBursts bursts = new ParticleBursts();
            NifParticleRules.Definition def = syntheticDefinition();
            bursts.bindEmitter(def);
            assertSame(def, bursts.boundEmitter());
            bursts.spawnBurst(0f, 0f, 0f, 0, 0f, 0f, 0f, 10f);
            assertEquals(7, bursts.liveParticleCount());
            bursts.step(0.5f);
            assertEquals(7, bursts.liveParticleCount());

            bursts.clear();
            bursts.bindEmitter(null);
            assertNull(bursts.boundEmitter());
            bursts.spawnBurst(0f, 0f, 0f, 0, 0f, 0f, 0f, 10f);
            assertEquals(ParticleBursts.PARTS_PER_BURST, bursts.liveParticleCount());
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
