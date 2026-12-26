package io.github.jvmmw.render;

import org.junit.jupiter.api.Test;

import static io.github.jvmmw.render.KinematicBodyRules.BodyKind;
import static io.github.jvmmw.render.KinematicBodyRules.Motion;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Hand-computed checks for {@link KinematicBodyRules}. Upstream
 * truth (@ f4bec41): placed objects are static bodies teleported on
 * move (object.cpp:67-83); only actor hulls (actor.cpp:99-103) and
 * projectiles (projectile.cpp:27-29) are kinematic; animated child
 * shapes re-pose per step without any scripting gate
 * (physicssystem.cpp:698-711). With no animated signal and Lua off,
 * classification must reproduce today's shipped livePose matrix
 * (CellSceneBuilder:4587-4591) row for row.
 */
class KinematicBodyRulesTest {
    /** Identity pose: origin, identity quaternion, unit scale. */
    private static float[] pose(float tx, float ty, float tz, float qx, float qy, float qz, float qw,
            float sx, float sy, float sz) {
        return new float[] {tx, ty, tz, qx, qy, qz, qw, sx, sy, sz};
    }

    private static float[] base() {
        return pose(0f, 0f, 0f, 0f, 0f, 0f, 1f, 1f, 1f, 1f);
    }

    @Test
    void kinematicOnlyForActorHullAndProjectile() {
        assertFalse(KinematicBodyRules.isKinematicBody(BodyKind.PLACED_OBJECT));
        assertTrue(KinematicBodyRules.isKinematicBody(BodyKind.ACTOR_HULL));
        assertTrue(KinematicBodyRules.isKinematicBody(BodyKind.PROJECTILE));
        // Null kind fails open to a static body.
        assertFalse(KinematicBodyRules.isKinematicBody(null));
    }

    @Test
    void animatedSignalMatchesUpstreamLoader() {
        // Basename starts with x/X (bulletnifloader.cpp:21-26,69).
        assertTrue(KinematicBodyRules.animatedShapeSignal("xdoor.nif", false, false));
        assertTrue(KinematicBodyRules.animatedShapeSignal("XDoor.NIF", false, false));
        // Only the basename counts: an x directory above thing.nif does not.
        assertFalse(KinematicBodyRules.animatedShapeSignal("meshes/x/thing.nif", false, false));
        assertTrue(KinematicBodyRules.animatedShapeSignal("meshes\\xdoor.nif", false, false));
        assertTrue(KinematicBodyRules.animatedShapeSignal("x", false, false));
        assertFalse(KinematicBodyRules.animatedShapeSignal("meshes/door.nif", false, false));
        assertFalse(KinematicBodyRules.animatedShapeSignal("ax.nif", false, false));
        assertFalse(KinematicBodyRules.animatedShapeSignal("meshes/xdoor/", false, false));
        assertFalse(KinematicBodyRules.animatedShapeSignal("", false, false));
        assertFalse(KinematicBodyRules.animatedShapeSignal(null, false, false));
        // Active motion controller ancestor (bulletnifloader.cpp:198-214).
        assertTrue(KinematicBodyRules.animatedShapeSignal("meshes/door.nif", true, false));
        assertTrue(KinematicBodyRules.animatedShapeSignal(null, true, false));
        // Skinned geometry is never animated (:279-280), either source.
        assertFalse(KinematicBodyRules.animatedShapeSignal("xdoor.nif", false, true));
        assertFalse(KinematicBodyRules.animatedShapeSignal("meshes/door.nif", true, true));
    }

    @Test
    void motionReproducesLivePoseMatrixWithLuaOff() {
        // Row per (doorOrContainer, takeable, scripted); luaDriven is
        // held true to prove the Lua gate, animated held false.
        // Expected = FOLLOW iff any of the three is true
        // (CellSceneBuilder.livePose, CellSceneBuilder.java:4588-4590).
        boolean[][] rows = {
            {false, false, false},
            {false, false, true},
            {false, true, false},
            {false, true, true},
            {true, false, false},
            {true, false, true},
            {true, true, false},
            {true, true, true},
        };
        Motion[] want = {
            Motion.BAKED_STATIC,
            Motion.FOLLOW_TELEPORT,
            Motion.FOLLOW_TELEPORT,
            Motion.FOLLOW_TELEPORT,
            Motion.FOLLOW_TELEPORT,
            Motion.FOLLOW_TELEPORT,
            Motion.FOLLOW_TELEPORT,
            Motion.FOLLOW_TELEPORT,
        };
        for (int i = 0; i < rows.length; i++) {
            assertEquals(want[i],
                KinematicBodyRules.motion(rows[i][0], rows[i][1], rows[i][2], true, false, false),
                "row " + i);
        }
    }

    @Test
    void luaMotionCountsOnlyWhileLuaEnabled() {
        assertEquals(Motion.FOLLOW_TELEPORT,
            KinematicBodyRules.motion(false, false, false, true, true, false));
        assertEquals(Motion.BAKED_STATIC,
            KinematicBodyRules.motion(false, false, false, true, false, false));
        assertEquals(Motion.BAKED_STATIC,
            KinematicBodyRules.motion(false, false, false, false, true, false));
    }

    @Test
    void animatedShapeReposesRegardlessOfScriptsOrLua() {
        // Upstream registers animated objects at addObject with no
        // scripting involvement (physicssystem.cpp:438-439 @ f4bec41).
        assertEquals(Motion.ANIMATED_SHAPES,
            KinematicBodyRules.motion(false, false, false, false, false, true));
        assertEquals(Motion.ANIMATED_SHAPES,
            KinematicBodyRules.motion(true, true, true, true, true, true));
    }

    @Test
    void bakedBodiesNeverRepose() {
        float[] movedPose = pose(500f, 0f, 0f, 0f, 0f, 0f, 1f, 1f, 1f, 1f);
        assertFalse(KinematicBodyRules.needsRepose(Motion.BAKED_STATIC, false, base(), movedPose, 0.25f));
        assertFalse(KinematicBodyRules.needsRepose(Motion.BAKED_STATIC, true, base(), movedPose, 0.25f));
        assertFalse(KinematicBodyRules.needsRepose(null, true, base(), movedPose, 0.25f));
    }

    @Test
    void followReposeOnMovedFlagAndPoseDelta() {
        float[] same = base();
        // Identical pose, no moved flag: parked (sleep-when-still).
        assertFalse(KinematicBodyRules.needsRepose(Motion.FOLLOW_TELEPORT, false, base(), same, 0.25f));
        assertFalse(KinematicBodyRules.needsRepose(Motion.ANIMATED_SHAPES, false, base(), same, 0.25f));
        // Moved flag alone reposes (SceneNode.moved, SceneNode.java:47).
        assertTrue(KinematicBodyRules.needsRepose(Motion.FOLLOW_TELEPORT, true, base(), same, 0.25f));
        // Translation delta 0.5 > eps 0.25; 0.1 < 0.25; exactly eps stays parked.
        assertTrue(KinematicBodyRules.needsRepose(Motion.FOLLOW_TELEPORT, false, base(),
            pose(0.5f, 0f, 0f, 0f, 0f, 0f, 1f, 1f, 1f, 1f), 0.25f));
        assertFalse(KinematicBodyRules.needsRepose(Motion.FOLLOW_TELEPORT, false, base(),
            pose(0.1f, 0f, 0f, 0f, 0f, 0f, 1f, 1f, 1f, 1f), 0.25f));
        assertFalse(KinematicBodyRules.needsRepose(Motion.FOLLOW_TELEPORT, false, base(),
            pose(0.25f, 0f, 0f, 0f, 0f, 0f, 1f, 1f, 1f, 1f), 0.25f));
        // Rotation component (qw 1 -> 0.5, |delta| 0.5) and scale (sx 1 -> 2) count too.
        assertTrue(KinematicBodyRules.needsRepose(Motion.FOLLOW_TELEPORT, false, base(),
            pose(0f, 0f, 0f, 0f, 0f, 0f, 0.5f, 1f, 1f, 1f), 0.25f));
        assertTrue(KinematicBodyRules.needsRepose(Motion.FOLLOW_TELEPORT, false, base(),
            pose(0f, 0f, 0f, 0f, 0f, 0f, 1f, 2f, 1f, 1f), 0.25f));
    }

    @Test
    void reposeFailsOpenOnUnknownPoseData() {
        float[] same = base();
        assertTrue(KinematicBodyRules.needsRepose(Motion.FOLLOW_TELEPORT, false, null, same, 0.25f));
        assertTrue(KinematicBodyRules.needsRepose(Motion.FOLLOW_TELEPORT, false, same, null, 0.25f));
        assertTrue(KinematicBodyRules.needsRepose(Motion.FOLLOW_TELEPORT, false,
            new float[9], same, 0.25f));
        assertTrue(KinematicBodyRules.needsRepose(Motion.FOLLOW_TELEPORT, false, same,
            pose(Float.NaN, 0f, 0f, 0f, 0f, 0f, 1f, 1f, 1f, 1f), 0.25f));
        assertTrue(KinematicBodyRules.needsRepose(Motion.FOLLOW_TELEPORT, false,
            pose(0f, Float.POSITIVE_INFINITY, 0f, 0f, 0f, 0f, 1f, 1f, 1f, 1f), same, 0.25f));
    }

    @Test
    void nonFiniteOrNegativeEpsilonCountsAsZero() {
        float[] tiny = pose(1e-6f, 0f, 0f, 0f, 0f, 0f, 1f, 1f, 1f, 1f);
        assertFalse(KinematicBodyRules.needsRepose(Motion.FOLLOW_TELEPORT, false, base(), base(), -1f));
        assertTrue(KinematicBodyRules.needsRepose(Motion.FOLLOW_TELEPORT, false, base(), tiny, -1f));
        assertFalse(KinematicBodyRules.needsRepose(Motion.FOLLOW_TELEPORT, false, base(), base(), Float.NaN));
        assertTrue(KinematicBodyRules.needsRepose(Motion.FOLLOW_TELEPORT, false, base(), tiny, Float.NaN));
    }
}
