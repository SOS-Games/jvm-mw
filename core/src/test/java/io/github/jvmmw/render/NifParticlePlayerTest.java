package io.github.jvmmw.render;

import io.github.jvmmw.debug.DebugVars;
import io.github.jvmmw.nif.NiAlphaProperty;
import io.github.jvmmw.nif.NiGravity;
import io.github.jvmmw.nif.NiParticleColorModifier;
import io.github.jvmmw.nif.NiParticleGrowFade;
import io.github.jvmmw.nif.NiParticleNode;
import io.github.jvmmw.nif.NiParticleRotation;
import io.github.jvmmw.nif.NiParticleSystemController;
import io.github.jvmmw.nif.NiParticlesData;
import io.github.jvmmw.nif.NiSourceTexture;
import io.github.jvmmw.nif.NiTexturingProperty;
import io.github.jvmmw.nif.NifRecord;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Retained-data playback (nifloader.cpp:1246-1335,1401-1402 and
 * particle.cpp:203-347 @ f4bec41) driven headlessly: definitions
 * built from hand-made retained records, seeded RNG, no GL attach.
 */
class NifParticlePlayerTest {

    private static NifParticleRules.Definition pointDef(float rate, float lifetime) {
        return NifParticleRules.point(rate, lifetime, 0f, 10f, 100f, 100f, 1f, 1f, 1f, 1f);
    }

    @Test
    void emissionRateResolvesLoaderRules() {
        NiParticleSystemController ctrl = new NiParticleSystemController();
        ctrl.lifetime = 0.35f;
        ctrl.lifetimeVariation = 0.1f;
        for (int i = 0; i < 100; i++) {
            ctrl.particles.add(new NiParticleSystemController.ParticleInfo());
        }
        // Auto rate: 100 / (0.35 + 0.1/2) = 250/s (nifloader.cpp:1312-1313).
        assertEquals(250f, NifParticleRules.emissionRate(ctrl), 1e-4f);
        // No-auto-adjust: literal birth rate (nifloader.cpp:1307-1308).
        ctrl.emitFlags = NiParticleSystemController.EMIT_FLAG_NO_AUTO_ADJUST;
        ctrl.birthRate = 42f;
        assertEquals(42f, NifParticleRules.emissionRate(ctrl), 0f);
        // Zero lifetime and variation: silent (nifloader.cpp:1309-1310).
        ctrl.emitFlags = 0;
        ctrl.lifetime = 0f;
        ctrl.lifetimeVariation = 0f;
        assertEquals(0f, NifParticleRules.emissionRate(ctrl), 0f);
    }

    @Test
    void shooterMathMatchesPin() {
        assertEquals(90f, NifParticleRules.shooterSpeed(40f, 140f, 0.5f), 1e-6f);
        assertEquals(40f, NifParticleRules.shooterSpeed(40f, 140f, 0f), 1e-6f);

        float[] dir = new float[3];
        NifParticleRules.coneDirection(0f, 0f, 0f, 0f, 0.5f, 0.5f, dir);
        assertEquals(0f, dir[0], 1e-6f);
        assertEquals(0f, dir[1], 1e-6f);
        assertEquals(1f, dir[2], 1e-6f);

        // Vertical spread extremes: vdir = ±PI/2 about Y (particle.cpp:206-209).
        float[] plus = new float[3];
        float[] minus = new float[3];
        NifParticleRules.coneDirection(0f, 0f, 0f, (float) (Math.PI / 2), 0.5f, 1f, plus);
        NifParticleRules.coneDirection(0f, 0f, 0f, (float) (Math.PI / 2), 0.5f, 0f, minus);
        assertEquals(1f, plus[0], 1e-5f);
        assertEquals(0f, plus[1], 1e-5f);
        assertEquals(-1f, minus[0], 1e-5f);

        // Variation is added, floored at float epsilon (particle.cpp:215-216).
        assertEquals(0.5f, NifParticleRules.burstLifetime(0.5f, 0f, 0.75f), 1e-6f);
        assertEquals(1.1920929E-7f, NifParticleRules.burstLifetime(0f, 0f, 0.5f), 0f);
        assertEquals(0.4f, NifParticleRules.burstLifetime(0.35f, 0.1f, 0.5f), 1e-6f);

        // GrowFadeAffector (particle.cpp:246-254).
        assertEquals(0f, NifParticleRules.growFadeSize(10f, 0f, 1f, 0.05f, 0.15f), 1e-6f);
        assertEquals(10f, NifParticleRules.growFadeSize(10f, 0.05f, 1f, 0.05f, 0.15f), 1e-6f);
        assertEquals(10f, NifParticleRules.growFadeSize(10f, 0.5f, 1f, 0.05f, 0.15f), 1e-6f);
        assertEquals(5f, NifParticleRules.growFadeSize(10f, 0.925f, 1f, 0.05f, 0.15f), 1e-5f);
        // No modifier (both times zero): constant size.
        assertEquals(10f, NifParticleRules.growFadeSize(10f, 0f, 1f, 0f, 0f), 1e-6f);
    }

    @Test
    void countOverTimeTracksRateTimesLife() {
        boolean was = DebugVars.particles;
        DebugVars.particles = true;
        try {
            // 10/s at 0.5 s life: steady state is rate*life = 5 live.
            NifParticlePlayer player = new NifParticlePlayer(pointDef(10f, 0.5f), new Random(7L));
            player.spawn(0f, 0f, 0f, NifParticlePlayer.IDENTITY_BASIS);
            assertEquals(0, player.liveCount());
            for (int i = 0; i < 40; i++) {
                player.update(0.05f);
            }
            int live = player.liveCount();
            assertTrue(live >= 4 && live <= 6, "steady-state live=" + live);
        } finally {
            DebugVars.particles = was;
        }
    }

    @Test
    void burstDiesAtLifetime() {
        boolean was = DebugVars.particles;
        DebugVars.particles = true;
        try {
            NifParticlePlayer player = new NifParticlePlayer(pointDef(0f, 0.5f), new Random(11L));
            player.spawn(0f, 0f, 0f, NifParticlePlayer.IDENTITY_BASIS);
            player.emitBurst(3);
            assertEquals(3, player.liveCount());
            player.update(0.4f);
            assertEquals(3, player.liveCount());
            player.update(0.2f);
            assertEquals(0, player.liveCount());
        } finally {
            DebugVars.particles = was;
        }
    }

    @Test
    void positionsBoundedBySpeedTimesLife() {
        boolean was = DebugVars.particles;
        DebugVars.particles = true;
        try {
            // Fixed speed 100, no box volume, no gravity: no live
            // particle may pass speed*life from the origin.
            NifParticlePlayer player = new NifParticlePlayer(pointDef(0f, 0.5f), new Random(23L));
            player.spawn(10f, 20f, 30f, NifParticlePlayer.IDENTITY_BASIS);
            player.emitBurst(24);
            float[] pos = new float[3];
            for (int step = 0; step < 5; step++) {
                player.update(0.1f);
                for (int slot = 0; slot < player.capacity(); slot++) {
                    if (player.life(slot) <= 0f || player.age(slot) >= player.life(slot)) {
                        continue;
                    }
                    player.position(slot, pos);
                    double dist = Math.sqrt(Math.pow(pos[0] - 10f, 2)
                        + Math.pow(pos[1] - 20f, 2) + Math.pow(pos[2] - 30f, 2));
                    assertTrue(dist <= 100f * player.age(slot) + 1e-3f,
                        "slot " + slot + " dist=" + dist + " age=" + player.age(slot));
                    assertTrue(dist <= 50f + 1e-3f, "slot " + slot + " dist=" + dist);
                }
            }
            assertEquals(0, player.liveCount());
        } finally {
            DebugVars.particles = was;
        }
    }

    @Test
    void growFadeAndGravityPlayFromDefinition() {
        boolean was = DebugVars.particles;
        DebugVars.particles = true;
        try {
            NifParticleRules.Definition def = pointDef(0f, 1f);
            def.speedMin = 0f;
            def.speedMax = 0f;
            def.growTime = 0.2f;
            def.fadeTime = 0.3f;
            NifParticlePlayer player = new NifParticlePlayer(def, new Random(5L));
            player.spawn(0f, 0f, 0f, NifParticlePlayer.IDENTITY_BASIS);
            player.emitBurst(1);
            assertEquals(0f, player.size(0), 1e-6f);
            player.update(0.1f);
            assertEquals(5f, player.size(0), 1e-4f);
            player.update(0.1f);
            assertEquals(10f, player.size(0), 1e-6f);
            player.update(0.65f);
            // age 0.85, remaining 0.15 of 0.3 fade: half size.
            assertEquals(5f, player.size(0), 1e-4f);

            // Wind gravity: dv = dir * force * dt * 1.6 (particle.cpp:329).
            NiGravity gravity = new NiGravity();
            gravity.force = 10f;
            gravity.type = NiGravity.FORCE_WIND;
            gravity.direction[2] = -1f;
            NifParticleRules.Definition gdef = NifParticleRules.fromController(
                new NiParticleSystemController(), null);
            gdef.rate = 0f;
            gdef.lifetime = 2f;
            gdef.speedMin = 0f;
            gdef.speedMax = 0f;
            gdef.gravities.add(new NifParticleRules.GravitySpec(gravity));
            NifParticlePlayer falling = new NifParticlePlayer(gdef, new Random(3L));
            falling.spawn(0f, 0f, 0f, NifParticlePlayer.IDENTITY_BASIS);
            falling.emitBurst(1);
            falling.update(0.1f);
            float[] vel = new float[3];
            falling.velocity(0, vel);
            assertEquals(-1.6f, vel[2], 1e-5f);
            float[] pos = new float[3];
            falling.position(0, pos);
            assertTrue(pos[2] < 0f, "wind gravity should pull down, z=" + pos[2]);
        } finally {
            DebugVars.particles = was;
        }
    }

    @Test
    void quotaCapsPoolAndToggleGatesEmission() {
        boolean was = DebugVars.particles;
        try {
            NifParticleRules.Definition def = pointDef(0f, 5f);
            def.quota = 4;
            NifParticlePlayer player = new NifParticlePlayer(def, new Random(9L));
            assertEquals(4, player.capacity());
            DebugVars.particles = true;
            player.spawn(0f, 0f, 0f, NifParticlePlayer.IDENTITY_BASIS);
            player.emitBurst(10);
            assertEquals(4, player.liveCount());

            DebugVars.particles = false;
            NifParticlePlayer off = new NifParticlePlayer(pointDef(100f, 5f), new Random(9L));
            off.spawn(0f, 0f, 0f, NifParticlePlayer.IDENTITY_BASIS);
            off.emitBurst(5);
            off.update(0.5f);
            assertEquals(0, off.liveCount());
        } finally {
            DebugVars.particles = was;
        }
    }

    @Test
    void bindWalksControllerModifierAndMaterialChains() {
        // Records layout: 0 node, 1 controller, 2 growfade, 3 gravity,
        // 4 colour modifier, 5 data, 6 texturing, 7 texture, 8 alpha.
        NiParticleNode node = new NiParticleNode();
        NiParticleSystemController ctrl = new NiParticleSystemController();
        ctrl.speed = 80f;
        ctrl.speedVariation = 40f;
        ctrl.lifetime = 2f;
        ctrl.lifetimeVariation = 0.5f;
        ctrl.initialSize = 6f;
        ctrl.initialColor[0] = 0.25f;
        ctrl.initialColor[1] = 0.5f;
        ctrl.initialColor[2] = 0.75f;
        ctrl.initialColor[3] = 0.9f;
        ctrl.emitterDimensions[0] = 10f;
        ctrl.emitterDimensions[1] = 20f;
        ctrl.emitterDimensions[2] = 30f;
        ctrl.emitter = 42;
        ctrl.modifier = 2;

        NiParticleGrowFade growFade = new NiParticleGrowFade();
        growFade.growTime = 0.25f;
        growFade.fadeTime = 0.4f;
        growFade.next = 3;
        NiGravity gravity = new NiGravity();
        gravity.force = 12f;
        gravity.type = NiGravity.FORCE_POINT;
        gravity.position[2] = 50f;
        gravity.next = 4;
        NiParticleColorModifier color = new NiParticleColorModifier();
        color.data = 99;

        NiParticlesData data = new NiParticlesData();
        data.numParticles = 300;
        data.activeCount = 0;
        data.vertices = new float[] {0f, 0f, 0f};
        data.sizes = new float[] {2f};

        NiTexturingProperty texturing = new NiTexturingProperty();
        NiTexturingProperty.TextureSlot slot = new NiTexturingProperty.TextureSlot();
        slot.enabled = true;
        slot.source = 7;
        texturing.textures.add(slot);
        NiSourceTexture texture = new NiSourceTexture();
        texture.file = "textures\\smoke.dds";
        NiAlphaProperty alpha = new NiAlphaProperty();
        alpha.flags = NiAlphaProperty.FLAG_BLEND;

        List<NifRecord> records = new ArrayList<>(List.of(
            node, ctrl, growFade, gravity, color, data, texturing, texture, alpha));
        node.controller = 1;
        node.data = 5;
        node.properties.add(6);
        node.properties.add(8);

        NifParticleRules.Definition def = NifParticleRules.bind(records, node);
        assertNotNull(def);
        assertEquals(60f, def.speedMin, 1e-6f);
        assertEquals(100f, def.speedMax, 1e-6f);
        assertEquals(2f, def.lifetime, 0f);
        assertEquals(6f, def.initialSize, 0f);
        assertEquals(0.5f, def.initialColor[1], 0f);
        assertEquals(5f, def.halfExtents[0], 0f);
        assertEquals(15f, def.halfExtents[2], 0f);
        assertEquals(300, def.quota);
        assertEquals(42, def.emitterIndex);
        assertEquals(0.25f, def.growTime, 0f);
        assertEquals(0.4f, def.fadeTime, 0f);
        assertEquals(1, def.gravities.size());
        assertEquals(NiGravity.FORCE_POINT, def.gravities.get(0).type);
        assertEquals(99, def.colorModifierData);
        assertNull(def.colorKeyTimes);
        assertEquals("textures\\smoke.dds", def.texturePath);
        assertTrue(def.alphaBlend);
        assertFalse(def.hasBomb || def.hasRotation || def.hasCollider);

        // No particle controller in chain: unbound.
        NiParticleNode bare = new NiParticleNode();
        assertNull(NifParticleRules.bind(records, bare));
    }

    @Test
    void rotationModifierBindsPresenceOnlyAndChainContinues() {
        // Upstream parses NiParticleRotation (particle.hpp:111-118,
        // particle.cpp:100-107 @ f4bec41; parser fields pinned in
        // NifParticleTest) but the loader branch is an explicit
        // no-op (nifloader.cpp:1212-1215 @ f4bec41): bind retains
        // only the presence flag, never plays axis/speed, and the
        // chain walk continues past the rotation record.
        // Records layout: 0 node, 1 controller, 2 rotation, 3 gravity.
        NiParticleNode node = new NiParticleNode();
        NiParticleSystemController ctrl = new NiParticleSystemController();
        ctrl.lifetime = 2f;
        ctrl.initialSize = 4f;
        ctrl.modifier = 2;
        NiParticleRotation rot = new NiParticleRotation();
        rot.randomInitialAxis = true;
        rot.initialAxis[1] = 1f;
        rot.rotationSpeed = 2.5f;
        rot.next = 3;
        NiGravity gravity = new NiGravity();
        gravity.force = 12f;
        gravity.type = NiGravity.FORCE_POINT;

        List<NifRecord> records = new ArrayList<>(List.of(node, ctrl, rot, gravity));
        node.controller = 1;
        node.data = -1;

        NifParticleRules.Definition def = NifParticleRules.bind(records, node);
        assertNotNull(def);
        assertTrue(def.hasRotation);
        assertFalse(def.hasBomb || def.hasCollider);
        assertEquals(1, def.gravities.size());
        // Fields stay on the retained record, untouched by bind.
        assertTrue(rot.randomInitialAxis);
        assertEquals(1f, rot.initialAxis[1], 1e-6f);
        assertEquals(2.5f, rot.rotationSpeed, 1e-6f);
        // Defaults: no rotation record anywhere above sets the flag.
        assertFalse(new NifParticleRules.Definition().hasRotation);
        assertFalse(pointDef(1f, 1f).hasRotation);
        assertFalse(NifParticleRules.fromController(ctrl, null).hasRotation);
    }

    @Test
    void storedParticlesSeedThroughBasis() {
        boolean was = DebugVars.particles;
        DebugVars.particles = true;
        try {
            NiParticleSystemController ctrl = new NiParticleSystemController();
            ctrl.lifetime = 2f;
            ctrl.initialSize = 4f;
            NiParticleSystemController.ParticleInfo live =
                new NiParticleSystemController.ParticleInfo();
            live.velocity[2] = 30f;
            live.age = 0.25f;
            live.lifespan = 1.5f;
            live.code = 0;
            NiParticleSystemController.ParticleInfo dead =
                new NiParticleSystemController.ParticleInfo();
            dead.lifespan = 0f;
            dead.code = 1;
            ctrl.particles.add(live);
            ctrl.particles.add(dead);

            NiParticlesData data = new NiParticlesData();
            data.numParticles = 8;
            data.activeCount = 2;
            data.vertices = new float[] {0f, 0f, 5f, 9f, 9f, 9f};
            data.sizes = new float[] {3f, 1f};

            NifParticleRules.Definition def = NifParticleRules.fromController(ctrl, data);
            NifParticlePlayer player = new NifParticlePlayer(def, new Random(1L));
            // Basis rotating local +Z onto caller +X (row-major).
            float[] basis = {0f, 0f, 1f, 0f, 1f, 0f, -1f, 0f, 0f};
            player.spawn(100f, 0f, 0f, basis);
            assertEquals(1, player.liveCount());
            float[] pos = new float[3];
            player.position(0, pos);
            assertEquals(105f, pos[0], 1e-5f);
            assertEquals(0f, pos[1], 1e-5f);
            assertEquals(0f, pos[2], 1e-5f);
            float[] vel = new float[3];
            player.velocity(0, vel);
            assertEquals(30f, vel[0], 1e-5f);
            assertEquals(0.25f, player.age(0), 1e-6f);
            assertEquals(1.5f, player.life(0), 0f);
            // initialSize * data size entry (nifloader.cpp:1282-1284).
            assertEquals(12f, player.size(0), 1e-5f);
        } finally {
            DebugVars.particles = was;
        }
    }

    @Test
    void colorCurveFallsBackToInitialColor() {
        NifParticleRules.Definition def = pointDef(0f, 1f);
        def.initialColor[0] = 0.2f;
        def.initialColor[1] = 0.4f;
        def.initialColor[2] = 0.6f;
        def.initialColor[3] = 0.8f;
        float[] out = new float[4];
        NifParticleRules.colorAt(def, 0.5f, 1f, out);
        assertEquals(0.2f, out[0], 0f);
        assertEquals(0.8f, out[3], 0f);

        // With keys supplied (parser retention pending), age/life interpolates.
        def.colorKeyTimes = new float[] {0f, 1f};
        def.colorKeyColors = new float[] {0f, 0f, 0f, 1f, 1f, 1f, 1f, 0f};
        NifParticleRules.colorAt(def, 0.25f, 1f, out);
        assertEquals(0.25f, out[0], 1e-6f);
        assertEquals(0.75f, out[3], 1e-6f);
        NifParticleRules.colorAt(def, 5f, 1f, out);
        assertEquals(1f, out[0], 0f);
    }

    private static NifParticleRules.Definition stillDef() {
        // Zero speed, zero box volume: fresh particles land exactly
        // on the anchor origin regardless of the seeded RNG.
        NifParticleRules.Definition def = pointDef(0f, 5f);
        def.speedMin = 0f;
        def.speedMax = 0f;
        return def;
    }

    @Test
    void followMovesEmissionNotLiveParticles() {
        boolean was = DebugVars.particles;
        DebugVars.particles = true;
        try {
            NifParticlePlayer player = new NifParticlePlayer(stillDef(), new Random(31L));
            player.spawn(0f, 0f, 0f, NifParticlePlayer.IDENTITY_BASIS);
            player.emitBurst(1);
            // Mover travels +10 x: only the emission anchor follows.
            player.follow(10f, 0f, 0f, NifParticlePlayer.IDENTITY_BASIS);
            player.update(0.1f);
            float[] pos = new float[3];
            player.position(0, pos);
            // Pre-spawned particle keeps its world trajectory (zero
            // velocity upstream: particle.cpp:211-212 @ f4bec41) and
            // its age is not reset by the follow.
            assertEquals(0f, pos[0], 1e-6f);
            assertEquals(0f, pos[1], 1e-6f);
            assertEquals(0f, pos[2], 1e-6f);
            assertEquals(0.1f, player.age(0), 1e-6f);
            assertEquals(1, player.liveCount());
            player.emitBurst(1);
            player.position(1, pos);
            assertEquals(10f, pos[0], 1e-6f);
            assertEquals(0f, pos[1], 1e-6f);
            assertEquals(0f, pos[2], 1e-6f);
            float[] anchor = new float[3];
            player.anchorOrigin(anchor);
            assertEquals(10f, anchor[0], 0f);
        } finally {
            DebugVars.particles = was;
        }
    }

    @Test
    void doorSweepBasisRotatesEmissionBox() {
        boolean was = DebugVars.particles;
        DebugVars.particles = true;
        try {
            // Same seed, same local box offset; a 90-degree door
            // swing (local +X onto caller +Y) must move the offset.
            NifParticleRules.Definition flatDef = stillDef();
            flatDef.halfExtents[0] = 10f;
            NifParticlePlayer flat = new NifParticlePlayer(flatDef, new Random(42L));
            flat.spawn(0f, 0f, 0f, NifParticlePlayer.IDENTITY_BASIS);
            flat.emitBurst(1);
            float[] flatPos = new float[3];
            flat.position(0, flatPos);

            NifParticleRules.Definition doorDef = stillDef();
            doorDef.halfExtents[0] = 10f;
            NifParticlePlayer door = new NifParticlePlayer(doorDef, new Random(42L));
            door.spawn(0f, 0f, 0f, NifParticlePlayer.IDENTITY_BASIS);
            float[] rz90 = {0f, -1f, 0f, 1f, 0f, 0f, 0f, 0f, 1f};
            door.follow(0f, 0f, 0f, rz90);
            door.emitBurst(1);
            float[] doorPos = new float[3];
            door.position(0, doorPos);
            assertEquals(0f, doorPos[0], 1e-6f);
            assertEquals(flatPos[0], doorPos[1], 1e-6f);
            assertEquals(0f, doorPos[2], 1e-6f);
            float[] basis = new float[9];
            door.anchorBasis(basis);
            for (int i = 0; i < 9; i++) {
                assertEquals(rz90[i], basis[i], 0f);
            }
        } finally {
            DebugVars.particles = was;
        }
    }

    @Test
    void followRemapsGravityLikeBeginOperate() {
        boolean was = DebugVars.particles;
        DebugVars.particles = true;
        try {
            // Wind gravity local -Z, force 10: dv = dir*10*dt*1.6
            // (particle.cpp:329 @ f4bec41). Basis local +Z -> caller
            // +X, so local -Z maps to caller -X: dv = (-1.6, 0, 0)
            // at dt 0.1, and the same update integrates x by -0.16.
            NiGravity gravity = new NiGravity();
            gravity.force = 10f;
            gravity.type = NiGravity.FORCE_WIND;
            gravity.direction[2] = -1f;
            NifParticleRules.Definition def = NifParticleRules.fromController(
                new NiParticleSystemController(), null);
            def.rate = 0f;
            def.lifetime = 2f;
            def.speedMin = 0f;
            def.speedMax = 0f;
            def.gravities.add(new NifParticleRules.GravitySpec(gravity));
            NifParticlePlayer player = new NifParticlePlayer(def, new Random(3L));
            player.spawn(0f, 0f, 0f, NifParticlePlayer.IDENTITY_BASIS);
            float[] basis = {0f, 0f, 1f, 0f, 1f, 0f, -1f, 0f, 0f};
            player.follow(0f, 0f, 0f, basis);
            player.emitBurst(1);
            player.update(0.1f);
            float[] vel = new float[3];
            player.velocity(0, vel);
            assertEquals(-1.6f, vel[0], 1e-5f);
            assertEquals(0f, vel[1], 1e-6f);
            assertEquals(0f, vel[2], 1e-6f);
            float[] pos = new float[3];
            player.position(0, pos);
            assertEquals(-0.16f, pos[0], 1e-5f);
        } finally {
            DebugVars.particles = was;
        }
    }

    @Test
    void followBeforeSpawnAndStaticAnchorAreNoOps() {
        boolean was = DebugVars.particles;
        DebugVars.particles = true;
        try {
            NifParticlePlayer player = new NifParticlePlayer(stillDef(), new Random(13L));
            player.follow(99f, 0f, 0f, NifParticlePlayer.IDENTITY_BASIS);
            player.spawn(5f, 6f, 7f, NifParticlePlayer.IDENTITY_BASIS);
            player.emitBurst(1);
            float[] pos = new float[3];
            player.position(0, pos);
            assertEquals(5f, pos[0], 1e-6f);
            assertEquals(6f, pos[1], 1e-6f);
            assertEquals(7f, pos[2], 1e-6f);
            // Unchanged anchor (and null-basis identity) leaves the
            // live particle integrating exactly as before.
            player.follow(5f, 6f, 7f, NifParticlePlayer.IDENTITY_BASIS);
            player.follow(5f, 6f, 7f, null);
            player.update(0.1f);
            player.position(0, pos);
            assertEquals(5f, pos[0], 1e-6f);
            assertEquals(6f, pos[1], 1e-6f);
            assertEquals(7f, pos[2], 1e-6f);
            assertEquals(0.1f, player.age(0), 1e-6f);
            assertEquals(1, player.liveCount());
            float[] basis = new float[9];
            player.anchorBasis(basis);
            for (int i = 0; i < 9; i++) {
                assertEquals(NifParticlePlayer.IDENTITY_BASIS[i], basis[i], 0f);
            }
        } finally {
            DebugVars.particles = was;
        }
    }
}
