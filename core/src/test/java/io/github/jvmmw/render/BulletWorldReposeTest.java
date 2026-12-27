package io.github.jvmmw.render;

import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Vector3;

import org.junit.jupiter.api.Test;

import static io.github.jvmmw.render.KinematicBodyRules.Motion;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Headless pose-cache checks for the BulletWorld follower skip. No GL
 * and no Bullet natives: only the pure helpers on BulletWorld (pose
 * packing from a libGDX matrix, follow-to-motion mapping, and the
 * shouldRepose gate over KinematicBodyRules.needsRepose).
 *
 * Upstream truth (@ f4bec41): animated compound children re-pose per
 * step only when a child scale or transform actually changed, by
 * exact equality (object.cpp:156-166); script moves teleport the
 * whole body on commit (object.cpp:67-83). Java mirrors that with
 * epsilon 0 over the whole-body decomposed pose: identical poses
 * skip, any nonzero delta reposes so slow movers cannot strand.
 */
class BulletWorldReposeTest {
    private static float[] pose(float tx, float ty, float tz, float qx, float qy, float qz, float qw,
            float sx, float sy, float sz) {
        return new float[] {tx, ty, tz, qx, qy, qz, qw, sx, sy, sz};
    }

    private static float[] base() {
        return pose(0f, 0f, 0f, 0f, 0f, 0f, 1f, 1f, 1f, 1f);
    }

    @Test
    void followFlagMapsToMotionWhenMotionUnknown() {
        assertEquals(Motion.FOLLOW_TELEPORT, BulletWorld.motionForFollow(true));
        assertEquals(Motion.BAKED_STATIC, BulletWorld.motionForFollow(false));
    }

    @Test
    void identicalPoseSkipsRepose() {
        assertFalse(BulletWorld.shouldRepose(Motion.FOLLOW_TELEPORT, true, false, base(), base()));
        assertFalse(BulletWorld.shouldRepose(Motion.ANIMATED_SHAPES, true, false, base(), base()));
        assertFalse(BulletWorld.shouldRepose(null, true, false, base(), base()));
    }

    @Test
    void movedFlagOrAnyDeltaReposes() {
        assertTrue(BulletWorld.shouldRepose(Motion.FOLLOW_TELEPORT, true, true, base(), base()));
        // Epsilon is exactly zero (upstream exact equality): even a
        // 1e-6 translation step reposes instead of stranding a mover.
        assertTrue(BulletWorld.shouldRepose(Motion.FOLLOW_TELEPORT, true, false, base(),
            pose(1e-6f, 0f, 0f, 0f, 0f, 0f, 1f, 1f, 1f, 1f)));
        assertTrue(BulletWorld.shouldRepose(Motion.FOLLOW_TELEPORT, true, false, base(),
            pose(0f, 0f, 0f, 0f, 0.7071068f, 0f, 0.7071068f, 1f, 1f, 1f)));
        assertTrue(BulletWorld.shouldRepose(Motion.FOLLOW_TELEPORT, true, false, base(),
            pose(0f, 0f, 0f, 0f, 0f, 0f, 1f, 1f, 1f, 2f)));
    }

    @Test
    void unknownPoseDataFailsOpenToRepose() {
        assertTrue(BulletWorld.shouldRepose(Motion.FOLLOW_TELEPORT, true, false, null, base()));
        assertTrue(BulletWorld.shouldRepose(Motion.FOLLOW_TELEPORT, true, false, base(), null));
        assertTrue(BulletWorld.shouldRepose(null, true, false, new float[9], base()));
        assertTrue(BulletWorld.shouldRepose(null, true, false, base(),
            pose(Float.NaN, 0f, 0f, 0f, 0f, 0f, 1f, 1f, 1f, 1f)));
    }

    @Test
    void bakedSkipsAndContradictoryFollowFailsOpen() {
        float[] movedPose = pose(500f, 0f, 0f, 0f, 0f, 0f, 1f, 1f, 1f, 1f);
        assertFalse(BulletWorld.shouldRepose(Motion.BAKED_STATIC, false, true, base(), movedPose));
        assertFalse(BulletWorld.shouldRepose(null, false, true, base(), movedPose));
        // Doubt: follow flag set but motion says baked -> today's always-repose.
        assertTrue(BulletWorld.shouldRepose(Motion.BAKED_STATIC, true, false, base(), base()));
    }

    @Test
    void packPoseDecomposesMatrix() {
        float[] identity = BulletWorld.poseArray(new Matrix4());
        assertEquals(10, identity.length);
        assertEquals(0f, identity[0], 1e-6f);
        assertEquals(1f, identity[6], 1e-6f);
        assertEquals(1f, identity[7], 1e-6f);

        Matrix4 placed = new Matrix4(new Vector3(1f, 2f, 3f), new Quaternion(), new Vector3(2f, 3f, 4f));
        float[] packed = BulletWorld.poseArray(placed);
        assertEquals(1f, packed[0], 1e-6f);
        assertEquals(2f, packed[1], 1e-6f);
        assertEquals(3f, packed[2], 1e-6f);
        assertEquals(0f, packed[3], 1e-6f);
        assertEquals(1f, packed[6], 1e-6f);
        assertEquals(2f, packed[7], 1e-6f);
        assertEquals(3f, packed[8], 1e-6f);
        assertEquals(4f, packed[9], 1e-6f);

        // A fresh matrix with the same pose packs identically; a moved
        // copy differs, which is exactly the cook-seed/sync comparison.
        float[] again = BulletWorld.poseArray(new Matrix4(placed));
        assertFalse(BulletWorld.shouldRepose(Motion.FOLLOW_TELEPORT, true, false, packed, again));
        Matrix4 shifted = new Matrix4(placed).setToTranslation(9f, 2f, 3f);
        assertTrue(BulletWorld.shouldRepose(Motion.FOLLOW_TELEPORT, true, false, packed,
            BulletWorld.poseArray(shifted)));
    }
}
