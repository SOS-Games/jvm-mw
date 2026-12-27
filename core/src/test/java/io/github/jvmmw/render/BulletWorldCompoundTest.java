package io.github.jvmmw.render;

import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;

import org.junit.jupiter.api.Test;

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
    void sharedShapeGateMatrix() {
        assertTrue(BulletWorld.useSharedShape(false, false));
        assertFalse(BulletWorld.useSharedShape(false, true));
        assertFalse(BulletWorld.useSharedShape(true, false));
        assertFalse(BulletWorld.useSharedShape(true, true));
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
