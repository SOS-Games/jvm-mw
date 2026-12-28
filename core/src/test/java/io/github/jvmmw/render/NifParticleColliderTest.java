package io.github.jvmmw.render;

import io.github.jvmmw.debug.DebugVars;
import io.github.jvmmw.nif.NiParticleCollider;
import io.github.jvmmw.nif.NiParticleNode;
import io.github.jvmmw.nif.NiParticleSystemController;
import io.github.jvmmw.nif.NiPlanarCollider;
import io.github.jvmmw.nif.NiSphericalCollider;
import io.github.jvmmw.nif.NifRecord;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Collider bounce playback (nifloader.cpp:1219-1235 and
 * particle.cpp:646-739 @ f4bec41) driven headlessly: pure
 * reflect/push-out rules, bind from retained records, and the
 * player/burst integrators. Upstream plays bounce only —
 * spawnOnCollision/dieOnCollision (parsed >= 4.2.0.2,
 * particle.cpp:73-77) have no reader outside components/nif,
 * so they stay retained-only here too.
 */
class NifParticleColliderTest {

    private static NiPlanarCollider planarRecord(float bounce, float z) {
        NiPlanarCollider rec = new NiPlanarCollider();
        rec.bounceFactor = bounce;
        rec.extents[0] = 100f;
        rec.extents[1] = 100f;
        rec.position[2] = z;
        rec.xVector[0] = 1f;
        rec.yVector[1] = 1f;
        rec.planeNormal[2] = -1f;
        return rec;
    }

    private static NiSphericalCollider sphericalRecord(float bounce, float radius, float z) {
        NiSphericalCollider rec = new NiSphericalCollider();
        rec.bounceFactor = bounce;
        rec.radius = radius;
        rec.center[2] = z;
        return rec;
    }

    // Plane z=10, normal -Z (front side is z<10), particle
    // crosses from z=5 to z=15 moving +Z at 100: contact at
    // the interpolated z=10, velocity reflected * 0.5.
    @Test
    void planarBounceReflectsAndPushesOut() {
        float[] pos = {0f, 0f, 15f};
        float[] vel = {0f, 0f, 100f};
        boolean hit = NifParticleRules.applyPlanarCollider(0.5f,
            0f, 0f, -1f, 0f, 0f, 10f,
            1f, 0f, 0f, 0f, 1f, 0f,
            100f, 100f, 0f, 0f, 5f, pos, vel);
        assertTrue(hit);
        assertEquals(10f, pos[2], 1e-5f);
        assertEquals(0f, pos[0], 1e-6f);
        assertEquals(-50f, vel[2], 1e-5f);
        assertEquals(0f, vel[0], 1e-6f);
    }

    @Test
    void planarMissesLeaveStateUntouched() {
        // Moving away from the plane.
        float[] pos = {0f, 0f, 5f};
        float[] vel = {0f, 0f, -100f};
        assertFalse(NifParticleRules.applyPlanarCollider(1f,
            0f, 0f, -1f, 0f, 0f, 10f, 1f, 0f, 0f, 0f, 1f, 0f,
            100f, 100f, 0f, 0f, 15f, pos, vel));
        assertEquals(5f, pos[2], 0f);
        assertEquals(-100f, vel[2], 0f);

        // Already behind the plane, still moving across it.
        pos[2] = 15f;
        vel[2] = 100f;
        assertFalse(NifParticleRules.applyPlanarCollider(1f,
            0f, 0f, -1f, 0f, 0f, 10f, 1f, 0f, 0f, 0f, 1f, 0f,
            100f, 100f, 0f, 0f, 20f, pos, vel));
        assertEquals(15f, pos[2], 0f);
        assertEquals(100f, vel[2], 0f);

        // Crosses outside the extents rectangle (half width 5).
        pos[0] = 40f;
        pos[2] = 15f;
        vel[0] = 0f;
        vel[2] = 100f;
        assertFalse(NifParticleRules.applyPlanarCollider(1f,
            0f, 0f, -1f, 0f, 0f, 10f, 1f, 0f, 0f, 0f, 1f, 0f,
            10f, 10f, 40f, 0f, 5f, pos, vel));
        assertEquals(15f, pos[2], 0f);
        assertEquals(100f, vel[2], 0f);
    }

    // Sphere centre z=10 radius 5, particle from origin moving
    // +Z at 100 for dt=0.2: swept contact at z=5, head-on
    // normal -Z, bounce 0.6 -> vz=-60.
    @Test
    void sphericalBounceReflectsAtContact() {
        float[] pos = {0f, 0f, 20f};
        float[] vel = {0f, 0f, 100f};
        boolean hit = NifParticleRules.applySphericalCollider(0.6f,
            0f, 0f, 10f, 5f, 0f, 0f, 0f, 0.2f, pos, vel);
        assertTrue(hit);
        assertEquals(5f, pos[2], 1e-4f);
        assertEquals(-60f, vel[2], 1e-4f);

        // Miss: passes beside the sphere.
        pos = new float[] {0f, 0f, 20f};
        vel = new float[] {0f, 100f, 0f};
        assertFalse(NifParticleRules.applySphericalCollider(1f,
            0f, 0f, 10f, 5f, 0f, -20f, 0f, 0.4f, pos, vel));
        assertEquals(20f, pos[2], 0f);

        // Starts inside at z=12 moving toward the centre:
        // pushed out to the z=15 surface and reflected.
        pos = new float[] {0f, 0f, 12f};
        vel = new float[] {0f, 0f, -50f};
        assertTrue(NifParticleRules.applySphericalCollider(1f,
            0f, 0f, 10f, 5f, 0f, 0f, 12f, 0.1f, pos, vel));
        assertEquals(15f, pos[2], 1e-5f);
        assertEquals(50f, vel[2], 1e-5f);
    }

    @Test
    void garbageCollidersFailOpen() {
        float[] pos = {0f, 0f, 15f};
        float[] vel = {0f, 0f, 100f};
        // NaN bounce.
        assertFalse(NifParticleRules.applyPlanarCollider(Float.NaN,
            0f, 0f, -1f, 0f, 0f, 10f, 1f, 0f, 0f, 0f, 1f, 0f,
            100f, 100f, 0f, 0f, 5f, pos, vel));
        // Zero plane normal.
        assertFalse(NifParticleRules.applyPlanarCollider(1f,
            0f, 0f, 0f, 0f, 0f, 10f, 1f, 0f, 0f, 0f, 1f, 0f,
            100f, 100f, 0f, 0f, 5f, pos, vel));
        // Null state arrays.
        assertFalse(NifParticleRules.applyPlanarCollider(1f,
            0f, 0f, -1f, 0f, 0f, 10f, 1f, 0f, 0f, 0f, 1f, 0f,
            100f, 100f, 0f, 0f, 5f, null, vel));
        assertEquals(15f, pos[2], 0f);
        assertEquals(100f, vel[2], 0f);

        // Negative radius and non-positive dt.
        assertFalse(NifParticleRules.applySphericalCollider(1f,
            0f, 0f, 10f, -5f, 0f, 0f, 0f, 0.2f, pos, vel));
        assertFalse(NifParticleRules.applySphericalCollider(1f,
            0f, 0f, 10f, 5f, 0f, 0f, 0f, 0f, pos, vel));
        assertEquals(15f, pos[2], 0f);
        assertEquals(100f, vel[2], 0f);

        // reflectVelocity copies through on garbage.
        float[] out = new float[3];
        NifParticleRules.reflectVelocity(1f, 2f, 3f, 0f, 0f, 0f, 1f, out);
        assertEquals(1f, out[0], 0f);
        assertEquals(3f, out[2], 0f);
    }

    @Test
    void bindCopiesColliderSpecsAndKeepsChain() {
        // Records: 0 node, 1 controller (collider=2), 2 planar
        // (next=3), 3 spherical.
        NiParticleNode node = new NiParticleNode();
        NiParticleSystemController ctrl = new NiParticleSystemController();
        ctrl.lifetime = 2f;
        ctrl.initialSize = 4f;
        ctrl.collider = 2;
        NiPlanarCollider planar = planarRecord(0.4f, 7f);
        planar.dieOnCollision = true;
        planar.next = 3;
        NiSphericalCollider spherical = sphericalRecord(0.6f, 5f, 9f);

        List<NifRecord> records = new ArrayList<>(List.of(node, ctrl, planar, spherical));
        node.controller = 1;
        node.data = -1;

        NifParticleRules.Definition def = NifParticleRules.bind(records, node);
        assertNotNull(def);
        assertTrue(def.hasCollider);
        assertEquals(1, def.planarColliders.size());
        assertEquals(0.4f, def.planarColliders.get(0).bounceFactor, 0f);
        assertEquals(7f, def.planarColliders.get(0).position[2], 0f);
        assertEquals(-1f, def.planarColliders.get(0).planeNormal[2], 0f);
        // Retained-only at the pin: carried on the spec, never played.
        assertTrue(def.planarColliders.get(0).dieOnCollision);
        assertEquals(1, def.sphericalColliders.size());
        assertEquals(0.6f, def.sphericalColliders.get(0).bounceFactor, 0f);
        assertEquals(5f, def.sphericalColliders.get(0).radius, 0f);

        // A bare NiParticleCollider record: presence flag only,
        // no playable geometry (fail-open).
        NiParticleCollider bare = new NiParticleCollider();
        bare.bounceFactor = 0.9f;
        ctrl.collider = 2;
        List<NifRecord> bareRecords = new ArrayList<>(List.of(node, ctrl, bare));
        NifParticleRules.Definition bareDef = NifParticleRules.bind(bareRecords, node);
        assertNotNull(bareDef);
        assertTrue(bareDef.hasCollider);
        assertTrue(bareDef.planarColliders.isEmpty());
        assertTrue(bareDef.sphericalColliders.isEmpty());
    }

    private static NifParticleRules.Definition straightDef() {
        // Cone pinned to +Z with fixed speed, so fresh particles
        // are deterministic regardless of the seeded rolls.
        NiParticleSystemController ctrl = new NiParticleSystemController();
        ctrl.speed = 100f;
        ctrl.speedVariation = 0f;
        ctrl.lifetime = 5f;
        ctrl.initialSize = 4f;
        NifParticleRules.Definition def = NifParticleRules.fromController(ctrl, null);
        def.rate = 0f;
        return def;
    }

    @Test
    void playerBouncesOffPlanarCollider() {
        boolean was = DebugVars.particles;
        DebugVars.particles = true;
        try {
            NifParticleRules.Definition def = straightDef();
            def.planarColliders.add(new NifParticleRules.PlanarColliderSpec(planarRecord(0.5f, 10f)));
            def.hasCollider = true;
            NifParticlePlayer player = new NifParticlePlayer(def, new Random(3L));
            player.spawn(0f, 0f, 0f, NifParticlePlayer.IDENTITY_BASIS);
            player.emitBurst(1);
            player.update(0.2f);
            float[] pos = new float[3];
            float[] vel = new float[3];
            player.position(0, pos);
            player.velocity(0, vel);
            assertEquals(10f, pos[2], 1e-4f);
            assertEquals(-50f, vel[2], 1e-4f);
            assertEquals(1, player.liveCount());
            // Moving away now: no re-trigger, plain integration.
            player.update(0.1f);
            player.position(0, pos);
            assertEquals(5f, pos[2], 1e-4f);
        } finally {
            DebugVars.particles = was;
        }
    }

    @Test
    void playerBouncesOffSphericalColliderAndFollowsAnchor() {
        boolean was = DebugVars.particles;
        DebugVars.particles = true;
        try {
            NifParticleRules.Definition def = straightDef();
            def.sphericalColliders.add(
                new NifParticleRules.SphericalColliderSpec(sphericalRecord(1f, 5f, 10f)));
            def.hasCollider = true;
            NifParticlePlayer player = new NifParticlePlayer(def, new Random(3L));
            player.spawn(0f, 0f, 0f, NifParticlePlayer.IDENTITY_BASIS);
            // follow() remaps collider geometry with the anchor:
            // centre moves to z=30 before the burst spawns at z=20.
            player.follow(0f, 0f, 20f, NifParticlePlayer.IDENTITY_BASIS);
            player.emitBurst(1);
            player.update(0.2f);
            float[] pos = new float[3];
            float[] vel = new float[3];
            player.position(0, pos);
            player.velocity(0, vel);
            // Swept contact at z = 30 - 5 = 25, full reflect.
            assertEquals(25f, pos[2], 1e-3f);
            assertEquals(-100f, vel[2], 1e-3f);
        } finally {
            DebugVars.particles = was;
        }
    }

    @Test
    void noColliderTrajectoriesAreByteIdentical() {
        boolean was = DebugVars.particles;
        DebugVars.particles = true;
        try {
            // Same seed and numbers; one definition merely
            // claims a collider presence with no specs. The
            // integrator must not touch a single float.
            NifParticleRules.Definition plain = straightDef();
            NifParticleRules.Definition flagged = straightDef();
            flagged.hasCollider = true;
            NifParticlePlayer a = new NifParticlePlayer(plain, new Random(9L));
            NifParticlePlayer b = new NifParticlePlayer(flagged, new Random(9L));
            a.spawn(1f, 2f, 3f, NifParticlePlayer.IDENTITY_BASIS);
            b.spawn(1f, 2f, 3f, NifParticlePlayer.IDENTITY_BASIS);
            a.emitBurst(8);
            b.emitBurst(8);
            float[] pa = new float[3];
            float[] pb = new float[3];
            float[] va = new float[3];
            float[] vb = new float[3];
            for (int step = 0; step < 6; step++) {
                a.update(0.07f);
                b.update(0.07f);
                for (int slot = 0; slot < a.capacity(); slot++) {
                    a.position(slot, pa);
                    b.position(slot, pb);
                    a.velocity(slot, va);
                    b.velocity(slot, vb);
                    for (int i = 0; i < 3; i++) {
                        assertEquals(pa[i], pb[i], 0f);
                        assertEquals(va[i], vb[i], 0f);
                    }
                }
            }
        } finally {
            DebugVars.particles = was;
        }
    }

    @Test
    void burstsBounceAndFarColliderKeepsIdentity() {
        boolean was = DebugVars.particles;
        DebugVars.particles = true;
        try {
            NifParticleRules.Definition def = NifParticleRules.point(
                0f, 5f, 0f, 10f, 100f, 100f, 1f, 1f, 1f, 1f);
            NiPlanarCollider huge = planarRecord(0.5f, 10f);
            huge.extents[0] = 1e6f;
            huge.extents[1] = 1e6f;
            def.planarColliders.add(new NifParticleRules.PlanarColliderSpec(huge));
            def.hasCollider = true;
            ParticleBursts bursts = new ParticleBursts();
            bursts.spawnFromEmitter(def, 0f, 0f, 0f, null, 0, 0f, 0f, 0f, 0f);
            float[] pos = new float[3];
            for (int step = 0; step < 3; step++) {
                bursts.step(0.25f);
                for (int p = 0; p < ParticleBursts.BURST_SLOTS * ParticleBursts.PARTS_PER_BURST; p++) {
                    bursts.position(p, pos);
                    assertTrue(pos[2] <= 10f + 1e-3f,
                        "particle " + p + " crossed plane z=" + pos[2]);
                }
            }

            // A collider a kilometre away never fires: fresh
            // pools (deterministic internal seed) must match
            // the no-collider pool float-for-float.
            NifParticleRules.Definition far = NifParticleRules.point(
                0f, 5f, 0f, 10f, 100f, 100f, 1f, 1f, 1f, 1f);
            far.planarColliders.add(
                new NifParticleRules.PlanarColliderSpec(planarRecord(0.5f, 100000f)));
            far.hasCollider = true;
            NifParticleRules.Definition none = NifParticleRules.point(
                0f, 5f, 0f, 10f, 100f, 100f, 1f, 1f, 1f, 1f);
            ParticleBursts withFar = new ParticleBursts();
            ParticleBursts without = new ParticleBursts();
            withFar.spawnFromEmitter(far, 0f, 0f, 0f, null, 0, 0f, 0f, 0f, 0f);
            without.spawnFromEmitter(none, 0f, 0f, 0f, null, 0, 0f, 0f, 0f, 0f);
            float[] pb = new float[3];
            for (int step = 0; step < 3; step++) {
                withFar.step(0.1f);
                without.step(0.1f);
                for (int p = 0; p < ParticleBursts.BURST_SLOTS * ParticleBursts.PARTS_PER_BURST; p++) {
                    withFar.position(p, pos);
                    without.position(p, pb);
                    for (int i = 0; i < 3; i++) {
                        assertEquals(pos[i], pb[i], 0f);
                    }
                }
            }
        } finally {
            DebugVars.particles = was;
        }
    }
}
