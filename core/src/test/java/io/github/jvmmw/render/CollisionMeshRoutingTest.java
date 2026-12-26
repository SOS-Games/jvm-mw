package io.github.jvmmw.render;

import io.github.jvmmw.nif.NiNode;
import io.github.jvmmw.nif.NiStringExtraData;
import io.github.jvmmw.nif.NiTriBasedGeom;
import io.github.jvmmw.nif.NiTriShapeData;
import io.github.jvmmw.nif.NifCollisionRouting;
import io.github.jvmmw.nif.NifCollisionRouting.VisualCollision;
import io.github.jvmmw.nif.NifFile;
import io.github.jvmmw.nif.NifRecord;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * W3 collider routing: NC/NCC/camera and AvoidNode decisions mirror
 * {@code components/nifbullet/bulletnifloader.cpp} @ f4bec41 —
 * root-extra NC scan (:167-177, uppercase third 'C' routes Camera,
 * else Default; empty RootCollisionNode overwrites to Camera,
 * :182-186), AvoidNode subtree to the avoid compound (:237-239,
 * :311-325), and a RootCollisionNode met while autogenerating
 * prunes only under Camera routing (:216-230). Application to
 * Bullet bodies (CameraOnly/VisualOnly groups,
 * {@code apps/openmw/mwphysics/physicssystem.cpp:423-433} @ f4bec41)
 * is downstream of the channels pinned here.
 *
 * <p>Hand arithmetic: fixture geometry is one triangle
 * (0,0,0) (10,0,0) (0,0,10) under identity transforms, so an
 * included bake is those nine floats verbatim ({@link #TRI}); the
 * +100 sibling bakes (100,0,0) (110,0,0) (100,0,10)
 * ({@link #TRI100}), the +200 sibling (200,0,0) (210,0,0)
 * (200,0,10) ({@link #TRI200}).
 */
class CollisionMeshRoutingTest {
    private static final float EPS = 1e-4f;
    private static final float[] TRI = {0f, 0f, 0f, 10f, 0f, 0f, 0f, 0f, 10f};
    private static final float[] TRI100 = {100f, 0f, 0f, 110f, 0f, 0f, 100f, 0f, 10f};
    private static final float[] TRI200 = {200f, 0f, 0f, 210f, 0f, 0f, 200f, 0f, 10f};

    private static NiNode node(String recordName, int flags, int... children) {
        NiNode node = new NiNode();
        node.recordName = recordName;
        node.flags = flags;
        for (int child : children) {
            node.children.add(child);
        }
        return node;
    }

    private static NiNode rcn(int... children) {
        NiNode node = node("RootCollisionNode", 0, children);
        node.rootCollision = true;
        return node;
    }

    private static NiNode avoid(int... children) {
        return node("AvoidNode", 0, children);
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

    /** root(0, extra=3) -&gt; geom(1) -&gt; data(2); strExtra(3, data). */
    private static NifFile rootExtraFile(String data) {
        NiNode root = node("NiNode", 0, 1);
        root.extra = 3;
        return file(root, geomAt(2, 0f), triData(), strExtra(data, -1));
    }

    // ---- NC / NCC root-extra routing ----

    @Test
    void nccRootExtraRoutesCameraAndKeepsTris() {
        // bulletnifloader.cpp:172-173 @ f4bec41 (testbulletnifloader.cpp:1001-1028).
        NifFile file = rootExtraFile("NCC__");
        assertEquals(VisualCollision.CAMERA, NifCollisionRouting.resolveVisualCollision(file));
        CollisionMesh mesh = CollisionMesh.build(file);
        assertEquals(VisualCollision.CAMERA, mesh.visualCollision);
        assertArrayEquals(TRI, mesh.tris, EPS);
        assertEquals(0, mesh.avoidTris.length);
        assertFalse(mesh.hasAvoid());
    }

    @Test
    void ncRootExtraRoutesDefaultAndDropsWorldTris() {
        // bulletnifloader.cpp:174-176 @ f4bec41: NC (no uppercase C)
        // is Default; the built shape registers VisualOnly upstream,
        // inert under every standard mask, so no normal tris remain.
        NifFile file = rootExtraFile("NC___");
        assertEquals(VisualCollision.DEFAULT, NifCollisionRouting.resolveVisualCollision(file));
        assertSame(CollisionMesh.EMPTY, CollisionMesh.build(file));
    }

    @Test
    void bareNcIsDefaultAndBareNccIsCamera() {
        // Length > 2 gate (:172): "NC" alone cannot be Camera;
        // "NCC" (exactly 3) can.
        assertEquals(VisualCollision.DEFAULT,
            NifCollisionRouting.resolveVisualCollision(rootExtraFile("NC")));
        assertSame(CollisionMesh.EMPTY, CollisionMesh.build(rootExtraFile("NC")));
        NifFile ncc = rootExtraFile("NCC");
        assertEquals(VisualCollision.CAMERA, NifCollisionRouting.resolveVisualCollision(ncc));
        assertArrayEquals(TRI, CollisionMesh.build(ncc).tris, EPS);
    }

    @Test
    void thirdCharMustBeUppercaseC() {
        // Prefix "NC" is case-insensitive but the third 'C' is not
        // (comment :169): "ncc__" is Default, "NcC__" is Camera.
        assertEquals(VisualCollision.DEFAULT,
            NifCollisionRouting.resolveVisualCollision(rootExtraFile("ncc__")));
        assertSame(CollisionMesh.EMPTY, CollisionMesh.build(rootExtraFile("ncc__")));
        assertEquals(VisualCollision.CAMERA,
            NifCollisionRouting.resolveVisualCollision(rootExtraFile("NcC__")));
    }

    @Test
    void lastNcExtraInChainWins() {
        // Extras scan in chain order and overwrite (:156-179):
        // NC then NCC ends Camera; NCC then NC ends Default.
        NiNode rootA = node("NiNode", 0, 1);
        rootA.extra = 3;
        NifFile ncThenNcc = file(rootA, geomAt(2, 0f), triData(),
            strExtra("NC___", 4), strExtra("NCC__", -1));
        assertEquals(VisualCollision.CAMERA, NifCollisionRouting.resolveVisualCollision(ncThenNcc));

        NiNode rootB = node("NiNode", 0, 1);
        rootB.extra = 3;
        NifFile nccThenNc = file(rootB, geomAt(2, 0f), triData(),
            strExtra("NCC__", 4), strExtra("NC___", -1));
        assertEquals(VisualCollision.DEFAULT, NifCollisionRouting.resolveVisualCollision(nccThenNc));
    }

    @Test
    void nonRootNcExtraIsIgnored() {
        // Only root extras route (handleRoot :156-179); an NC string
        // on the geometry itself does nothing
        // (testbulletnifloader.cpp:1119-1144 @ f4bec41).
        NiTriBasedGeom geom = geomAt(2, 0f);
        geom.extra = 3;
        NifFile file = file(node("NiNode", 0, 1), geom, triData(), strExtra("NC___", -1));
        assertEquals(VisualCollision.NONE, NifCollisionRouting.resolveVisualCollision(file));
        assertArrayEquals(TRI, CollisionMesh.build(file).tris, EPS);
    }

    // ---- RootCollisionNode routing ----

    @Test
    void emptyRootCollisionNodeRoutesCamera() {
        // bulletnifloader.cpp:182-186 @ f4bec41: empty root
        // collision node -> autogenerated visible geometry as Camera
        // (testbulletnifloader.cpp:1146-1180).
        // root(0) -> [geom(1)->data(3), empty rcn(2)]
        NifFile file = file(
            node("NiNode", 0, 1, 2),
            geomAt(3, 0f),
            rcn(),
            triData());
        assertEquals(VisualCollision.CAMERA, NifCollisionRouting.resolveVisualCollision(file));
        CollisionMesh mesh = CollisionMesh.build(file);
        assertEquals(VisualCollision.CAMERA, mesh.visualCollision);
        assertArrayEquals(TRI, mesh.tris, EPS);
    }

    @Test
    void emptyRootCollisionNodeOverwritesNcDefault() {
        // The empty-collision-node check runs after the extras scan
        // (:182-186 after :156-179), so Camera overwrites NC's
        // Default even on the same root.
        // root(0, extra=4) -> [geom(1)->data(3), empty rcn(2)]; str(4)
        NiNode root = node("NiNode", 0, 1, 2);
        root.extra = 4;
        NifFile file = file(root, geomAt(3, 0f), rcn(), triData(), strExtra("NC___", -1));
        assertEquals(VisualCollision.CAMERA, NifCollisionRouting.resolveVisualCollision(file));
        assertArrayEquals(TRI, CollisionMesh.build(file).tris, EPS);
    }

    @Test
    void nonEmptyRootCollisionNodeScopesTrisWithoutExtra() {
        // Non-empty root collision node: only its subtree collides
        // (:153, :231-234), routing stays None without NC extras.
        // root(0) -> [geomOutside(1)->data(3), rcn(2)->geomInside(4)->data(5)]
        NifFile file = file(
            node("NiNode", 0, 1, 2),
            geomAt(3, 0f),
            rcn(4),
            triData(),
            geomAt(5, 100f),
            triData());
        assertEquals(VisualCollision.NONE, NifCollisionRouting.resolveVisualCollision(file));
        CollisionMesh mesh = CollisionMesh.build(file);
        assertEquals(VisualCollision.NONE, mesh.visualCollision);
        assertArrayEquals(TRI100, mesh.tris, EPS);
    }

    @Test
    void nestedRootCollisionInAutogenPlainFileIsWalked() {
        // bulletnifloader.cpp:216-230 @ f4bec41: met while
        // autogenerating without Camera routing, a deeper
        // RootCollisionNode is treated as a plain node.
        // root(0) -> wrapper(1) -> [rcn(2)->geomA(4)->data(6), geomB(3)->data(5)]
        NifFile file = file(
            node("NiNode", 0, 1),
            node("NiNode", 0, 2, 3),
            rcn(4),
            geomAt(5, 0f),
            geomAt(6, 100f),
            triData(),
            triData());
        assertEquals(VisualCollision.NONE, NifCollisionRouting.resolveVisualCollision(file));
        // Walk order: geomA (+100) inside the nested node, then geomB.
        float[] both = {100f, 0f, 0f, 110f, 0f, 0f, 100f, 0f, 10f,
            0f, 0f, 0f, 10f, 0f, 0f, 0f, 0f, 10f};
        assertArrayEquals(both, CollisionMesh.build(file).tris, EPS);
    }

    @Test
    void nestedRootCollisionInAutogenCameraFileIsPruned() {
        // Same shape with an NCC root extra: Camera routing makes
        // the autogenerated RootCollisionNode return early (:224-225).
        // root(0, extra=7) -> wrapper(1) -> [rcn(2)->geomA(4)->data(6), geomB(3)->data(5)]
        NiNode root = node("NiNode", 0, 1);
        root.extra = 7;
        NifFile file = file(root,
            node("NiNode", 0, 2, 3),
            rcn(4),
            geomAt(5, 0f),
            geomAt(6, 100f),
            triData(),
            triData(),
            strExtra("NCC__", -1));
        assertEquals(VisualCollision.CAMERA, NifCollisionRouting.resolveVisualCollision(file));
        assertArrayEquals(TRI, CollisionMesh.build(file).tris, EPS);
    }

    @Test
    void resolveFailsOpenToNone() {
        assertEquals(VisualCollision.NONE, NifCollisionRouting.resolveVisualCollision(null));
        assertEquals(VisualCollision.NONE, NifCollisionRouting.resolveVisualCollision(new NifFile()));
    }

    // ---- AvoidNode routing ----

    @Test
    void avoidNodeSubtreeRoutesToAvoidTris() {
        // bulletnifloader.cpp:237-239,311-325 @ f4bec41: AvoidNode
        // geometry goes to the avoid compound, never the normal one
        // (testbulletnifloader.cpp:938-962). Avoid-only meshes are
        // not the EMPTY singleton but still read empty for bodies.
        // root(0) -> avoid(1) -> geom(2) -> data(3)
        NifFile file = file(
            node("NiNode", 0, 1),
            avoid(2),
            geomAt(3, 0f),
            triData());
        CollisionMesh mesh = CollisionMesh.build(file);
        assertNotSame(CollisionMesh.EMPTY, mesh);
        assertTrue(mesh.isEmpty());
        assertEquals(0, mesh.tris.length);
        assertArrayEquals(TRI, mesh.avoidTris, EPS);
        assertTrue(mesh.hasAvoid());
        assertEquals(VisualCollision.NONE, mesh.visualCollision);
    }

    @Test
    void avoidAndNormalSiblingsStayInSeparateChannels() {
        // root(0) -> [avoid(1)->geomA(2)->data(5) at +100, geomB(3)->data(4)]
        NifFile file = file(
            node("NiNode", 0, 1, 3),
            avoid(2),
            geomAt(5, 100f),
            geomAt(4, 0f),
            triData(),
            triData());
        CollisionMesh mesh = CollisionMesh.build(file);
        assertArrayEquals(TRI, mesh.tris, EPS);
        assertArrayEquals(TRI100, mesh.avoidTris, EPS);
    }

    @Test
    void avoidMarkSticksThroughPlainNodes() {
        // mAvoid copies down with the args (:238-239 mutates only
        // the local copy): a plain node inside AvoidNode stays avoid.
        // root(0) -> avoid(1) -> plain(2) -> geom(3) -> data(4)
        NifFile file = file(
            node("NiNode", 0, 1),
            avoid(2),
            node("NiNode", 0, 3),
            geomAt(4, 0f),
            triData());
        CollisionMesh mesh = CollisionMesh.build(file);
        assertEquals(0, mesh.tris.length);
        assertArrayEquals(TRI, mesh.avoidTris, EPS);
    }

    @Test
    void inactiveCollisionSwitchPrunesAvoidToo() {
        // The switch gate (:195) runs before the avoid mark (:238):
        // an inactive switch contributes neither channel.
        // root(0) -> switch(1, inactive) -> avoid(2) -> geom(3) -> data(4)
        NifFile file = file(
            node("NiNode", 0, 1),
            node("NiCollisionSwitch", 0x0000, 2),
            avoid(3),
            geomAt(4, 0f),
            triData());
        CollisionMesh mesh = CollisionMesh.build(file);
        assertSame(CollisionMesh.EMPTY, mesh);
        assertEquals(0, mesh.avoidTris.length);
        assertEquals(VisualCollision.NONE, mesh.visualCollision);
    }

    @Test
    void avoidInsideRootCollisionNodeSplitsChannels() {
        // Both sticky marks compose: inside the collision node the
        // plain geometry is normal, the AvoidNode child's is avoid.
        // root(0) -> rcn(1) -> [geomIn(2)->data(4) at +100,
        //                       avoid(3)->geomAvoid(5)->data(6) at +200]
        NifFile file = file(
            node("NiNode", 0, 1),
            rcn(2, 3),
            geomAt(4, 100f),
            avoid(5),
            triData(),
            geomAt(6, 200f),
            triData());
        CollisionMesh mesh = CollisionMesh.build(file);
        assertArrayEquals(TRI100, mesh.tris, EPS);
        assertArrayEquals(TRI200, mesh.avoidTris, EPS);
        assertEquals(VisualCollision.NONE, mesh.visualCollision);
    }

    @Test
    void nccWithAvoidKeepsChannelsSeparate() {
        // Camera routing changes the normal channel's body group
        // only; the avoid subtree still splits off.
        // root(0, extra=6) -> [geom(1)->data(3), avoid(2)->geomA(4)->data(5) at +100]; str(6)
        NiNode root = node("NiNode", 0, 1, 2);
        root.extra = 6;
        NifFile file = file(root,
            geomAt(3, 0f),
            avoid(4),
            triData(),
            geomAt(5, 100f),
            triData(),
            strExtra("NCC__", -1));
        CollisionMesh mesh = CollisionMesh.build(file);
        assertEquals(VisualCollision.CAMERA, mesh.visualCollision);
        assertArrayEquals(TRI, mesh.tris, EPS);
        assertArrayEquals(TRI100, mesh.avoidTris, EPS);
    }

    @Test
    void nodePredicatesAreExactRecordNames() {
        // isAvoidNode: exact record type (RC_AvoidNode), null-safe.
        assertTrue(NifCollisionRouting.isAvoidNode(avoid()));
        assertFalse(NifCollisionRouting.isAvoidNode(node("NiNode", 0)));
        assertFalse(NifCollisionRouting.isAvoidNode(node("avoidnode", 0)));
        assertFalse(NifCollisionRouting.isAvoidNode(null));
        // isRootCollisionNode: parser flag or exact record name.
        assertTrue(NifCollisionRouting.isRootCollisionNode(rcn()));
        assertTrue(NifCollisionRouting.isRootCollisionNode(node("RootCollisionNode", 0)));
        assertFalse(NifCollisionRouting.isRootCollisionNode(node("NiNode", 0)));
        assertFalse(NifCollisionRouting.isRootCollisionNode(null));
    }
}

