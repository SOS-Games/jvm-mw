package io.github.jvmmw.render;

import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * Headless slice-selection checks for animated compound cooking. No
 * GL and no Bullet natives: only the pure helpers on BulletWorld
 * (shared-shape gate, slice validation, animated-child flagging,
 * child transform). Shape cooking itself needs natives and stays
 * untested here, like the repose gate in BulletWorldReposeTest.
 *
 * Upstream truth (@ f4bec41): every geometry becomes a compound
 * child in walk order (bulletnifloader.cpp:311-325), animated
 * children recorded by record index (:316-317). Java slices already
 * carry baked mesh-root-space verts, so children cook at identity.
 */
class BulletWorldCompoundTest {
    private static CollisionMesh.GeometrySlice slice(int record, boolean animated, boolean avoid,
            int child, int offset, int length) {
        return new CollisionMesh.GeometrySlice(record, animated, avoid, child, offset, length);
    }

    @Test
    void validSlicesPassInChildOrderWithAvoidSkipped() {
        float[] tris = new float[36];
        CollisionMesh.GeometrySlice s0 = slice(10, false, false, 0, 0, 18);
        CollisionMesh.GeometrySlice avoid = slice(11, true, true, 0, 0, 9);
        CollisionMesh.GeometrySlice s1 = slice(12, true, false, 1, 18, 18);
        CollisionMesh.GeometrySlice[] got = BulletWorld.compoundSlices(tris,
            new CollisionMesh.GeometrySlice[] {s0, avoid, s1});
        assertEquals(2, got.length);
        assertSame(s0, got[0]);
        assertSame(s1, got[1]);
        int[] animated = BulletWorld.animatedChildIndices(got);
        assertArrayEquals(new int[] {1}, animated);
        assertArrayEquals(new int[] {12}, BulletWorld.animatedRecordIndices(got, animated));
    }

    @Test
    void animatedFlagsAcrossThreeSlices() {
        float[] tris = new float[27];
        CollisionMesh.GeometrySlice[] got = BulletWorld.compoundSlices(tris,
            new CollisionMesh.GeometrySlice[] {
                slice(20, true, false, 0, 0, 9),
                slice(21, false, false, 1, 9, 9),
                slice(22, true, false, 2, 18, 9)});
        int[] animated = BulletWorld.animatedChildIndices(got);
        assertArrayEquals(new int[] {0, 2}, animated);
        assertArrayEquals(new int[] {20, 22}, BulletWorld.animatedRecordIndices(got, animated));
    }

    @Test
    void missingOrInconsistentSliceDataFailsOpen() {
        float[] tris36 = new float[36];
        float[] tris45 = new float[45];
        // Gap: second slice starts at 27 where 18 is expected.
        assertNull(BulletWorld.compoundSlices(tris45, new CollisionMesh.GeometrySlice[] {
            slice(1, true, false, 0, 0, 18), slice(2, false, false, 1, 27, 18)}));
        // Overlap: second slice starts at 9 where 18 is expected.
        assertNull(BulletWorld.compoundSlices(tris36, new CollisionMesh.GeometrySlice[] {
            slice(1, true, false, 0, 0, 18), slice(2, false, false, 1, 9, 18)}));
        // Trailing floats no slice covers.
        assertNull(BulletWorld.compoundSlices(tris45, new CollisionMesh.GeometrySlice[] {
            slice(1, true, false, 0, 0, 18), slice(2, false, false, 1, 18, 18)}));
        // Slice runs past the end of the triangle array.
        assertNull(BulletWorld.compoundSlices(tris36, new CollisionMesh.GeometrySlice[] {
            slice(1, true, false, 0, 0, 18), slice(2, false, false, 1, 18, 27)}));
        // Partial triangle: length is not a whole number of triangles.
        assertNull(BulletWorld.compoundSlices(tris36, new CollisionMesh.GeometrySlice[] {
            slice(1, true, false, 0, 0, 10), slice(2, false, false, 1, 10, 26)}));
        // Sub-triangle slice.
        assertNull(BulletWorld.compoundSlices(tris36, new CollisionMesh.GeometrySlice[] {
            slice(1, true, false, 0, 0, 0), slice(2, false, false, 1, 0, 36)}));
        // Child index does not match filtered position.
        assertNull(BulletWorld.compoundSlices(tris36, new CollisionMesh.GeometrySlice[] {
            slice(1, true, false, 0, 0, 18), slice(2, false, false, 5, 18, 18)}));
        // First slice does not start at zero.
        assertNull(BulletWorld.compoundSlices(tris36, new CollisionMesh.GeometrySlice[] {
            slice(1, true, false, 0, 9, 27)}));
        // Avoid-only, empty, and null inputs.
        assertNull(BulletWorld.compoundSlices(tris36, new CollisionMesh.GeometrySlice[] {
            slice(1, true, true, 0, 0, 36)}));
        assertNull(BulletWorld.compoundSlices(tris36, new CollisionMesh.GeometrySlice[0]));
        assertNull(BulletWorld.compoundSlices(tris36, null));
        assertNull(BulletWorld.compoundSlices(null, new CollisionMesh.GeometrySlice[] {
            slice(1, true, false, 0, 0, 36)}));
        assertNull(BulletWorld.compoundSlices(new float[6], new CollisionMesh.GeometrySlice[] {
            slice(1, true, false, 0, 0, 6)}));
        assertNull(BulletWorld.animatedChildIndices(null));
        assertNull(BulletWorld.animatedRecordIndices(null, new int[] {0}));
    }

    @Test
    void promotedSkinnedSliceTilesButIsNotAnimated() {
        // Batch AV: a promoted skinned slice (skinned=true,
        // animated=false) appended after an animated static slice
        // tiles tris for compound cooking, cooks as an identity
        // child, and is skipped by the animated-child helpers.
        float[] tris = new float[18];
        CollisionMesh.GeometrySlice animated = slice(30, true, false, 0, 0, 9);
        CollisionMesh.GeometrySlice skinned = new CollisionMesh.GeometrySlice(
            31, false, false, 1, 9, 9, "Body", translation16(100f, 0f, 0f), true);
        CollisionMesh.GeometrySlice[] got = BulletWorld.compoundSlices(tris,
            new CollisionMesh.GeometrySlice[] {animated, skinned});
        assertEquals(2, got.length);
        assertSame(animated, got[0]);
        assertSame(skinned, got[1]);
        assertTrue(skinned.skinned);
        int[] animatedChildren = BulletWorld.animatedChildIndices(got);
        assertArrayEquals(new int[] {0}, animatedChildren);
        assertArrayEquals(new int[] {30},
            BulletWorld.animatedRecordIndices(got, animatedChildren));
        assertEquals(1, BulletWorld.animatedLoadPosesFor(got, animatedChildren).length);
    }

    @Test
    void sharedShapeGateMatrix() {
        assertTrue(BulletWorld.useSharedShape(false, false));
        assertFalse(BulletWorld.useSharedShape(false, true));
        assertFalse(BulletWorld.useSharedShape(true, false));
        assertFalse(BulletWorld.useSharedShape(true, true));
    }

    private static float[] translation16(float x, float y, float z) {
        float[] v = new float[16];
        v[0] = v[5] = v[10] = v[15] = 1f;
        v[12] = x;
        v[13] = y;
        v[14] = z;
        return v;
    }

    @Test
    void animatedNodeResolutionIsParallelAndFailOpen() {
        SceneNode door = new SceneNode();
        door.name = "Door";
        Map<Integer, SceneNode> byRecord = Map.of(12, door);
        SceneNode[] got = BulletWorld.animatedNodesFor(byRecord, new int[] {12, 99});
        assertEquals(2, got.length);
        assertSame(door, got[0]);
        assertNull(got[1]);
        SceneNode[] unresolved = BulletWorld.animatedNodesFor(null, new int[] {12});
        assertEquals(1, unresolved.length);
        assertNull(unresolved[0]);
        assertNull(BulletWorld.animatedNodesFor(byRecord, null));
    }

    @Test
    void animatedLoadPosesCloneSlicePoses() {
        float[] pose = translation16(100f, 0f, 0f);
        CollisionMesh.GeometrySlice posed = new CollisionMesh.GeometrySlice(
            10, true, false, 0, 0, 9, "Door", pose);
        CollisionMesh.GeometrySlice legacy = slice(11, true, false, 1, 9, 9);
        assertEquals("Door", posed.name);
        assertArrayEquals(pose, posed.loadPose, 0f);
        assertNull(legacy.name);
        assertNull(legacy.loadPose);
        float[][] got = BulletWorld.animatedLoadPosesFor(
            new CollisionMesh.GeometrySlice[] {posed, legacy}, new int[] {0, 1});
        assertEquals(100f, got[0][12], 0f);
        assertNull(got[1]);
        // The retained copy must not move when the bake array does.
        pose[12] = -1f;
        assertEquals(100f, got[0][12], 0f);
        assertNull(BulletWorld.animatedLoadPosesFor(null, new int[] {0}));
        assertNull(BulletWorld.animatedLoadPosesFor(
            new CollisionMesh.GeometrySlice[] {posed}, null));
    }

    @Test
    void childDeltaIsLiveRelativeTimesInverseLoadPose() {
        // Load pose baked at x=100; live relative at x=130 -> child delta x=30.
        float[] load = translation16(100f, 0f, 0f);
        SceneNode root = new SceneNode();
        root.world.setToTranslation(10f, 0f, 0f);
        SceneNode node = new SceneNode();
        node.world.setToTranslation(140f, 0f, 0f);
        Matrix4 rel = BulletWorld.relativePose(root, node);
        Vector3 t = new Vector3();
        rel.getTranslation(t);
        assertEquals(130f, t.x, 1e-3f);
        Matrix4 delta = BulletWorld.childDelta(rel, load);
        delta.getTranslation(t);
        assertEquals(30f, t.x, 1e-3f);
        assertEquals(1f, delta.val[0], 1e-3f);
        // Unchanged pose -> identity delta.
        Matrix4 same = BulletWorld.childDelta(new Matrix4().set(load), load);
        same.getTranslation(t);
        assertEquals(0f, t.x, 1e-3f);
        assertEquals(1f, same.val[0], 1e-3f);
        // Missing or singular inputs fail open to null (whole-body only).
        assertNull(BulletWorld.relativePose(null, node));
        assertNull(BulletWorld.relativePose(root, null));
        assertNull(BulletWorld.childDelta(null, load));
        assertNull(BulletWorld.childDelta(rel, null));
        assertNull(BulletWorld.childDelta(rel, new float[15]));
        assertNull(BulletWorld.childDelta(rel, new float[16]));
    }

    @Test
    void childPoseGateIsExactAndSeededIdentity() {
        float[][] seeds = BulletWorld.identityChildPoses(new int[] {0, 2});
        assertEquals(2, seeds.length);
        assertTrue(BulletWorld.samePose(seeds[0], BulletWorld.identityPose16()));
        assertNotSame(seeds[0], seeds[1]);
        float[] copy = seeds[0].clone();
        assertTrue(BulletWorld.samePose(seeds[0], copy));
        copy[12] = Math.nextUp(copy[12]);
        assertFalse(BulletWorld.samePose(seeds[0], copy));
        assertFalse(BulletWorld.samePose(null, seeds[0]));
        assertFalse(BulletWorld.samePose(seeds[0], null));
        assertFalse(BulletWorld.samePose(seeds[0], new float[15]));
        assertNull(BulletWorld.identityChildPoses(null));
    }

    @Test
    void pendingRetainsResolvedAnimatedNodes() {
        SceneNode door = new SceneNode();
        Map<Integer, SceneNode> byRecord = Map.of(12, door);
        CollisionMesh.Pending pending = new CollisionMesh.Pending(
            CollisionMesh.EMPTY, new SceneNode(), 0, 0, true, null, byRecord);
        assertSame(byRecord, pending.animatedNodes);
        CollisionMesh.Pending legacy = new CollisionMesh.Pending(
            CollisionMesh.EMPTY, new SceneNode());
        assertNull(legacy.animatedNodes);
    }

    @Test
    void compoundChildTransformIsFreshIdentity() {
        Matrix4 a = BulletWorld.compoundChildTransform();
        Matrix4 b = BulletWorld.compoundChildTransform();
        assertNotSame(a, b);
        Vector3 t = new Vector3();
        Vector3 s = new Vector3();
        a.getTranslation(t);
        a.getScale(s);
        assertEquals(0f, t.x, 0f);
        assertEquals(0f, t.y, 0f);
        assertEquals(0f, t.z, 0f);
        assertEquals(1f, s.x, 0f);
        assertEquals(1f, s.y, 0f);
        assertEquals(1f, s.z, 0f);
        assertEquals(1f, a.val[0], 0f);
        assertEquals(1f, a.val[5], 0f);
        assertEquals(1f, a.val[10], 0f);
        assertEquals(1f, a.val[15], 0f);
        assertEquals(0f, a.val[1], 0f);
        assertEquals(0f, a.val[12], 0f);
        // Fresh per child: posing one must not move another.
        a.setToTranslation(7f, 0f, 0f);
        b.getTranslation(t);
        assertEquals(0f, t.x, 0f);
    }
}
