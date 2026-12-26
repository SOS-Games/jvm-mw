package io.github.jvmmw.render;

import com.badlogic.gdx.math.Quaternion;
import io.github.jvmmw.debug.DebugVars;
import io.github.jvmmw.nif.NifFile;
import io.github.jvmmw.nif.NiGravity;
import io.github.jvmmw.nif.NiParticleBomb;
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

    /**
     * NiParticleBomb operate() table (particle.cpp:384-425 @ f4bec41):
     * strength 50, dt 0.1 unless noted. No NiBurst emitter record
     * exists at the pin; the bomb only pushes existing particles.
     */
    @Test
    void bombMathMatchesUpstreamOperate() {
        float[] out = new float[3];
        // Spherical, decay None: particle at (10,0,0), dir (1,0,0), dv = 50*1*0.1.
        NifParticleRules.bombDeltaVel(NiParticleBomb.DECAY_NONE,
            NiParticleBomb.SYMMETRY_SPHERICAL, 20f, 50f,
            0f, 0f, 0f, 0f, 0f, 1f, 10f, 0f, 0f, 0.1f, out);
        assertEquals(5f, out[0], 1e-6f);
        assertEquals(0f, out[1], 1e-6f);
        assertEquals(0f, out[2], 1e-6f);
        // Spherical, Linear range 20 at distance 10: decay 0.5, dv = 2.5.
        NifParticleRules.bombDeltaVel(NiParticleBomb.DECAY_LINEAR,
            NiParticleBomb.SYMMETRY_SPHERICAL, 20f, 50f,
            0f, 0f, 0f, 0f, 0f, 1f, 10f, 0f, 0f, 0.1f, out);
        assertEquals(2.5f, out[0], 1e-6f);
        // Spherical, Exponential range 20 at distance 10: exp(-0.5)*50*0.1.
        NifParticleRules.bombDeltaVel(NiParticleBomb.DECAY_EXPONENTIAL,
            NiParticleBomb.SYMMETRY_SPHERICAL, 20f, 50f,
            0f, 0f, 0f, 0f, 0f, 1f, 10f, 0f, 0f, 0.1f, out);
        assertEquals(3.0326533f, out[0], 1e-4f);
        // Linear at and beyond range: decay <= 0 early-out (particle.cpp:405-406).
        NifParticleRules.bombDeltaVel(NiParticleBomb.DECAY_LINEAR,
            NiParticleBomb.SYMMETRY_SPHERICAL, 20f, 50f,
            0f, 0f, 0f, 0f, 0f, 1f, 20f, 0f, 0f, 0.1f, out);
        assertEquals(0f, out[0], 0f);
        NifParticleRules.bombDeltaVel(NiParticleBomb.DECAY_LINEAR,
            NiParticleBomb.SYMMETRY_SPHERICAL, 20f, 50f,
            0f, 0f, 0f, 0f, 0f, 1f, 30f, 0f, 0f, 0.1f, out);
        assertEquals(0f, out[0], 0f);
        // Cylindrical around Z: particleDir (1,1,0)/sqrt(2) is already
        // perpendicular, dv = 50 * (0.70710678, 0.70710678, 0) * 0.1.
        NifParticleRules.bombDeltaVel(NiParticleBomb.DECAY_NONE,
            NiParticleBomb.SYMMETRY_CYLINDRICAL, 20f, 50f,
            0f, 0f, 0f, 0f, 0f, 1f, 10f, 10f, 0f, 0.1f, out);
        assertEquals(3.5355339f, out[0], 1e-4f);
        assertEquals(3.5355339f, out[1], 1e-4f);
        assertEquals(0f, out[2], 1e-6f);
        // Cylindrical parallel to the axis: projection is the zero vector.
        NifParticleRules.bombDeltaVel(NiParticleBomb.DECAY_NONE,
            NiParticleBomb.SYMMETRY_CYLINDRICAL, 20f, 50f,
            0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 10f, 0.1f, out);
        assertEquals(0f, out[0], 0f);
        assertEquals(0f, out[1], 0f);
        assertEquals(0f, out[2], 0f);
        // Planar along +Z: same side pushed +Z, far side flipped to -Z.
        NifParticleRules.bombDeltaVel(NiParticleBomb.DECAY_NONE,
            NiParticleBomb.SYMMETRY_PLANAR, 20f, 50f,
            0f, 0f, 0f, 0f, 0f, 1f, 5f, 0f, 10f, 0.1f, out);
        assertEquals(5f, out[2], 1e-6f);
        NifParticleRules.bombDeltaVel(NiParticleBomb.DECAY_NONE,
            NiParticleBomb.SYMMETRY_PLANAR, 20f, 50f,
            0f, 0f, 0f, 0f, 0f, 1f, 5f, 0f, -10f, 0.1f, out);
        assertEquals(-5f, out[2], 1e-6f);
        // Planar direction is normalised by beginOperate (particle.cpp:380):
        // a length-7 axis gives the same delta as unit Z.
        NifParticleRules.bombDeltaVel(NiParticleBomb.DECAY_NONE,
            NiParticleBomb.SYMMETRY_PLANAR, 20f, 50f,
            0f, 0f, 0f, 0f, 0f, 7f, 5f, 0f, 10f, 0.1f, out);
        assertEquals(5f, out[2], 1e-6f);
        // At the bomb centre: spherical direction is zero, planar still fires.
        NifParticleRules.bombDeltaVel(NiParticleBomb.DECAY_NONE,
            NiParticleBomb.SYMMETRY_SPHERICAL, 20f, 50f,
            0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0.1f, out);
        assertEquals(0f, out[0] + out[1] + out[2], 0f);
        NifParticleRules.bombDeltaVel(NiParticleBomb.DECAY_NONE,
            NiParticleBomb.SYMMETRY_PLANAR, 20f, 50f,
            0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0.1f, out);
        assertEquals(5f, out[2], 1e-6f);
    }

    @Test
    void bindRetainsBombSpec() {
        NiParticleSystemController controller = new NiParticleSystemController();
        controller.modifier = 1;
        NiParticleBomb bomb = new NiParticleBomb();
        bomb.next = -1;
        bomb.range = 10f;
        bomb.duration = 1f;
        bomb.strength = 50f;
        bomb.startTime = 0.5f;
        bomb.decayType = NiParticleBomb.DECAY_EXPONENTIAL;
        bomb.symmetryType = NiParticleBomb.SYMMETRY_CYLINDRICAL;
        bomb.position[0] = 4f;
        bomb.position[1] = 5f;
        bomb.position[2] = 6f;
        bomb.direction[1] = 1f;
        NiParticleNode node = new NiParticleNode();
        node.controller = 0;
        node.data = -1;
        NifFile file = new NifFile();
        file.records.add(controller);
        file.records.add(bomb);
        file.records.add(node);

        NifParticleRules.Definition def = NifParticleRules.bind(file.records, node);
        assertTrue(def.hasBomb);
        assertEquals(1, def.bombs.size());
        NifParticleRules.BombSpec spec = def.bombs.get(0);
        assertEquals(10f, spec.range, 1e-6f);
        assertEquals(1f, spec.duration, 1e-6f);
        assertEquals(50f, spec.strength, 1e-6f);
        assertEquals(0.5f, spec.startTime, 1e-6f);
        assertEquals(NiParticleBomb.DECAY_EXPONENTIAL, spec.decayType);
        assertEquals(NiParticleBomb.SYMMETRY_CYLINDRICAL, spec.symmetryType);
        assertEquals(4f, spec.position[0], 1e-6f);
        assertEquals(5f, spec.position[1], 1e-6f);
        assertEquals(6f, spec.position[2], 1e-6f);
        assertEquals(1f, spec.direction[1], 1e-6f);
        // Controller alone resolves no bombs (fail-open downstream).
        NifParticleRules.Definition bare =
            NifParticleRules.fromController(controller, null);
        assertTrue(bare.bombs.isEmpty());
        assertTrue(!bare.hasBomb);
    }

    @Test
    void burstPlaysBombForceInsideWindowOnly() {
        boolean was = DebugVars.particles;
        DebugVars.particles = true;
        try {
            // Zero-speed definition: every particle starts at the
            // burst origin with zero velocity, so the planar bomb
            // delta is exact regardless of the seeded cone rolls.
            NifParticleRules.Definition def =
                NifParticleRules.point(0f, 5f, 0f, 10f, 0f, 0f, 1f, 1f, 1f, 1f);
            def.burstCount = 3;
            NiParticleBomb bomb = new NiParticleBomb();
            bomb.range = 0f;
            bomb.duration = 1f;
            bomb.strength = 50f;
            bomb.startTime = 1f;
            bomb.decayType = NiParticleBomb.DECAY_NONE;
            bomb.symmetryType = NiParticleBomb.SYMMETRY_PLANAR;
            bomb.direction[0] = 1f;
            def.bombs.add(new NifParticleRules.BombSpec(bomb));
            def.hasBomb = true;

            ParticleBursts bursts = new ParticleBursts();
            bursts.spawnFromEmitter(def, 0f, 0f, 0f, 0, 0f, 0f, 0f, 10f);
            assertEquals(3, bursts.liveParticleCount());
            float[] vel = new float[3];
            float[] pos = new float[3];

            // Slot age 0.5 s: before the [1, 2) window, no force.
            bursts.step(0.5f);
            bursts.velocity(0, vel);
            assertEquals(0f, vel[0], 1e-6f);

            // Slot age 1.1 s: inside the window, dv.x = 50 * 1 * 0.6.
            bursts.step(0.6f);
            bursts.velocity(0, vel);
            assertEquals(30f, vel[0], 1e-4f);
            bursts.velocity(2, vel);
            assertEquals(30f, vel[0], 1e-4f);
            bursts.position(0, pos);
            assertEquals(18f, pos[0], 1e-3f);

            // Slot age 2.1 s: past the window, velocity unchanged.
            bursts.step(1f);
            bursts.velocity(0, vel);
            assertEquals(30f, vel[0], 1e-4f);

            // Fail-open: a definition without bombs never gains velocity.
            ParticleBursts plain = new ParticleBursts();
            NifParticleRules.Definition noBomb =
                NifParticleRules.point(0f, 5f, 0f, 10f, 0f, 0f, 1f, 1f, 1f, 1f);
            noBomb.burstCount = 3;
            plain.spawnFromEmitter(noBomb, 0f, 0f, 0f, 0, 0f, 0f, 0f, 10f);
            plain.step(0.6f);
            plain.velocity(0, vel);
            assertEquals(0f, vel[0], 1e-6f);
        } finally {
            DebugVars.particles = was;
        }
    }

    /**
     * Billboard basis hand-computed: normal = -fwd, right = up x
     * normal, up = normal x right (osgParticle default billboard
     * alignment, nifloader.cpp:1366-1466 @ f4bec41 sets none).
     */
    @Test
    void billboardBasisCases() {
        float[] b = new float[9];
        // Camera looking down -Z, up +Y: identity basis.
        ParticleBursts.billboardBasis(0f, 0f, -1f, 0f, 1f, 0f, b);
        assertEquals(1f, b[0], 1e-6f);
        assertEquals(0f, b[1], 1e-6f);
        assertEquals(0f, b[2], 1e-6f);
        assertEquals(0f, b[3], 1e-6f);
        assertEquals(1f, b[4], 1e-6f);
        assertEquals(0f, b[5], 1e-6f);
        assertEquals(0f, b[6], 1e-6f);
        assertEquals(0f, b[7], 1e-6f);
        assertEquals(1f, b[8], 1e-6f);
        // Unnormalised forward gives the same basis.
        ParticleBursts.billboardBasis(0f, 0f, -5f, 0f, 1f, 0f, b);
        assertEquals(1f, b[0], 1e-6f);
        assertEquals(1f, b[8], 1e-6f);
        // Looking down -X, up +Y: normal +X, right -Z, up +Y.
        ParticleBursts.billboardBasis(-1f, 0f, 0f, 0f, 1f, 0f, b);
        assertEquals(0f, b[0], 1e-6f);
        assertEquals(0f, b[1], 1e-6f);
        assertEquals(-1f, b[2], 1e-6f);
        assertEquals(0f, b[3], 1e-6f);
        assertEquals(1f, b[4], 1e-6f);
        assertEquals(0f, b[5], 1e-6f);
        assertEquals(1f, b[6], 1e-6f);
        assertEquals(0f, b[7], 1e-6f);
        assertEquals(0f, b[8], 1e-6f);
        // Looking straight down -Y with up hint +Y (parallel):
        // fallback axis X gives right +Z, up +X, normal +Y.
        ParticleBursts.billboardBasis(0f, -1f, 0f, 0f, 1f, 0f, b);
        assertEquals(0f, b[0], 1e-6f);
        assertEquals(0f, b[1], 1e-6f);
        assertEquals(1f, b[2], 1e-6f);
        assertEquals(1f, b[3], 1e-6f);
        assertEquals(0f, b[4], 1e-6f);
        assertEquals(0f, b[5], 1e-6f);
        assertEquals(0f, b[6], 1e-6f);
        assertEquals(1f, b[7], 1e-6f);
        assertEquals(0f, b[8], 1e-6f);
        // Zero forward defaults to the -Z camera basis.
        ParticleBursts.billboardBasis(0f, 0f, 0f, 0f, 1f, 0f, b);
        assertEquals(1f, b[0], 1e-6f);
        assertEquals(1f, b[4], 1e-6f);
        assertEquals(1f, b[8], 1e-6f);
    }

    /** Column-major matrix: basis columns scaled by size, translation in [12..14]. */
    @Test
    void billboardMatrixCases() {
        float[] basis = new float[9];
        float[] m = new float[16];
        ParticleBursts.billboardBasis(0f, 0f, -1f, 0f, 1f, 0f, basis);
        ParticleBursts.billboardMatrix(basis, 4f, 10f, 20f, 30f, m);
        assertEquals(4f, m[0], 1e-6f);
        assertEquals(4f, m[5], 1e-6f);
        assertEquals(4f, m[10], 1e-6f);
        assertEquals(10f, m[12], 1e-6f);
        assertEquals(20f, m[13], 1e-6f);
        assertEquals(30f, m[14], 1e-6f);
        assertEquals(1f, m[15], 1e-6f);
        assertEquals(0f, m[1] + m[2] + m[3] + m[4] + m[6] + m[7] + m[8] + m[9] + m[11], 0f);
        // Looking down -X at size 2: right column (0,0,-2), normal column (2,0,0).
        ParticleBursts.billboardBasis(-1f, 0f, 0f, 0f, 1f, 0f, basis);
        ParticleBursts.billboardMatrix(basis, 2f, 1f, 2f, 3f, m);
        assertEquals(0f, m[0], 1e-6f);
        assertEquals(-2f, m[2], 1e-6f);
        assertEquals(2f, m[5], 1e-6f);
        assertEquals(2f, m[8], 1e-6f);
        assertEquals(0f, m[10], 1e-6f);
        assertEquals(3f, m[14], 1e-6f);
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
