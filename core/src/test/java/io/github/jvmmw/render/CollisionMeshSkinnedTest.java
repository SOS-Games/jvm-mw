package io.github.jvmmw.render;

import io.github.jvmmw.nif.NiKeyframeController;
import io.github.jvmmw.nif.NiNode;
import io.github.jvmmw.nif.NiSkinData;
import io.github.jvmmw.nif.NiSkinInstance;
import io.github.jvmmw.nif.NiStringExtraData;
import io.github.jvmmw.nif.NiTriBasedGeom;
import io.github.jvmmw.nif.NiTriShapeData;
import io.github.jvmmw.nif.NifFile;
import io.github.jvmmw.nif.NifRecord;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Skinned-geometry promotion seam (@ f4bec41 premise, verified):
 * upstream clears the animated flag for skinned geometry
 * (bulletnifloader.cpp:279-280) but still builds its collision
 * shape and adds it to the compound (:282-284,311-318), avoid
 * channel included (:320-325), using NiSkinPartition true
 * triangles/strips when partitioned and data triangles otherwise
 * (node.cpp:289-304,323-353). Locally the partition pointer is
 * retained on NiSkinData and derived true lists on
 * SkinPartitionData.Partition, so CollisionMesh appends the
 * retained {@code skinnedTris}/{@code skinnedAvoidTris} after the
 * static bake with re-pointed slices in {@code geometries}
 * (animated=false), while the pre-promotion channels stay retained
 * in {@code skinnedGeometries}. Non-skinned output is
 * byte-identical.
 *
 * <p>Hand arithmetic mirrors CollisionMeshAnimatedSignalTest: one
 * triangle (0,0,0) (10,0,0) (0,0,10) under identity bakes verbatim
 * ({@link #TRI}); a +100/+200 x-offset sibling bakes TRI100/TRI200.
 */
class CollisionMeshSkinnedTest {
    private static final float EPS = 1e-4f;
    private static final float[] TRI = {0f, 0f, 0f, 10f, 0f, 0f, 0f, 0f, 10f};
    private static final float[] TRI100 = {100f, 0f, 0f, 110f, 0f, 0f, 100f, 0f, 10f};
    private static final float[] TRI200 = {200f, 0f, 0f, 210f, 0f, 0f, 200f, 0f, 10f};
    /** NiTimeController Flag_Active (base.hpp:28 @ f4bec41). */
    private static final int FLAG_ACTIVE = 0x8;

    private static NiNode node(String recordName, int flags, int... children) {
        NiNode node = new NiNode();
        node.recordName = recordName;
        node.flags = flags;
        for (int child : children) {
            node.children.add(child);
        }
        return node;
    }

    private static NiTriBasedGeom geomAt(int data, float dx, int skin) {
        NiTriBasedGeom geom = new NiTriBasedGeom();
        geom.recordName = "NiTriShape";
        geom.data = data;
        geom.skin = skin;
        geom.transform.translation.set(dx, 0f, 0f);
        return geom;
    }

    private static NiTriShapeData triData() {
        NiTriShapeData data = new NiTriShapeData();
        data.vertices = new float[] {0f, 0f, 0f, 10f, 0f, 0f, 0f, 0f, 10f};
        data.triangles = new short[] {0, 1, 2};
        return data;
    }

    private static NifRecord named(String recordName) {
        NifRecord rec = new NifRecord();
        rec.recordName = recordName;
        return rec;
    }

    private static NiStringExtraData strExtra(String data) {
        NiStringExtraData extra = new NiStringExtraData();
        extra.recordName = "NiStringExtraData";
        extra.data = data;
        return extra;
    }

    /** Records in order (index = position), record 0 rooted. */
    private static NifFile file(NifRecord... records) {
        NifFile file = new NifFile();
        for (int i = 0; i < records.length; i++) {
            records[i].recordIndex = i;
            file.records.add(records[i]);
        }
        file.roots.add(0);
        return file;
    }

    private static void assertSkinnedSlice(CollisionMesh.GeometrySlice slice, int recordIndex,
            boolean avoid, int childIndex, int triOffset, int triLength) {
        assertEquals(recordIndex, slice.recordIndex);
        assertFalse(slice.animated);
        assertEquals(avoid, slice.avoid);
        assertTrue(slice.skinned);
        assertEquals(childIndex, slice.childIndex);
        assertEquals(triOffset, slice.triOffset);
        assertEquals(triLength, slice.triLength);
    }

    @Test
    void skinnedOnlyPromotesBindPoseTrisIntoStaticBake() {
        // root(0) -> skinned geom(1, skin=3) -> data(2); skin rec(3).
        // The bind-pose triangle lands in the static bake (no longer
        // isEmpty, so the CellSceneBuilder placement gate passes on
        // both clauses); the retained skinned channel is kept too.
        // x basename never animates it.
        NifFile file = file(node("NiNode", 0, 1), geomAt(2, 0f, 3), triData(),
            named("NiSkinData"));
        CollisionMesh mesh = CollisionMesh.build("xbody.nif", file);
        assertNotSame(CollisionMesh.EMPTY, mesh);
        assertFalse(mesh.isEmpty());
        assertTrue(!mesh.isEmpty() || mesh.hasSkinnedGeometry());
        assertArrayEquals(TRI, mesh.tris, EPS);
        assertEquals(1, mesh.geometries.length);
        assertSkinnedSlice(mesh.geometries[0], 1, false, 0, 0, 9);
        assertFalse(mesh.hasAnimatedGeometry());
        assertTrue(mesh.hasSkinnedGeometry());
        assertArrayEquals(TRI, mesh.skinnedTris, EPS);
        assertEquals(0, mesh.skinnedAvoidTris.length);
        assertEquals(1, mesh.skinnedGeometries.length);
        assertSkinnedSlice(mesh.skinnedGeometries[0], 1, false, 0, 0, 9);
    }

    @Test
    void mixedNormalAndSkinnedAppendSkinnedAfterStatic() {
        // root(0) -> [normal(1)->data(3) dx0, skinnedA(2)->data(4) dx100,
        //             skinnedB(5)->data(7) dx200]; skin rec(6).
        // Static bake holds the normal triangle first, then the two
        // skinned triangles appended; promoted slices continue the
        // static channel's child counter and offset tiling. Retained
        // skinned slices keep indexing their own channel.
        NifFile file = file(
            node("NiNode", 0, 1, 2, 5),
            geomAt(3, 0f, -1),
            geomAt(4, 100f, 6),
            triData(),
            triData(),
            geomAt(7, 200f, 6),
            named("NiSkinData"),
            triData());
        CollisionMesh mesh = CollisionMesh.build("meshes/thing.nif", file);
        float[] all = {0f, 0f, 0f, 10f, 0f, 0f, 0f, 0f, 10f,
            100f, 0f, 0f, 110f, 0f, 0f, 100f, 0f, 10f,
            200f, 0f, 0f, 210f, 0f, 0f, 200f, 0f, 10f};
        assertArrayEquals(all, mesh.tris, EPS);
        assertEquals(3, mesh.geometries.length);
        assertEquals(1, mesh.geometries[0].recordIndex);
        assertFalse(mesh.geometries[0].skinned);
        assertEquals(0, mesh.geometries[0].childIndex);
        assertEquals(0, mesh.geometries[0].triOffset);
        assertSkinnedSlice(mesh.geometries[1], 2, false, 1, 9, 9);
        assertSkinnedSlice(mesh.geometries[2], 5, false, 2, 18, 9);
        float[] bothSkinned = {100f, 0f, 0f, 110f, 0f, 0f, 100f, 0f, 10f,
            200f, 0f, 0f, 210f, 0f, 0f, 200f, 0f, 10f};
        assertArrayEquals(bothSkinned, mesh.skinnedTris, EPS);
        assertEquals(2, mesh.skinnedGeometries.length);
        assertSkinnedSlice(mesh.skinnedGeometries[0], 2, false, 0, 0, 9);
        assertSkinnedSlice(mesh.skinnedGeometries[1], 5, false, 1, 9, 9);
        assertFalse(mesh.hasAnimatedGeometry());
        // Merged slices tile tris contiguously for compound cooking.
        assertNotNull(BulletWorld.compoundSlices(mesh.tris, mesh.geometries));
    }

    @Test
    void skinnedUnderAvoidNodePromotesIntoAvoidChannel() {
        // root(0) -> avoid(1) -> skinned geom(2, skin=4) -> data(3); skin(4).
        // Promoted into avoidTris (upstream mAvoidCollisionShape gets
        // the child too, :320-325) with the retained channel kept.
        NifFile file = file(
            node("NiNode", 0, 1),
            node("AvoidNode", 0, 2),
            geomAt(3, 100f, 4),
            triData(),
            named("NiSkinData"));
        CollisionMesh mesh = CollisionMesh.build(null, file);
        assertNotSame(CollisionMesh.EMPTY, mesh);
        assertEquals(0, mesh.skinnedTris.length);
        assertEquals(0, mesh.tris.length);
        assertArrayEquals(TRI100, mesh.avoidTris, EPS);
        assertEquals(1, mesh.geometries.length);
        assertSkinnedSlice(mesh.geometries[0], 2, true, 0, 0, 9);
        assertArrayEquals(TRI100, mesh.skinnedAvoidTris, EPS);
        assertEquals(1, mesh.skinnedGeometries.length);
        assertSkinnedSlice(mesh.skinnedGeometries[0], 2, true, 0, 0, 9);
        assertFalse(mesh.hasAnimatedGeometry());
    }

    @Test
    void ncDefaultDropsNormalSkinnedKeepsAvoidSkinned() {
        // NC root extra routes DEFAULT (normal channel dropped, as
        // for static tris, promoted skinned included).
        // root(0, extra=6) -> [skinnedN(1)->data(3),
        // avoid(2)->skinnedA(4)->data(5) dx100]; str(6); skin ptr = 6.
        NiNode root = node("NiNode", 0, 1, 2);
        root.extra = 6;
        NifFile file = file(root,
            geomAt(3, 0f, 6),
            node("AvoidNode", 0, 4),
            triData(),
            geomAt(5, 100f, 6),
            triData(),
            strExtra("NC___"));
        CollisionMesh mesh = CollisionMesh.build(null, file);
        assertNotSame(CollisionMesh.EMPTY, mesh);
        assertEquals(0, mesh.skinnedTris.length);
        assertEquals(0, mesh.tris.length);
        assertArrayEquals(TRI100, mesh.avoidTris, EPS);
        assertEquals(1, mesh.geometries.length);
        assertSkinnedSlice(mesh.geometries[0], 4, true, 0, 0, 9);
        assertArrayEquals(TRI100, mesh.skinnedAvoidTris, EPS);
        assertEquals(1, mesh.skinnedGeometries.length);
        assertSkinnedSlice(mesh.skinnedGeometries[0], 4, true, 0, 0, 9);
    }

    @Test
    void skinnedNeverAnimatedEvenWithKeyframeAndXBasename() {
        // bulletnifloader.cpp:279-280 @ f4bec41 resets mAnimated for
        // skinned geometry regardless of either signal.
        // root(0, controller=4) -> skinned geom(1, skin=5) -> data(2);
        // keyframe(4, active); skin rec(5).
        NiNode root = node("NiNode", 0, 1);
        root.controller = 4;
        NiKeyframeController kf = new NiKeyframeController();
        kf.recordName = "NiKeyframeController";
        kf.flags = FLAG_ACTIVE;
        kf.next = -1;
        NifFile file = file(root, geomAt(2, 0f, 5), triData(), named("NiNode"), kf,
            named("NiSkinData"));
        CollisionMesh mesh = CollisionMesh.build("meshes/xbody.nif", file);
        assertTrue(mesh.hasSkinnedGeometry());
        assertFalse(mesh.hasAnimatedGeometry());
        assertArrayEquals(TRI, mesh.tris, EPS);
        assertEquals(1, mesh.geometries.length);
        assertFalse(mesh.geometries[0].animated);
        assertTrue(mesh.geometries[0].skinned);
        assertEquals(1, mesh.skinnedGeometries.length);
        assertFalse(mesh.skinnedGeometries[0].animated);
    }

    @Test
    void animatedNormalPlusSkinnedTilesAndSkipsAnimatedHelpers() {
        // root(0) -> [plain(1)->data(3) dx0, skinned(2)->data(6) dx100];
        // x basename animates the plain slice only. Promoted skinned
        // slice tiles tris as compound child 1 but stays out of the
        // animated-child / load-pose helpers.
        NifFile file = file(
            node("NiNode", 0, 1, 2),
            geomAt(3, 0f, -1),
            geomAt(6, 100f, 4),
            triData(),
            named("NiSkinData"),
            named("NiNode"),
            triData());
        CollisionMesh mesh = CollisionMesh.build("xdoor.nif", file);
        assertTrue(mesh.hasAnimatedGeometry());
        float[] both = {0f, 0f, 0f, 10f, 0f, 0f, 0f, 0f, 10f,
            100f, 0f, 0f, 110f, 0f, 0f, 100f, 0f, 10f};
        assertArrayEquals(both, mesh.tris, EPS);
        assertEquals(2, mesh.geometries.length);
        assertTrue(mesh.geometries[0].animated);
        assertSkinnedSlice(mesh.geometries[1], 2, false, 1, 9, 9);
        CollisionMesh.GeometrySlice[] compounds =
            BulletWorld.compoundSlices(mesh.tris, mesh.geometries);
        assertNotNull(compounds);
        assertEquals(2, compounds.length);
        int[] animatedChildren = BulletWorld.animatedChildIndices(compounds);
        assertArrayEquals(new int[] {0}, animatedChildren);
        assertEquals(1, BulletWorld.animatedLoadPosesFor(compounds, animatedChildren).length);
    }

    /** Quad data whose data triangles (3,2,1) partitioned mode must ignore. */
    private static NiTriShapeData quadData() {
        NiTriShapeData data = new NiTriShapeData();
        data.vertices = new float[] {0f, 0f, 0f, 10f, 0f, 0f, 0f, 0f, 10f, 10f, 0f, 10f};
        data.triangles = new short[] {3, 2, 1};
        return data;
    }

    /** SkinPartitionData via reflection: its constructor is package-private to io.github.jvmmw.nif. */
    private static NifFile.SkinPartitionData partitionRecord(short[] trueTriangles,
            short[]... trueStrips) throws Exception {
        var ctor = NifFile.SkinPartitionData.class.getDeclaredConstructor(String.class);
        ctor.setAccessible(true);
        NifFile.SkinPartitionData rec = ctor.newInstance("NiSkinPartition");
        rec.recordName = "NiSkinPartition";
        var partCtor = NifFile.SkinPartitionData.Partition.class.getDeclaredConstructor();
        partCtor.setAccessible(true);
        NifFile.SkinPartitionData.Partition part = partCtor.newInstance();
        part.trueTriangles = trueTriangles;
        part.trueStrips.addAll(java.util.Arrays.asList(trueStrips));
        rec.partitions.add(part);
        return rec;
    }

    /** root(0) -> skinned geom(1, skin=3) -> quad(2); instance(3)->data(4)->partition(5). */
    private static NifFile partitionedFile(NifFile.SkinPartitionData partitions) {
        NiSkinInstance skin = new NiSkinInstance();
        skin.recordName = "NiSkinInstance";
        skin.data = 4;
        NiSkinData skinData = new NiSkinData();
        skinData.recordName = "NiSkinData";
        skinData.partition = 5;
        return file(node("NiNode", 0, 1), geomAt(2, 0f, 3), quadData(), skin, skinData, partitions);
    }

    @Test
    void stripPartitionedSkinnedEmitsTrueStripTriangles() throws Exception {
        // True strip (0,1,2,3) over the quad triangulates per
        // stripsToBtTriangleMesh (node.cpp:36-59 @ f4bec41):
        // i=2 even (0,1,2); i=3 odd (1,3,2). Data triangles ignored.
        NifFile file = partitionedFile(partitionRecord(new short[0], new short[] {0, 1, 2, 3}));
        CollisionMesh mesh = CollisionMesh.build(null, file);
        float[] expected = {0f, 0f, 0f, 10f, 0f, 0f, 0f, 0f, 10f,
            10f, 0f, 0f, 10f, 0f, 10f, 0f, 0f, 10f};
        assertArrayEquals(expected, mesh.tris, EPS);
        assertArrayEquals(expected, mesh.skinnedTris, EPS);
        assertEquals(1, mesh.geometries.length);
        assertSkinnedSlice(mesh.geometries[0], 1, false, 0, 0, 18);
        assertTrue(mesh.hasSkinnedGeometry());
        assertFalse(mesh.hasAnimatedGeometry());
    }

    @Test
    void trianglePartitionedSkinnedEmitsTrueTriangles() throws Exception {
        // True triangles (0,1,2) replace the data triangles (3,2,1).
        NifFile file = partitionedFile(partitionRecord(new short[] {0, 1, 2}));
        CollisionMesh mesh = CollisionMesh.build(null, file);
        assertArrayEquals(TRI, mesh.tris, EPS);
        assertEquals(1, mesh.geometries.length);
        assertSkinnedSlice(mesh.geometries[0], 1, false, 0, 0, 9);
    }

    @Test
    void plainMeshRetainsNoSkinnedData() {
        // root(0) -> plain geom(1) -> data(2): legacy expectations hold.
        NifFile file = file(node("NiNode", 0, 1), geomAt(2, 0f, -1), triData());
        CollisionMesh mesh = CollisionMesh.build(null, file);
        assertArrayEquals(TRI, mesh.tris, EPS);
        assertEquals(0, mesh.skinnedTris.length);
        assertEquals(0, mesh.skinnedAvoidTris.length);
        assertEquals(0, mesh.skinnedGeometries.length);
        assertFalse(mesh.hasSkinnedGeometry());
        assertFalse(mesh.geometries[0].skinned);
        // The EMPTY singleton carries empty retention too.
        assertEquals(0, CollisionMesh.EMPTY.skinnedTris.length);
        assertEquals(0, CollisionMesh.EMPTY.skinnedGeometries.length);
        assertFalse(CollisionMesh.EMPTY.hasSkinnedGeometry());
    }

    @Test
    void skinnedGeometryEmittingNothingRetainsNoSlice() {
        // Skinned geom(1) points at record 0 (not NiTriShapeData):
        // upstream returns before registration (node.cpp:283-284
        // null shape -> bulletnifloader.cpp:282-284), so nothing is
        // retained and the EMPTY singleton is kept.
        NifFile file = file(node("NiNode", 0, 1), geomAt(0, 0f, 2), named("NiSkinData"));
        CollisionMesh mesh = CollisionMesh.build(null, file);
        assertSame(CollisionMesh.EMPTY, mesh);
    }
}
