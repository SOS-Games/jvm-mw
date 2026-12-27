package io.github.jvmmw.render;

import io.github.jvmmw.nif.NiKeyframeController;
import io.github.jvmmw.nif.NiNode;
import io.github.jvmmw.nif.NiStringExtraData;
import io.github.jvmmw.nif.NiTriBasedGeom;
import io.github.jvmmw.nif.NiTriShapeData;
import io.github.jvmmw.nif.NifFile;
import io.github.jvmmw.nif.NifRecord;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Animated-shape signal retention: each emitted geometry records
 * whether upstream would register it in mAnimatedShapes
 * (bulletnifloader.cpp:316-317 @ f4bec41) — mesh basename starts
 * with x/X (:21-26,69), or an ancestor (or the geometry itself)
 * carries an active NiKeyframe/NiPath/NiRoll controller
 * (:198-214, Flag_Active base.hpp:28,48), skinned geometry never
 * (:279-280). Non-skinned {@code tris}/{@code avoidTris} bytes are
 * unchanged; skinned tris are promoted without the animated mark
 * (see CollisionMeshSkinnedTest).
 *
 * <p>Hand arithmetic mirrors CollisionMeshRoutingTest: one-triangle
 * geometry (0,0,0) (10,0,0) (0,0,10) under identity transforms
 * bakes verbatim ({@link #TRI}); the +100 sibling bakes
 * {@link #TRI100}. NiPath/NiRoll fixtures are plain records named
 * as the parser names its stubs (NifFile.java:112-114): the stub
 * discards flags/next, so presence is the retained signal.
 */
class CollisionMeshAnimatedSignalTest {
    private static final float EPS = 1e-4f;
    private static final float[] TRI = {0f, 0f, 0f, 10f, 0f, 0f, 0f, 0f, 10f};
    private static final float[] TRI100 = {100f, 0f, 0f, 110f, 0f, 0f, 100f, 0f, 10f};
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

    private static NiKeyframeController keyframe(int flags, int next) {
        NiKeyframeController kf = new NiKeyframeController();
        kf.recordName = "NiKeyframeController";
        kf.flags = flags;
        kf.next = next;
        return kf;
    }

    private static NifRecord named(String recordName) {
        NifRecord rec = new NifRecord();
        rec.recordName = recordName;
        return rec;
    }

    private static NiStringExtraData strExtra(String data, int next) {
        NiStringExtraData extra = new NiStringExtraData();
        extra.recordName = "NiStringExtraData";
        extra.data = data;
        extra.extra = next;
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

    /** root(0) -&gt; geom(1) -&gt; data(2), plus trailing records at 3.. */
    private static NifFile plainFile(NifRecord... trailing) {
        NifRecord[] all = new NifRecord[3 + trailing.length];
        all[0] = node("NiNode", 0, 1);
        all[1] = geomAt(2, 0f);
        all[2] = triData();
        System.arraycopy(trailing, 0, all, 3, trailing.length);
        return file(all);
    }

    private static void assertSlice(CollisionMesh.GeometrySlice slice, int recordIndex,
            boolean animated, boolean avoid, int childIndex, int triOffset, int triLength) {
        assertEquals(recordIndex, slice.recordIndex);
        assertEquals(animated, slice.animated);
        assertEquals(avoid, slice.avoid);
        assertEquals(childIndex, slice.childIndex);
        assertEquals(triOffset, slice.triOffset);
        assertEquals(triLength, slice.triLength);
    }

    // ---- x/X basename signal (bulletnifloader.cpp:21-26,69) ----

    @Test
    void plainMeshRetainsNotAnimatedSliceAndIdenticalTris() {
        CollisionMesh mesh = CollisionMesh.build(null, plainFile());
        assertArrayEquals(TRI, mesh.tris, EPS);
        assertEquals(1, mesh.geometries.length);
        assertSlice(mesh.geometries[0], 1, false, false, 0, 0, 9);
        assertFalse(mesh.hasAnimatedGeometry());
        // The path-less overload agrees.
        assertArrayEquals(TRI, CollisionMesh.build(plainFile()).tris, EPS);
        assertFalse(CollisionMesh.build(plainFile()).hasAnimatedGeometry());
    }

    @Test
    void xBasenameMarksAnimatedWithoutChangingTris() {
        CollisionMesh mesh = CollisionMesh.build("meshes/xdoor.nif", plainFile());
        assertArrayEquals(TRI, mesh.tris, EPS);
        assertEquals(1, mesh.geometries.length);
        assertSlice(mesh.geometries[0], 1, true, false, 0, 0, 9);
        assertTrue(mesh.hasAnimatedGeometry());
    }

    @Test
    void basenameOnlyCountsUppercaseAndBackslashes() {
        assertTrue(CollisionMesh.build("XDoor.NIF", plainFile()).hasAnimatedGeometry());
        assertTrue(CollisionMesh.build("meshes\\xdoor.nif", plainFile()).hasAnimatedGeometry());
        // An x directory above a plain basename does not count.
        assertFalse(CollisionMesh.build("meshes/x/thing.nif", plainFile()).hasAnimatedGeometry());
        assertFalse(CollisionMesh.build("meshes/axdoor.nif", plainFile()).hasAnimatedGeometry());
    }

    // ---- motion-controller signal (bulletnifloader.cpp:198-214) ----

    @Test
    void activeKeyframeOnAncestorMarksAnimated() {
        // root(0, controller=3) -&gt; geom(1) -&gt; data(2); keyframe(3, active)
        NiNode root = node("NiNode", 0, 1);
        root.controller = 3;
        NifFile file = file(root, geomAt(2, 0f), triData(), keyframe(FLAG_ACTIVE, -1));
        CollisionMesh mesh = CollisionMesh.build("meshes/door.nif", file);
        assertArrayEquals(TRI, mesh.tris, EPS);
        assertSlice(mesh.geometries[0], 1, true, false, 0, 0, 9);
        assertTrue(mesh.hasAnimatedGeometry());
    }

    @Test
    void inactiveKeyframeDoesNotMarkAnimated() {
        // isActive() is false without Flag_Active (base.hpp:48).
        NiNode root = node("NiNode", 0, 1);
        root.controller = 3;
        NifFile file = file(root, geomAt(2, 0f), triData(), keyframe(0, -1));
        CollisionMesh mesh = CollisionMesh.build(null, file);
        assertArrayEquals(TRI, mesh.tris, EPS);
        assertSlice(mesh.geometries[0], 1, false, false, 0, 0, 9);
        assertFalse(mesh.hasAnimatedGeometry());
    }

    @Test
    void controllerChainFollowsKeyframeNextToPathStub() {
        // root.controller -&gt; inactive keyframe(3) -&gt; next=4 (NiPathController stub).
        NiNode root = node("NiNode", 0, 1);
        root.controller = 3;
        NifFile file = file(root, geomAt(2, 0f), triData(), keyframe(0, 4),
            named("NiPathController"));
        assertTrue(CollisionMesh.build(null, file).hasAnimatedGeometry());
    }

    @Test
    void rollControllerPresenceMarksAnimatedVisDoesNot() {
        NiNode rollRoot = node("NiNode", 0, 1);
        rollRoot.controller = 3;
        NifFile roll = file(rollRoot, geomAt(2, 0f), triData(), named("NiRollController"));
        assertTrue(CollisionMesh.build(null, roll).hasAnimatedGeometry());

        NiNode visRoot = node("NiNode", 0, 1);
        visRoot.controller = 3;
        NifFile vis = file(visRoot, geomAt(2, 0f), triData(), named("NiVisController"));
        assertFalse(CollisionMesh.build(null, vis).hasAnimatedGeometry());
    }

    @Test
    void controllerOnGeometryItselfMarksAnimated() {
        NiTriBasedGeom geom = geomAt(2, 0f);
        geom.controller = 3;
        NifFile file = file(node("NiNode", 0, 1), geom, triData(), keyframe(FLAG_ACTIVE, -1));
        assertTrue(CollisionMesh.build(null, file).hasAnimatedGeometry());
    }

    @Test
    void controllerMarkSticksToSubtreeNotSiblings() {
        // root(0) -&gt; [ctrlNode(1, controller=5) -&gt; geomA(2)-&gt;data(4) at +100,
        //             geomB(3)-&gt;data(6)]; keyframe(5, active)
        // The by-value args copy (:198-214) marks only ctrlNode's subtree.
        NiNode ctrlNode = node("NiNode", 0, 2);
        ctrlNode.controller = 5;
        NifFile file = file(
            node("NiNode", 0, 1, 3),
            ctrlNode,
            geomAt(4, 100f),
            geomAt(6, 0f),
            triData(),
            keyframe(FLAG_ACTIVE, -1),
            triData());
        CollisionMesh mesh = CollisionMesh.build(null, file);
        float[] both = {100f, 0f, 0f, 110f, 0f, 0f, 100f, 0f, 10f,
            0f, 0f, 0f, 10f, 0f, 0f, 0f, 0f, 10f};
        assertArrayEquals(both, mesh.tris, EPS);
        assertEquals(2, mesh.geometries.length);
        assertSlice(mesh.geometries[0], 2, true, false, 0, 0, 9);
        assertSlice(mesh.geometries[1], 3, false, false, 1, 9, 9);
        assertTrue(mesh.hasAnimatedGeometry());
    }

    // ---- skinned, avoid, DEFAULT, and emit-order retention ----

    @Test
    void skinnedGeometryPromotesButStaysNotAnimated() {
        // Skinned geometry is never animated (:279-280): its tris are
        // promoted into the static bake with a non-animated slice, so
        // even an x basename keeps hasAnimated false, while the
        // retained skinned channels are kept as well.
        // Full skinned coverage: CollisionMeshSkinnedTest.
        NiTriBasedGeom geom = geomAt(2, 0f);
        geom.skin = 3;
        NifFile file = file(node("NiNode", 0, 1), geom, triData(), named("NiSkinData"));
        CollisionMesh mesh = CollisionMesh.build("xdoor.nif", file);
        assertNotSame(CollisionMesh.EMPTY, mesh);
        assertArrayEquals(TRI, mesh.tris, EPS);
        assertEquals(1, mesh.geometries.length);
        assertFalse(mesh.geometries[0].animated);
        assertTrue(mesh.geometries[0].skinned);
        assertFalse(mesh.hasAnimatedGeometry());
        assertEquals(1, mesh.skinnedGeometries.length);
        assertArrayEquals(TRI, mesh.skinnedTris, EPS);
        assertFalse(mesh.skinnedGeometries[0].animated);
        assertTrue(mesh.skinnedGeometries[0].skinned);
    }

    @Test
    void avoidOnlyMeshRetainsAvoidSliceButNoAnimatedGeometry() {
        // Upstream registers animated shapes only in the non-avoid
        // compound (:311-317); the avoid slice keeps the computed
        // signal but hasAnimatedGeometry stays false.
        // root(0) -&gt; avoid(1) -&gt; geom(2) -&gt; data(3)
        NifFile file = file(
            node("NiNode", 0, 1),
            node("AvoidNode", 0, 2),
            geomAt(3, 0f),
            triData());
        CollisionMesh mesh = CollisionMesh.build("xdoor.nif", file);
        assertNotSame(CollisionMesh.EMPTY, mesh);
        assertArrayEquals(TRI, mesh.avoidTris, EPS);
        assertEquals(1, mesh.geometries.length);
        assertSlice(mesh.geometries[0], 2, true, true, 0, 0, 9);
        assertFalse(mesh.hasAnimatedGeometry());
    }

    @Test
    void mixedChannelsKeepSeparateChildIndicesAndOffsets() {
        // root(0) -&gt; [geomNormal(1)-&gt;data(3), avoid(2)-&gt;geomAvoid(4)-&gt;data(5) at +100]
        NifFile file = file(
            node("NiNode", 0, 1, 2),
            geomAt(3, 0f),
            node("AvoidNode", 0, 4),
            triData(),
            geomAt(5, 100f),
            triData());
        CollisionMesh mesh = CollisionMesh.build("meshes/door.nif", file);
        assertArrayEquals(TRI, mesh.tris, EPS);
        assertArrayEquals(TRI100, mesh.avoidTris, EPS);
        assertEquals(2, mesh.geometries.length);
        assertSlice(mesh.geometries[0], 1, false, false, 0, 0, 9);
        assertSlice(mesh.geometries[1], 4, false, true, 0, 0, 9);
        assertFalse(mesh.hasAnimatedGeometry());
    }

    @Test
    void ncDefaultDropsNormalSlicesKeepsAvoid() {
        // NC root extra routes DEFAULT: normal tris drop (existing
        // routing), so normal slices drop with them; avoid remains.
        // root(0, extra=6) -&gt; [geom(1)-&gt;data(3), avoid(2)-&gt;geomA(4)-&gt;data(5)]; str(6)
        NiNode root = node("NiNode", 0, 1, 2);
        root.extra = 6;
        NifFile file = file(root,
            geomAt(3, 0f),
            node("AvoidNode", 0, 4),
            triData(),
            geomAt(5, 100f),
            triData(),
            strExtra("NC___", -1));
        CollisionMesh mesh = CollisionMesh.build("xdoor.nif", file);
        assertNotSame(CollisionMesh.EMPTY, mesh);
        assertEquals(0, mesh.tris.length);
        assertArrayEquals(TRI100, mesh.avoidTris, EPS);
        assertEquals(1, mesh.geometries.length);
        assertSlice(mesh.geometries[0], 4, true, true, 0, 0, 9);
        assertFalse(mesh.hasAnimatedGeometry());
        // NC with no avoid geometry is the EMPTY singleton, slices included.
        NiNode ncRoot = node("NiNode", 0, 1);
        ncRoot.extra = 3;
        NifFile ncOnly = file(ncRoot, geomAt(2, 0f), triData(), strExtra("NC___", -1));
        assertSame(CollisionMesh.EMPTY, CollisionMesh.build("xdoor.nif", ncOnly));
    }

    @Test
    void geometryEmittingNothingRetainsNoSlice() {
        // geomBad(1) points at record 0 (not NiTriShapeData): no
        // floats, no slice, and the good sibling keeps childIndex 0
        // (upstream returns before registration, :282-284).
        // root(0) -&gt; [geomBad(1)-&gt;0, geomGood(2)-&gt;data(3) at +100]
        NifFile file = file(
            node("NiNode", 0, 1, 2),
            geomAt(0, 0f),
            geomAt(3, 100f),
            triData());
        CollisionMesh mesh = CollisionMesh.build("xdoor.nif", file);
        assertArrayEquals(TRI100, mesh.tris, EPS);
        assertEquals(1, mesh.geometries.length);
        assertSlice(mesh.geometries[0], 2, true, false, 0, 0, 9);
    }

    // ---- load-pose and name retention for per-step child re-pose ----

    @Test
    void sliceRetainsGeometryNameAndLoadPose() {
        // root(0) -> geom(1, "DoorGeom", +100) -> data(2). The load
        // pose is the walk world matrix that baked the verts, in
        // Matrix4.val layout (translation at 12..14).
        NiTriBasedGeom geom = geomAt(2, 100f);
        geom.name = "DoorGeom";
        NifFile file = file(node("NiNode", 0, 1), geom, triData());
        CollisionMesh mesh = CollisionMesh.build("xdoor.nif", file);
        assertEquals(1, mesh.geometries.length);
        CollisionMesh.GeometrySlice slice = mesh.geometries[0];
        assertEquals("DoorGeom", slice.name);
        assertArrayEquals(TRI100, mesh.tris, EPS);
        assertEquals(16, slice.loadPose.length);
        assertEquals(100f, slice.loadPose[12], EPS);
        assertEquals(0f, slice.loadPose[13], EPS);
        assertEquals(1f, slice.loadPose[0], EPS);
    }

    @Test
    void sliceLoadPoseFoldsAncestorTransform() {
        // root(0) -> parent(1, +100) -> geom(2) -> data(3)
        NiNode parent = node("NiNode", 0, 2);
        parent.transform.translation.set(100f, 0f, 0f);
        NifFile file = file(node("NiNode", 0, 1), parent, geomAt(3, 0f), triData());
        CollisionMesh mesh = CollisionMesh.build(null, file);
        assertArrayEquals(TRI100, mesh.tris, EPS);
        assertEquals(100f, mesh.geometries[0].loadPose[12], EPS);
    }

    private static SceneNode namedChild(SceneNode root, String name) {
        SceneNode child = new SceneNode();
        child.name = name;
        root.addChild(child);
        return child;
    }

    @Test
    void resolveAnimatedNodesMatchesUniqueNamesOnly() {
        // SceneNode names are the record names (NifSceneBuilder
        // buildAv), preserved by cloneTree. Only a name carried by
        // exactly one subtree node resolves; duplicates, missing
        // names, avoid slices, and non-animated slices fail open.
        SceneNode root = new SceneNode();
        root.name = "root";
        namedChild(root, "Door");
        namedChild(root, "Door");
        SceneNode hatch = namedChild(root, "Hatch");
        CollisionMesh.GeometrySlice[] slices = {
            new CollisionMesh.GeometrySlice(7, true, false, 0, 0, 9, "Door", null),
            new CollisionMesh.GeometrySlice(8, true, false, 1, 9, 9, "Hatch", null),
            new CollisionMesh.GeometrySlice(9, true, false, 2, 18, 9, "Missing", null),
            new CollisionMesh.GeometrySlice(10, true, true, 0, 0, 9, "Hatch", null),
            new CollisionMesh.GeometrySlice(11, false, false, 3, 27, 9, "Hatch", null),
        };
        Map<Integer, SceneNode> got = CollisionMesh.resolveAnimatedNodes(root, slices);
        assertEquals(1, got.size());
        assertSame(hatch, got.get(8));
        assertNull(got.get(7));
        assertNull(got.get(9));
        assertNull(CollisionMesh.resolveAnimatedNodes(null, slices));
        assertNull(CollisionMesh.resolveAnimatedNodes(root, null));
        assertNull(CollisionMesh.resolveAnimatedNodes(root, new CollisionMesh.GeometrySlice[0]));
    }

    @Test
    void emptySingletonRetainsNoSlices() {
        assertEquals(0, CollisionMesh.EMPTY.geometries.length);
        assertFalse(CollisionMesh.EMPTY.hasAnimatedGeometry());
    }
}
