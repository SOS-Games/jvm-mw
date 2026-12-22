package io.github.jvmmw.render;

import io.github.jvmmw.nif.NiAvObject;
import io.github.jvmmw.nif.NiFltAnimationNode;
import io.github.jvmmw.nif.NiLODNode;
import io.github.jvmmw.nif.NiSwitchNode;
import io.github.jvmmw.nif.NiTriBasedGeom;
import io.github.jvmmw.nif.NiTriShapeData;
import io.github.jvmmw.nif.NifFile;
import io.github.jvmmw.nif.NifStream;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * NiSwitchNode / NiLODNode / NiFltAnimationNode parse and walk rows.
 *
 * <p>Upstream anchors @ f4bec41: components/nif/node.hpp:221-257 (field
 * layout); components/nif/node.cpp:427-463 (read order: NiNode body,
 * then u16 switch flags only at version >= 10.1.0.0, then u32 initial
 * index, then LOD center + ranges or the Flt duration);
 * components/nifosg/nifloader.cpp:535 (a switch shows only its initial
 * child via setSingleChildOn).
 *
 * <p>Stream layout follows TrapMeshBoundingBoxTest: header line,
 * VER_MW (0x04000002, nif/NifStream.java:23), record count, sized type
 * names, bodies, roots trailer. At VER_MW the switch-flags u16 is not
 * read (4.0.0.2 < 10.1.0.0) and the LOD branch reads center + ranges
 * (node.cpp:452-456 @ f4bec41), since 4.0.0.2 is not > 10.0.1.0.
 */
class NiSwitchNodeTest {

    private static void sizedString(ByteBuffer buf, String value) {
        byte[] raw = value.getBytes(StandardCharsets.ISO_8859_1);
        buf.putInt(raw.length);
        buf.put(raw);
    }

    private static void indexList(ByteBuffer buf, int... indices) {
        buf.putInt(indices.length);
        for (int index : indices) {
            buf.putInt(index);
        }
    }

    /** NiAVObject body shared by every node record (no bounding volume). */
    private static void avObject(ByteBuffer buf, String name, int... children) {
        sizedString(buf, name);
        buf.putInt(-1); // extra
        buf.putInt(-1); // controller
        buf.putShort((short) 0); // flags (u16)
        buf.putFloat(0f).putFloat(0f).putFloat(0f); // translation
        for (int i = 0; i < 9; i++) {
            buf.putFloat(i % 4 == 0 ? 1f : 0f); // rotation
        }
        buf.putFloat(1f); // scale
        buf.putFloat(0f).putFloat(0f).putFloat(0f); // velocity
        indexList(buf); // properties
        buf.putInt(0); // has bounding volume (i32 bool at VER_MW)
        indexList(buf, children);
        indexList(buf); // effects
    }

    private static ByteBuffer startStream(int records) {
        ByteBuffer buf = ByteBuffer.allocate(4096).order(ByteOrder.LITTLE_ENDIAN);
        buf.put("NetImmerse File Format\n".getBytes(StandardCharsets.ISO_8859_1));
        buf.putInt(NifStream.VER_MW);
        buf.putInt(records);
        return buf;
    }

    private static NifFile finish(ByteBuffer buf) {
        buf.putInt(1); // roots
        buf.putInt(0);
        buf.flip();
        byte[] data = new byte[buf.remaining()];
        buf.get(data);
        return NifFile.parse(data, "switch-test.nif");
    }

    @Test
    void parseSwitchNodeReadsInitialIndexAndStaysAligned() {
        // node.cpp:427-434 @ f4bec41 at VER_MW: no u16 flags, one u32
        // initial index after the NiNode body. The records after it
        // only parse if exactly those 4 bytes are consumed.
        ByteBuffer buf = startStream(3);
        sizedString(buf, "NiSwitchNode");
        avObject(buf, "sw", 1, 2);
        buf.putInt(1); // initialIndex (node.cpp:433)
        sizedString(buf, "NiNode");
        avObject(buf, "off");
        sizedString(buf, "NiNode");
        avObject(buf, "on");
        NifFile parsed = finish(buf);

        assertEquals(3, parsed.records.size());
        NiSwitchNode sw = (NiSwitchNode) parsed.records.get(0);
        assertEquals(1, sw.initialIndex);
        assertEquals(List.of(1, 2), sw.children);
        assertEquals("off", ((NiAvObject) parsed.records.get(1)).name);
        assertEquals("on", ((NiAvObject) parsed.records.get(2)).name);
    }

    @Test
    void parseLodNodeReadsCenterAndRanges() {
        // node.cpp:442-456 @ f4bec41 at VER_MW: center 3f (452-454),
        // then count + {min,max} pairs (436-440 via readVectorOfRecords).
        ByteBuffer buf = startStream(2);
        sizedString(buf, "NiLODNode");
        avObject(buf, "lod", 1);
        buf.putInt(0); // initialIndex
        buf.putFloat(1f).putFloat(2f).putFloat(3f); // LOD center
        buf.putInt(2); // level count
        buf.putFloat(0f).putFloat(100f);
        buf.putFloat(100f).putFloat(500f);
        sizedString(buf, "NiNode");
        avObject(buf, "after");
        NifFile parsed = finish(buf);

        NiLODNode lod = (NiLODNode) parsed.records.get(0);
        assertArrayEquals(new float[] {1f, 2f, 3f}, lod.lodCenter, 1e-6f);
        assertEquals(2, lod.lodLevels.size());
        assertArrayEquals(new float[] {0f, 100f}, lod.lodLevels.get(0), 1e-6f);
        assertArrayEquals(new float[] {100f, 500f}, lod.lodLevels.get(1), 1e-6f);
        assertEquals("after", ((NiAvObject) parsed.records.get(1)).name);
    }

    @Test
    void parseFltAnimationNodeReadsDuration() {
        // node.cpp:458-463 @ f4bec41: one float after the switch fields.
        ByteBuffer buf = startStream(1);
        sizedString(buf, "NiFltAnimationNode");
        avObject(buf, "flt");
        buf.putInt(0); // initialIndex
        buf.putFloat(2.5f); // duration
        NifFile parsed = finish(buf);

        NiFltAnimationNode flt = (NiFltAnimationNode) parsed.records.get(0);
        assertEquals(2.5f, flt.duration, 1e-6f);
    }

    /** One right triangle (0,0,0) (10,0,0) (0,0,10) as shape data. */
    private static NiTriShapeData triData() {
        NiTriShapeData data = new NiTriShapeData();
        data.numVertices = 3;
        data.vertices = new float[] {0f, 0f, 0f, 10f, 0f, 0f, 0f, 0f, 10f};
        data.triangles = new short[] {0, 1, 2};
        return data;
    }

    private static NiTriBasedGeom triGeom(int dataIndex, float translateX) {
        NiTriBasedGeom geom = new NiTriBasedGeom();
        geom.data = dataIndex;
        geom.skin = -1;
        geom.transform.translation.set(translateX, 0f, 0f);
        return geom;
    }

    /**
     * Switch root (index 0) over two geoms: child 0 translated +1000x
     * over data 3, child 1 identity over data 4.
     */
    private static NifFile switchFile(int initialIndex) {
        NiSwitchNode root = new NiSwitchNode();
        root.initialIndex = initialIndex;
        root.children.add(1);
        root.children.add(2);
        NifFile file = new NifFile();
        file.records.add(root);
        file.records.add(triGeom(3, 1000f));
        file.records.add(triGeom(4, 0f));
        file.records.add(triData());
        file.records.add(triData());
        file.roots.add(0);
        return file;
    }

    @Test
    void collisionWalkKeepsOnlyInitialChild() {
        // nifloader.cpp:535 @ f4bec41: initialIndex 1 keeps child 1
        // (identity tri); the +1000 child contributes nothing.
        CollisionMesh mesh = CollisionMesh.build(switchFile(1));
        assertArrayEquals(new float[] {0f, 0f, 0f, 10f, 0f, 0f, 0f, 0f, 10f},
            mesh.tris, 1e-6f);

        // initialIndex 0 keeps the translated child instead:
        // (0,0,0)+1000x, (10,0,0)+1000x, (0,0,10)+1000x.
        CollisionMesh other = CollisionMesh.build(switchFile(0));
        assertArrayEquals(new float[] {1000f, 0f, 0f, 1010f, 0f, 0f, 1000f, 0f, 10f},
            other.tris, 1e-6f);
    }

    @Test
    void collisionWalkClampsOutOfRangeInitialIndex() {
        // Same clamp as the render walk: past-the-end index lands on
        // the last child; negative lands on the first.
        CollisionMesh last = CollisionMesh.build(switchFile(99));
        assertEquals(9, last.tris.length);
        assertEquals(0f, last.tris[0], 1e-6f);
        CollisionMesh first = CollisionMesh.build(switchFile(-1));
        assertEquals(9, first.tris.length);
        assertEquals(1000f, first.tris[0], 1e-6f);
        assertTrue(first.tris.length >= 9);
    }
}
