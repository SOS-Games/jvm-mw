package io.github.jvmmw.render;

import io.github.jvmmw.nif.NiNode;
import io.github.jvmmw.nif.NiTriBasedGeom;
import io.github.jvmmw.nif.NiTriShapeData;
import io.github.jvmmw.nif.NifFile;
import io.github.jvmmw.nif.NifRecord;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * W1 NIF colliders: an inactive NiCollisionSwitch subtree must
 * contribute no static triangles, mirroring
 * {@code components/nifbullet/bulletnifloader.cpp:195} @ f4bec41
 * (inactive returns before descending; active flag is
 * {@code Flag_ActiveCollision} 0x0020, {@code components/nif/node.hpp:80,101}
 * @ f4bec41). Rendering is untouched — upstream only masks
 * intersections for the inactive switch
 * ({@code components/nifosg/nifloader.cpp:779-784} @ f4bec41).
 *
 * <p>Hand arithmetic: fixture geometry is one triangle
 * (0,0,0) (10,0,0) (0,0,10) under identity transforms (parsed
 * defaults: identity rotation, zero translation, scale 1), so an
 * included bake is those nine floats verbatim. The sibling case
 * translates its geometry by (100,0,0): (0+100,0,0) (10+100,0,0)
 * (0+100,0,10) = (100,0,0) (110,0,0) (100,0,10). No RootCollisionNode
 * fixture, so {@code CollisionMesh.build} autogenerates from visible
 * geometry, which is the path the switch gate sat missing on.
 */
class CollisionMeshCollisionSwitchTest {
    private static final float EPS = 1e-4f;
    private static final float[] TRI = {0f, 0f, 0f, 10f, 0f, 0f, 0f, 0f, 10f};

    private static NiNode node(String recordName, int flags, int... children) {
        NiNode node = new NiNode();
        node.recordName = recordName;
        node.flags = flags;
        for (int child : children) {
            node.children.add(child);
        }
        return node;
    }

    private static NiTriBasedGeom geom(int data) {
        NiTriBasedGeom geom = new NiTriBasedGeom();
        geom.recordName = "NiTriShape";
        geom.data = data;
        return geom;
    }

    private static NiTriShapeData triData() {
        NiTriShapeData data = new NiTriShapeData();
        data.vertices = new float[] {0f, 0f, 0f, 10f, 0f, 0f, 0f, 0f, 10f};
        data.triangles = new short[] {0, 1, 2};
        return data;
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

    /** root(0) -&gt; wrapper(1, flags) -&gt; geom(2) -&gt; data(3). */
    private static NifFile wrapped(String wrapperType, int wrapperFlags) {
        return file(
            node("NiNode", 0, 1),
            node(wrapperType, wrapperFlags, 2),
            geom(3),
            triData());
    }

    @Test
    void inactiveCollisionSwitchContributesNoTriangles() {
        CollisionMesh mesh = CollisionMesh.build(wrapped("NiCollisionSwitch", 0x0000));
        assertSame(CollisionMesh.EMPTY, mesh);
        assertEquals(0, mesh.tris.length);
    }

    @Test
    void hiddenFlagAloneDoesNotActivateCollisionSwitch() {
        // 0x0001 = Flag_Hidden (node.hpp:77); 0x0001 &amp; 0x0020 == 0.
        CollisionMesh mesh = CollisionMesh.build(wrapped("NiCollisionSwitch", 0x0001));
        assertSame(CollisionMesh.EMPTY, mesh);
    }

    @Test
    void activeCollisionSwitchContributesTriangles() {
        CollisionMesh mesh = CollisionMesh.build(wrapped("NiCollisionSwitch", 0x0020));
        assertArrayEquals(TRI, mesh.tris, EPS);
    }

    @Test
    void plainNodeWithZeroFlagsStillContributes() {
        // The gate is record-type specific: a plain NiNode never
        // carries the active bit requirement upstream.
        CollisionMesh mesh = CollisionMesh.build(wrapped("NiNode", 0x0000));
        assertArrayEquals(TRI, mesh.tris, EPS);
    }

    @Test
    void inactiveSwitchDoesNotMaskSiblingGeometry() {
        NiTriBasedGeom sibling = geom(5);
        sibling.transform.translation.set(100f, 0f, 0f);
        // root(0) -&gt; [switch(1,inactive)-&gt;geom(2)-&gt;data(3), geom(4)-&gt;data(5)]
        NifFile file = file(
            node("NiNode", 0, 1, 4),
            node("NiCollisionSwitch", 0x0000, 2),
            geom(3),
            triData(),
            sibling,
            triData());
        CollisionMesh mesh = CollisionMesh.build(file);
        // Sibling only, translated +100 on x (header arithmetic).
        assertArrayEquals(
            new float[] {100f, 0f, 0f, 110f, 0f, 0f, 100f, 0f, 10f}, mesh.tris, EPS);
    }
}
