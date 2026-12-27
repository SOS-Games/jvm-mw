package io.github.jvmmw.render;

import io.github.jvmmw.nif.NiNode;
import io.github.jvmmw.nif.NiTriBasedGeom;
import io.github.jvmmw.nif.NiTriShapeData;
import io.github.jvmmw.nif.NifFile;
import io.github.jvmmw.nif.NifRecord;

import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.collision.BoundingBox;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Avoid-channel retention in CollisionTris. Upstream feeds
 * AvoidNode shapes to the navigator as blocked AreaType_null areas
 * (navigatorimpl.cpp:51-63 @ f4bec41), gated to objects whose
 * VisualCollisionType is None plus the door branch
 * (scene.cpp:193-203 @ f4bec41). NavmeshBaker today takes a single
 * soup (SimpleInputGeomProvider carries no per-triangle area in
 * recast4j 1.5.7), so this suite pins only the CollisionTris seam:
 * avoid snaps bake into a separate owner-keyed list, never the
 * ground soup appendObjectTris returns; removal, retain filtering,
 * and copyRetainedFrom cover both lists; no avoid snaps means the
 * ground behavior pinned by CollisionTrisTest is unchanged.
 *
 * <p>Hand arithmetic mirrors CollisionTrisTest: tri() verts
 * (0,0,0) (10,0,0) (0,0,10) pad to AABB min(-1,-1,-1) max(11,1,11);
 * the (100,20,300) translate pads to min(99,19,299) max(111,21,311);
 * the (0,0,500) translate pads to min(-1,-1,499) max(11,1,511).
 */
class CollisionTrisAvoidTest {
    private static final float EPS = 1e-4f;

    private static float[] tri() {
        return new float[] {0f, 0f, 0f, 10f, 0f, 0f, 0f, 0f, 10f};
    }

    private static float[] ground(CollisionTris collision) {
        FloatBuf buf = new FloatBuf();
        collision.appendObjectTris(-1000f, 1000f, -1000f, 1000f, buf);
        return buf.toArray();
    }

    private static float[] avoid(CollisionTris collision) {
        FloatBuf buf = new FloatBuf();
        collision.appendAvoidTris(-1000f, 1000f, -1000f, 1000f, buf);
        return buf.toArray();
    }

    private static void assertBox(BoundingBox box, float minX, float minY, float minZ,
            float maxX, float maxY, float maxZ) {
        assertNotNull(box);
        assertEquals(minX, box.min.x, EPS);
        assertEquals(minY, box.min.y, EPS);
        assertEquals(minZ, box.min.z, EPS);
        assertEquals(maxX, box.max.x, EPS);
        assertEquals(maxY, box.max.y, EPS);
        assertEquals(maxZ, box.max.z, EPS);
    }

    @Test
    void snapAvoidDefaultsFalseOnLegacyCtors() {
        assertFalse(new CollisionTris.Snap(tri(), new Matrix4()).avoid);
        assertFalse(new CollisionTris.Snap(tri(), new Matrix4(), 7L).avoid);
        assertFalse(new CollisionTris.Snap(tri(), new Matrix4(), 7L, new Object()).avoid);
        assertTrue(new CollisionTris.Snap(tri(), new Matrix4(), 7L, new Object(), true).avoid);
        assertFalse(new CollisionTris.Snap(tri(), new Matrix4(), 7L, new Object(), false).avoid);
    }

    @Test
    void avoidSnapNeverEntersGroundSoup() {
        CollisionTris collision = new CollisionTris();
        collision.appendSnap(new CollisionTris.Snap(tri(), new Matrix4(), 1L, new Object(), true));

        assertEquals(0, ground(collision).length);
        assertArrayEquals(tri(), avoid(collision), EPS);
        assertTrue(collision.hasAvoidTris());
    }

    @Test
    void groundSnapNeverEntersAvoidSoup() {
        CollisionTris collision = new CollisionTris();
        collision.appendSnap(new CollisionTris.Snap(tri(), new Matrix4(), 1L));

        assertArrayEquals(tri(), ground(collision), EPS);
        assertEquals(0, avoid(collision).length);
        assertFalse(collision.hasAvoidTris());
    }

    @Test
    void mixedAppendRoutesEachChannelIndependently() {
        CollisionTris collision = new CollisionTris();
        // Interleave: avoid identity, ground +100, avoid +500.
        collision.appendSnap(new CollisionTris.Snap(tri(), new Matrix4(), 1L, null, true));
        collision.appendSnap(new CollisionTris.Snap(tri(),
            new Matrix4().setToTranslation(100f, 20f, 300f), 2L));
        collision.appendSnap(new CollisionTris.Snap(tri(),
            new Matrix4().setToTranslation(0f, 0f, 500f), 3L, null, true));

        float[] onlyGround = {100f, 20f, 300f, 110f, 20f, 300f, 100f, 20f, 310f};
        assertArrayEquals(onlyGround, ground(collision), EPS);
        // Avoid list keeps its own insertion order: identity then +500.
        float[] avoidBoth = {0f, 0f, 0f, 10f, 0f, 0f, 0f, 0f, 10f,
            0f, 0f, 500f, 10f, 0f, 500f, 0f, 0f, 510f};
        assertArrayEquals(avoidBoth, avoid(collision), EPS);
    }

    @Test
    void noAvoidStoreGroundBehaviorUnchanged() {
        // Fail-open pin: with zero avoid snaps the ground reads and
        // owner removal match CollisionTrisTest expectations exactly.
        Object tokA = new Object();
        CollisionTris collision = new CollisionTris();
        collision.appendSnap(new CollisionTris.Snap(tri(), new Matrix4(), 1L, tokA));
        collision.appendSnap(new CollisionTris.Snap(tri(),
            new Matrix4().setToTranslation(100f, 20f, 300f), 2L));

        float[] both = {0f, 0f, 0f, 10f, 0f, 0f, 0f, 0f, 10f,
            100f, 20f, 300f, 110f, 20f, 300f, 100f, 20f, 310f};
        assertArrayEquals(both, ground(collision), EPS);
        assertEquals(0, avoid(collision).length);
        assertFalse(collision.hasAvoidTris());

        List<BoundingBox> removed = collision.removeSnapsByOwner(tokA);
        assertEquals(1, removed.size());
        assertBox(removed.get(0), -1f, -1f, -1f, 11f, 1f, 11f);
        float[] onlyB = {100f, 20f, 300f, 110f, 20f, 300f, 100f, 20f, 310f};
        assertArrayEquals(onlyB, ground(collision), EPS);
    }

    @Test
    void removeByOwnerTakesAvoidTooGroundBoxesFirst() {
        Object tokA = new Object();
        Object tokB = new Object();
        CollisionTris collision = new CollisionTris();
        collision.appendSnap(new CollisionTris.Snap(tri(), new Matrix4(), 1L, tokA));
        collision.appendSnap(new CollisionTris.Snap(tri(),
            new Matrix4().setToTranslation(0f, 0f, 500f), 2L, tokA, true));
        collision.appendSnap(new CollisionTris.Snap(tri(),
            new Matrix4().setToTranslation(100f, 20f, 300f), 3L, tokB));
        collision.appendSnap(new CollisionTris.Snap(tri(), new Matrix4(), 4L, tokB, true));

        List<BoundingBox> removed = collision.removeSnapsByOwner(tokA);
        // Ground boxes first (identity), then avoid boxes (+500).
        assertEquals(2, removed.size());
        assertBox(removed.get(0), -1f, -1f, -1f, 11f, 1f, 11f);
        assertBox(removed.get(1), -1f, -1f, 499f, 11f, 1f, 511f);

        float[] onlyB = {100f, 20f, 300f, 110f, 20f, 300f, 100f, 20f, 310f};
        assertArrayEquals(onlyB, ground(collision), EPS);
        assertArrayEquals(tri(), avoid(collision), EPS);
        assertTrue(collision.hasAvoidTris());
    }

    @Test
    void removeNullAndUntaggedAvoidImmune() {
        Object tokA = new Object();
        CollisionTris collision = new CollisionTris();
        // Untagged avoid snap (owner null via the 5-arg ctor).
        collision.appendSnap(new CollisionTris.Snap(tri(), new Matrix4(), 1L, null, true));
        collision.appendSnap(new CollisionTris.Snap(tri(),
            new Matrix4().setToTranslation(0f, 0f, 500f), 2L, tokA, true));

        assertEquals(0, collision.removeSnapsByOwner(null).size());
        assertEquals(2, avoid(collision).length / 9);

        List<BoundingBox> removed = collision.removeSnapsByOwner(tokA);
        assertEquals(1, removed.size());
        assertBox(removed.get(0), -1f, -1f, 499f, 11f, 1f, 511f);
        assertArrayEquals(tri(), avoid(collision), EPS);
    }

    @Test
    void removeAvoidOnlyOwnerThenReappendNoDuplicate() {
        Object tok = new Object();
        CollisionTris collision = new CollisionTris();
        collision.appendSnap(new CollisionTris.Snap(tri(), new Matrix4(), 1L, tok, true));

        List<BoundingBox> removed = collision.removeSnapsByOwner(tok);
        assertEquals(1, removed.size());
        assertBox(removed.get(0), -1f, -1f, -1f, 11f, 1f, 11f);
        assertEquals(0, avoid(collision).length);
        assertFalse(collision.hasAvoidTris());
        // Second remove: nothing left.
        assertEquals(0, collision.removeSnapsByOwner(tok).size());

        // Stash-enable simulation: append the same avoid snap again.
        collision.appendSnap(new CollisionTris.Snap(tri(), new Matrix4(), 1L, tok, true));
        assertEquals(9, avoid(collision).length);
        assertArrayEquals(tri(), avoid(collision), EPS);
        assertEquals(0, ground(collision).length);
    }

    @Test
    void bakeSnapsMixedListRoutesAndClearTakesBoth() {
        CollisionTris collision = new CollisionTris();
        collision.bakeSnaps(List.of(
            new CollisionTris.Snap(tri(), new Matrix4(), 1L),
            new CollisionTris.Snap(tri(),
                new Matrix4().setToTranslation(100f, 20f, 300f), 2L, null, true)));

        assertArrayEquals(tri(), ground(collision), EPS);
        float[] onlyAvoidB = {100f, 20f, 300f, 110f, 20f, 300f, 100f, 20f, 310f};
        assertArrayEquals(onlyAvoidB, avoid(collision), EPS);

        // Full bake clears both lists first.
        collision.bakeSnaps(List.of());
        assertEquals(0, ground(collision).length);
        assertEquals(0, avoid(collision).length);
        assertFalse(collision.hasAvoidTris());

        // Avoid-only bake leaves the ground soup empty.
        collision.bakeSnaps(List.of(
            new CollisionTris.Snap(tri(), new Matrix4(), 5L, null, true)));
        assertEquals(0, ground(collision).length);
        assertArrayEquals(tri(), avoid(collision), EPS);
    }

    @Test
    void retainVariantFiltersAvoidByTileKey() {
        CollisionTris collision = new CollisionTris();
        collision.appendSnap(new CollisionTris.Snap(tri(), new Matrix4(), 1L));
        collision.appendSnap(new CollisionTris.Snap(tri(),
            new Matrix4().setToTranslation(100f, 20f, 300f), 2L, null, true));
        collision.appendSnap(new CollisionTris.Snap(tri(),
            new Matrix4().setToTranslation(0f, 0f, 500f), 1L, null, true));

        // Retain {1}: ground key1 and avoid key1 survive; avoid key2 drops.
        collision.bakeSnaps(List.of(), Set.of(1L));
        assertArrayEquals(tri(), ground(collision), EPS);
        float[] onlyAvoid500 = {0f, 0f, 500f, 10f, 0f, 500f, 0f, 0f, 510f};
        assertArrayEquals(onlyAvoid500, avoid(collision), EPS);

        // Null retain set drops both lists.
        collision.bakeSnaps(List.of(), null);
        assertEquals(0, ground(collision).length);
        assertEquals(0, avoid(collision).length);
    }

    @Test
    void copyRetainedFromCopiesAvoidForRetainedTilesOnly() {
        Object tokA = new Object();
        CollisionTris src = new CollisionTris();
        src.appendSnap(new CollisionTris.Snap(tri(), new Matrix4(), 1L, tokA));
        src.appendSnap(new CollisionTris.Snap(tri(),
            new Matrix4().setToTranslation(0f, 0f, 500f), 1L, tokA, true));
        src.appendSnap(new CollisionTris.Snap(tri(),
            new Matrix4().setToTranslation(100f, 20f, 300f), 2L, tokA, true));

        CollisionTris dst = new CollisionTris();
        dst.copyRetainedFrom(src, Set.of(1L));
        assertArrayEquals(tri(), ground(dst), EPS);
        float[] onlyAvoid500 = {0f, 0f, 500f, 10f, 0f, 500f, 0f, 0f, 510f};
        assertArrayEquals(onlyAvoid500, avoid(dst), EPS);

        // Removal in dst is list-level only: src keeps both channels.
        assertEquals(2, dst.removeSnapsByOwner(tokA).size());
        assertEquals(0, ground(dst).length);
        assertEquals(0, avoid(dst).length);
        assertArrayEquals(tri(), ground(src), EPS);
        float[] srcAvoid = {0f, 0f, 500f, 10f, 0f, 500f, 0f, 0f, 510f,
            100f, 20f, 300f, 110f, 20f, 300f, 100f, 20f, 310f};
        assertArrayEquals(srcAvoid, avoid(src), EPS);
    }

    @Test
    void appendSnapAvoidReturnsPaddedBoxAndGuards() {
        CollisionTris collision = new CollisionTris();
        BoundingBox box = collision.appendSnap(new CollisionTris.Snap(tri(),
            new Matrix4().setToTranslation(100f, 20f, 300f), 9L, null, true));
        assertBox(box, 99f, 19f, 299f, 111f, 21f, 311f);

        // Guards mirror the ground path: null/short/world-null append nothing.
        assertNull(collision.appendSnap(null));
        assertNull(collision.appendSnap(new CollisionTris.Snap(null, new Matrix4(), 9L, null, true)));
        assertNull(collision.appendSnap(new CollisionTris.Snap(tri(), null, 9L, null, true)));
        assertNull(collision.appendSnap(new CollisionTris.Snap(
            new float[] {0f, 0f, 0f, 10f, 0f, 0f, 0f, 0f}, new Matrix4(), 9L, null, true)));
        float[] onlyAvoidB = {100f, 20f, 300f, 110f, 20f, 300f, 100f, 20f, 310f};
        assertArrayEquals(onlyAvoidB, avoid(collision), EPS);
        assertEquals(0, ground(collision).length);
    }

    // ---- legacy bake(List<Pending>) routing (synthetic NIF fixtures
    // mirror CollisionMeshRoutingTest helpers) ----

    private static NiNode node(String recordName, int... children) {
        NiNode node = new NiNode();
        node.recordName = recordName;
        for (int child : children) {
            node.children.add(child);
        }
        return node;
    }

    private static NiTriBasedGeom geomAt(int data, float dx) {
        NiTriBasedGeom geom = new NiTriBasedGeom();
        geom.recordName = "NiTriShape";
        geom.data = data;
        geom.transform.translation.set(dx, 0f, 0f);
        return geom;
    }

    private static NiTriShapeData triData() {
        NiTriShapeData data = new NiTriShapeData();
        data.vertices = new float[] {0f, 0f, 0f, 10f, 0f, 0f, 0f, 0f, 10f};
        data.triangles = new short[] {0, 1, 2};
        return data;
    }

    private static NifFile file(NifRecord... records) {
        NifFile file = new NifFile();
        for (int i = 0; i < records.length; i++) {
            records[i].recordIndex = i;
            file.records.add(records[i]);
        }
        file.roots.add(0);
        return file;
    }

    @Test
    void bakePendingRoutesAvoidOnlyMeshToAvoidList() {
        // root(0) -> AvoidNode(1) -> geom(2) -> data(3): tris empty,
        // avoidTris = TRI. bake() must keep the ground soup empty.
        CollisionMesh mesh = CollisionMesh.build(file(
            node("NiNode", 1),
            node("AvoidNode", 2),
            geomAt(3, 0f),
            triData()));
        assertTrue(mesh.isEmpty());
        assertTrue(mesh.hasAvoid());

        CollisionTris collision = new CollisionTris();
        collision.bake(List.of(new CollisionMesh.Pending(mesh, new SceneNode(), 1, 2)));

        assertEquals(0, ground(collision).length);
        assertArrayEquals(tri(), avoid(collision), EPS);
        assertTrue(collision.hasAvoidTris());
    }

    @Test
    void bakePendingMixedAndNoAvoidMeshes() {
        // root(0) -> [AvoidNode(1)->geomA(2)->data(5) at +100, geomB(3)->data(4)]
        CollisionMesh mixed = CollisionMesh.build(file(
            node("NiNode", 1, 3),
            node("AvoidNode", 2),
            geomAt(5, 100f),
            geomAt(4, 0f),
            triData(),
            triData()));
        // root(0) -> geom(1) -> data(2): normal only.
        CollisionMesh plain = CollisionMesh.build(file(
            node("NiNode", 1),
            geomAt(2, 0f),
            triData()));
        assertFalse(plain.hasAvoid());

        CollisionTris collision = new CollisionTris();
        collision.bake(List.of(
            new CollisionMesh.Pending(mixed, new SceneNode(), 0, 0),
            new CollisionMesh.Pending(plain, new SceneNode(), 0, 0)));

        float[] groundBoth = {0f, 0f, 0f, 10f, 0f, 0f, 0f, 0f, 10f,
            0f, 0f, 0f, 10f, 0f, 0f, 0f, 0f, 10f};
        assertArrayEquals(groundBoth, ground(collision), EPS);
        float[] avoidOnly = {100f, 0f, 0f, 110f, 0f, 0f, 100f, 0f, 10f};
        assertArrayEquals(avoidOnly, avoid(collision), EPS);
    }
}
