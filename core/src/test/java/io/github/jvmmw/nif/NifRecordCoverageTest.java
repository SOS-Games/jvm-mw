package io.github.jvmmw.nif;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The eight 4.0.0.2 record types upstream registers in
 * components/nif/niffile.cpp (factory lines 98, 111, 115, 201-202,
 * 288-289, 292 @ f4bec41) that the local dispatch previously lacked:
 * NiCamera, NiFlipController, NiLightColorController, NiPalette,
 * NiPixelData, NiLines, NiLinesData, NiSkinPartition. Unknown types
 * throw upstream (niffile.cpp:691-694) and locally
 * (NifFile.create default); there is no skip path at VER_MW because
 * record sizes exist only at >= 20.2.0.5 (niffile.cpp:579).
 *
 * <p>Streams are VER_MW, so bools are int32 (NifStream.getBool) and
 * fields gated >= 10.1.0.0 / >= 10.4.x are absent. A trailing NiNode
 * in each stream proves byte alignment.
 */
class NifRecordCoverageTest {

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

    private static void boolWord(ByteBuffer buf, boolean value) {
        buf.putInt(value ? 1 : 0);
    }

    private static void avObjectBody(ByteBuffer buf, String name) {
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
    }

    private static void timeControllerBody(ByteBuffer buf, int next) {
        buf.putInt(next);
        buf.putShort((short) 0x18); // flags
        buf.putFloat(1.5f); // frequency
        buf.putFloat(0.25f); // phase
        buf.putFloat(0.5f); // timeStart
        buf.putFloat(9.5f); // timeStop
        buf.putInt(0); // target
    }

    private static ByteBuffer startStream(int records) {
        ByteBuffer buf = ByteBuffer.allocate(16384).order(ByteOrder.LITTLE_ENDIAN);
        buf.put("NetImmerse File Format\n".getBytes(StandardCharsets.ISO_8859_1));
        buf.putInt(NifStream.VER_MW);
        buf.putInt(records);
        return buf;
    }

    private static void trailingNode(ByteBuffer buf, String name) {
        sizedString(buf, "NiNode");
        avObjectBody(buf, name);
        indexList(buf); // children
        indexList(buf); // effects
    }

    private static NifFile finish(ByteBuffer buf) {
        buf.putInt(1); // roots
        buf.putInt(0);
        buf.flip();
        byte[] data = new byte[buf.remaining()];
        buf.get(data);
        return NifFile.parse(data, "coverage-test.nif");
    }

    @Test
    void parseCameraRetainsFrustumAndStaysAligned() {
        // node.cpp:395-418 @ f4bec41.
        ByteBuffer buf = startStream(2);
        sizedString(buf, "NiCamera");
        avObjectBody(buf, "cam");
        buf.putFloat(-0.5f).putFloat(0.5f).putFloat(1.5f).putFloat(-1.5f);
        buf.putFloat(0.1f).putFloat(1000f); // near, far
        buf.putFloat(0f).putFloat(1f).putFloat(1f).putFloat(0f); // viewport
        buf.putFloat(2.5f); // lodAdjust
        buf.putInt(7); // scene
        buf.putInt(999); // unused word
        trailingNode(buf, "after-cam");

        NifFile parsed = finish(buf);
        NifFile.NiCamera cam = (NifFile.NiCamera) parsed.records.get(0);
        assertEquals("NiCamera", cam.recordName);
        assertEquals("cam", cam.name);
        assertEquals(-0.5f, cam.left, 1e-6f);
        assertEquals(0.5f, cam.right, 1e-6f);
        assertEquals(1.5f, cam.top, 1e-6f);
        assertEquals(-1.5f, cam.bottom, 1e-6f);
        assertEquals(0.1f, cam.nearDist, 1e-6f);
        assertEquals(1000f, cam.farDist, 1e-6f);
        assertEquals(0f, cam.vLeft, 1e-6f);
        assertEquals(1f, cam.vRight, 1e-6f);
        assertEquals(1f, cam.vTop, 1e-6f);
        assertEquals(0f, cam.vBottom, 1e-6f);
        assertEquals(2.5f, cam.lodAdjust, 1e-6f);
        assertEquals(7, cam.scene);
        assertEquals("after-cam", ((NiAvObject) parsed.records.get(1)).name);
    }

    @Test
    void parseFlipAndLightColorControllersStayAligned() {
        // controller.cpp:446-457 (flip) and :234-245 (light color).
        ByteBuffer buf = startStream(3);
        sizedString(buf, "NiFlipController");
        timeControllerBody(buf, 31);
        buf.putInt(3); // texSlot
        buf.putFloat(1.25f); // flip start (inherited mTimeStart slot)
        buf.putFloat(0.5f); // delta
        indexList(buf, 10, 11); // sources
        sizedString(buf, "NiLightColorController");
        timeControllerBody(buf, 32);
        buf.putInt(42); // data link (NiPosData record index)
        trailingNode(buf, "after-ctrl");

        NifFile parsed = finish(buf);
        NifFile.FlipControllerStub flip = (NifFile.FlipControllerStub) parsed.records.get(0);
        assertEquals("NiFlipController", flip.recordName);
        assertEquals(3, flip.texSlot);
        assertEquals(1.25f, flip.flipStart, 1e-6f);
        assertEquals(0.5f, flip.delta, 1e-6f);
        assertEquals(java.util.List.of(10, 11), flip.sources);

        NifFile.ControllerStub light = (NifFile.ControllerStub) parsed.records.get(1);
        assertEquals("NiLightColorController", light.kind);
        assertEquals("after-ctrl", ((NiAvObject) parsed.records.get(2)).name);
    }

    @Test
    void parsePaletteAppliesAlphaMaskAndCapsAt256() {
        // data.cpp:555-567 @ f4bec41.
        ByteBuffer buf = startStream(2);
        sizedString(buf, "NiPalette");
        buf.put((byte) 1); // useAlpha (uint8)
        buf.putInt(2);
        buf.putInt(0x11223344).putInt(0x7F000001);
        trailingNode(buf, "after-pal1");

        NifFile parsed = finish(buf);
        NifFile.PaletteData pal = (NifFile.PaletteData) parsed.records.get(0);
        assertTrue(pal.useAlpha);
        assertEquals(2, pal.numEntries);
        assertArrayEquals(new int[] {0x11223344, 0x7F000001}, pal.colors);
        assertEquals("after-pal1", ((NiAvObject) parsed.records.get(1)).name);

        ByteBuffer big = startStream(2);
        sizedString(big, "NiPalette");
        big.put((byte) 0); // no alpha: opaque mask OR-ed in
        big.putInt(257);
        for (int i = 0; i < 257; i++) {
            big.putInt(0x100 + i);
        }
        trailingNode(big, "after-pal2");

        NifFile parsedBig = finish(big);
        NifFile.PaletteData palBig = (NifFile.PaletteData) parsedBig.records.get(0);
        assertFalse(palBig.useAlpha);
        assertEquals(257, palBig.numEntries);
        assertEquals(256, palBig.colors.length);
        assertEquals(0xFF000100, palBig.colors[0]);
        assertEquals(0xFF0001FF, palBig.colors[255]);
        assertEquals("after-pal2", ((NiAvObject) parsedBig.records.get(1)).name);
    }

    @Test
    void parsePixelDataRetainsHeaderAndBytes() {
        // data.cpp:254-264, 287-305 @ f4bec41.
        ByteBuffer buf = startStream(2);
        sizedString(buf, "NiPixelData");
        buf.putInt(5); // format BGRA
        buf.putInt(0xF800).putInt(0x07E0).putInt(0x001F).putInt(0xFFFF0000); // color masks
        buf.putInt(32); // bitsPerPixel
        buf.putInt(11).putInt(22); // compare bits
        buf.putInt(9); // palette link
        buf.putInt(2); // mipmap count
        buf.putInt(4); // bytesPerPixel
        buf.putInt(4).putInt(4).putInt(0); // mipmap 0
        buf.putInt(2).putInt(2).putInt(16); // mipmap 1
        buf.putInt(6); // numPixels (numFaces defaults to 1)
        buf.put((byte) 10).put((byte) 20).put((byte) 30)
            .put((byte) 40).put((byte) 50).put((byte) 60);
        trailingNode(buf, "after-pix");

        NifFile parsed = finish(buf);
        NifFile.PixelData pix = (NifFile.PixelData) parsed.records.get(0);
        assertEquals("NiPixelData", pix.recordName);
        assertEquals(5, pix.format);
        assertArrayEquals(new int[] {0xF800, 0x07E0, 0x001F, 0xFFFF0000}, pix.colorMasks);
        assertEquals(32, pix.bitsPerPixel);
        assertArrayEquals(new int[] {11, 22}, pix.compareBits);
        assertEquals(9, pix.palette);
        assertEquals(4, pix.bytesPerPixel);
        assertEquals(2, pix.mipmaps.size());
        assertEquals(4, pix.mipmaps.get(0).width);
        assertEquals(0, pix.mipmaps.get(0).offset);
        assertEquals(2, pix.mipmaps.get(1).height);
        assertEquals(16, pix.mipmaps.get(1).offset);
        assertArrayEquals(new byte[] {10, 20, 30, 40, 50, 60}, pix.data);
        assertEquals("after-pix", ((NiAvObject) parsed.records.get(1)).name);
    }

    @Test
    void parseLinesAndLinesDataStayAligned() {
        // node.hpp:189-192 (NiLines geom); data.cpp:87-167 prefix and
        // :204-231 (NiLinesData flags) @ f4bec41.
        ByteBuffer buf = startStream(3);
        sizedString(buf, "NiLines");
        avObjectBody(buf, "lines");
        buf.putInt(1); // data
        buf.putInt(-1); // skin
        sizedString(buf, "NiLinesData");
        buf.putShort((short) 3); // numVertices
        boolWord(buf, true); // vertices
        buf.putFloat(1f).putFloat(2f).putFloat(3f).putFloat(4f).putFloat(5f)
            .putFloat(6f).putFloat(7f).putFloat(8f).putFloat(9f);
        boolWord(buf, false); // normals
        buf.position(buf.position() + 16); // bounding sphere
        boolWord(buf, false); // colors
        buf.putShort((short) 0); // dataFlags
        boolWord(buf, false); // has UVs
        buf.put((byte) 1).put((byte) 0).put((byte) 1); // connectivity flags
        trailingNode(buf, "after-lines");

        NifFile parsed = finish(buf);
        NiTriBasedGeom geom = (NiTriBasedGeom) parsed.records.get(0);
        assertEquals("NiLines", geom.recordName);
        assertTrue(geom.lines);
        assertEquals(1, geom.data);
        assertEquals(-1, geom.skin);

        NifFile.LinesData data = (NifFile.LinesData) parsed.records.get(1);
        assertEquals("NiLinesData", data.recordName);
        assertEquals(3, data.numVertices);
        assertArrayEquals(new float[] {1f, 2f, 3f, 4f, 5f, 6f, 7f, 8f, 9f}, data.vertices, 1e-6f);
        assertEquals(0, data.triangles.length);
        assertArrayEquals(new byte[] {1, 0, 1}, data.connectFlags);
        assertArrayEquals(new short[] {0, 1, 2, 0}, data.lines);
        assertEquals("after-lines", ((NiAvObject) parsed.records.get(2)).name);
    }

    @Test
    void parseSkinPartitionRetainsBothPartitionShapes() {
        // data.cpp:446-463, 465-522 @ f4bec41: stripped partition, then
        // triangle partition without bone indices.
        ByteBuffer buf = startStream(2);
        sizedString(buf, "NiSkinPartition");
        buf.putInt(2); // numPartitions
        // Partition 1: 2 verts, 0 tris, 1 bone, 1 strip, 2 bones/vert.
        buf.putShort((short) 2).putShort((short) 0).putShort((short) 1)
            .putShort((short) 1).putShort((short) 2);
        buf.putShort((short) 5); // bones
        buf.putShort((short) 7).putShort((short) 9); // vertexMap
        buf.putFloat(0.25f).putFloat(0.75f).putFloat(1f).putFloat(0.5f); // weights
        buf.putShort((short) 3); // strip length
        buf.putShort((short) 7).putShort((short) 9).putShort((short) 7); // strip
        buf.put((byte) 1); // bone indices present
        buf.put((byte) 1).put((byte) 0).put((byte) 0).put((byte) 1);
        // Partition 2: 1 vert, 1 tri, 0 bones, 0 strips, 1 bone/vert.
        buf.putShort((short) 1).putShort((short) 1).putShort((short) 0)
            .putShort((short) 0).putShort((short) 1);
        buf.putShort((short) 3); // vertexMap
        buf.putFloat(1f); // weights
        buf.putShort((short) 3).putShort((short) 3).putShort((short) 3); // triangles
        buf.put((byte) 0); // no bone indices
        trailingNode(buf, "after-part");

        NifFile parsed = finish(buf);
        NifFile.SkinPartitionData data = (NifFile.SkinPartitionData) parsed.records.get(0);
        assertEquals("NiSkinPartition", data.recordName);
        assertEquals(2, data.partitions.size());

        NifFile.SkinPartitionData.Partition first = data.partitions.get(0);
        assertEquals(2, first.numVertices);
        assertEquals(0, first.numTriangles);
        assertEquals(1, first.numBones);
        assertEquals(1, first.numStrips);
        assertEquals(2, first.bonesPerVertex);
        assertArrayEquals(new short[] {5}, first.bones);
        assertArrayEquals(new short[] {7, 9}, first.vertexMap);
        assertArrayEquals(new float[] {0.25f, 0.75f, 1f, 0.5f}, first.weights, 1e-6f);
        assertEquals(1, first.strips.size());
        assertArrayEquals(new short[] {7, 9, 7}, first.strips.get(0));
        assertEquals(0, first.triangles.length);
        assertArrayEquals(new byte[] {1, 0, 0, 1}, first.boneIndices);

        NifFile.SkinPartitionData.Partition second = data.partitions.get(1);
        assertEquals(1, second.numVertices);
        assertEquals(1, second.numTriangles);
        assertEquals(0, second.numBones);
        assertEquals(0, second.numStrips);
        assertEquals(1, second.bonesPerVertex);
        assertArrayEquals(new short[0], second.bones);
        assertArrayEquals(new short[] {3}, second.vertexMap);
        assertArrayEquals(new float[] {1f}, second.weights, 1e-6f);
        assertEquals(0, second.strips.size());
        assertArrayEquals(new short[] {3, 3, 3}, second.triangles);
        assertEquals(0, second.boneIndices.length);

        assertEquals("after-part", ((NiAvObject) parsed.records.get(1)).name);
    }

    @Test
    void unknownRecordTypeStillThrows() {
        // No skip path exists to make safe: VER_MW records carry no
        // size (upstream hasRecordSizes gated >= 20.2.0.5,
        // niffile.cpp:579 @ f4bec41), so unknown types fail the load.
        ByteBuffer buf = startStream(1);
        sizedString(buf, "NiBogusBlock");
        buf.flip();
        byte[] data = new byte[buf.remaining()];
        buf.get(data);

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
            () -> NifFile.parse(data, "bogus-test.nif"));
        assertEquals("Unknown record type NiBogusBlock", ex.getMessage());
    }
}
