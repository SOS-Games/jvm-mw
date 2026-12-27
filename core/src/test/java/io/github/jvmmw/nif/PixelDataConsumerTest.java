package io.github.jvmmw.nif;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Embedded-texture consumer rows (batch BD): fixture NIF bytes ->
 * NiSourceTexture.pixelData link -> {@link PixelDataImage} decode,
 * following upstream handleInternalTexture (nifloader.cpp:1919-2051
 * @ f4bec41). The GL upload itself (NifSceneBuilder.embeddedTexture
 * -> GpuCache.textureImage) is GL-half and stays unpinned here, per
 * the ContainerMorphTest precedent; every invalid table must decode
 * to null so that half keeps the prior white-texture behavior.
 *
 * <p>Streams are VER_MW. A trailing NiNode in each stream proves the
 * records stayed byte-aligned.
 */
class PixelDataConsumerTest {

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

    private static NifFile finish(ByteBuffer buf, int root) {
        buf.putInt(1); // roots
        buf.putInt(root);
        buf.flip();
        byte[] data = new byte[buf.remaining()];
        buf.get(data);
        return NifFile.parse(data, "pixeldata-consumer-test.nif");
    }

    private static void paletteRecord(ByteBuffer buf, boolean useAlpha, int... colors) {
        sizedString(buf, "NiPalette");
        buf.put((byte) (useAlpha ? 1 : 0));
        buf.putInt(colors.length);
        for (int color : colors) {
            buf.putInt(color);
        }
    }

    /** mipmaps rows are {width, height, offset} triples. */
    private static void pixelDataRecord(ByteBuffer buf, int format, int bitsPerPixel, int palette,
            int[][] mipmaps, byte[] data) {
        sizedString(buf, "NiPixelData");
        buf.putInt(format);
        for (int i = 0; i < 4; i++) {
            buf.putInt(0); // color masks (unused by the decoder)
        }
        buf.putInt(bitsPerPixel);
        buf.putInt(0).putInt(0); // compare bits
        buf.putInt(palette);
        buf.putInt(mipmaps.length);
        buf.putInt(0); // bytesPerPixel (unused by the decoder)
        for (int[] mip : mipmaps) {
            buf.putInt(mip[0]).putInt(mip[1]).putInt(mip[2]);
        }
        buf.putInt(data.length);
        buf.put(data);
    }

    private static void sourceTextureRecord(ByteBuffer buf, boolean external, String file,
            boolean hasData, int pixelData) {
        sizedString(buf, "NiSourceTexture");
        sizedString(buf, ""); // name
        buf.putInt(-1); // extra
        buf.putInt(-1); // controller
        buf.put((byte) (external ? 1 : 0));
        if (!external) {
            buf.put((byte) (hasData ? 1 : 0));
        }
        if (external) {
            sizedString(buf, file);
        }
        if (hasData) {
            buf.putInt(pixelData);
        }
        buf.putInt(2); // pixel layout
        buf.putInt(2); // mipmaps
        buf.putInt(3); // alpha format
        buf.put((byte) 1); // isStatic
    }

    private static byte[] bytes(int... values) {
        byte[] out = new byte[values.length];
        for (int i = 0; i < values.length; i++) {
            out[i] = (byte) values[i];
        }
        return out;
    }

    @Test
    void palettizedFixtureExpandsThroughPaletteEndToEnd() {
        // LE color words: byte0=R, byte1=G, byte2=B. useAlpha=false,
        // so the reader ORs an opaque alpha the RGB expansion ignores.
        int[] colors = {0x00332211, 0x00664455, 0x00AA9988, 0x0000CCBB};
        ByteBuffer buf = startStream(4);
        paletteRecord(buf, false, colors); // record 0
        pixelDataRecord(buf, PixelDataImage.FORMAT_PALETTE, 8, 0,
            new int[][] {{2, 2, 0}, {1, 1, 4}}, bytes(0, 1, 2, 3, 2)); // record 1
        sourceTextureRecord(buf, false, "", true, 1); // record 2
        trailingNode(buf, "after-pixel"); // record 3

        NifFile parsed = finish(buf, 3);
        NiSourceTexture source = (NiSourceTexture) parsed.records.get(2);
        assertEquals(1, source.pixelData);
        assertFalse(source.external);
        assertEquals("after-pixel", ((NiNode) parsed.records.get(3)).name);

        NifFile.PixelData pixel = (NifFile.PixelData) parsed.records.get(1);
        NifFile.PaletteData palette = (NifFile.PaletteData) parsed.records.get(0);
        PixelDataImage.Image image = PixelDataImage.decode(pixel, palette);
        assertEquals(2, image.width);
        assertEquals(2, image.height);
        assertFalse(image.compressed);
        assertEquals(3, image.bpp);
        assertEquals(2, image.levels.size());
        assertArrayEquals(bytes(0x11, 0x22, 0x33, 0x55, 0x44, 0x66,
            0x88, 0x99, 0xAA, 0xBB, 0xCC, 0x00), image.levels.get(0));
        assertArrayEquals(bytes(0x88, 0x99, 0xAA), image.levels.get(1));
    }

    @Test
    void paletteAlphaExpandsFourChannels() {
        ByteBuffer buf = startStream(4);
        paletteRecord(buf, true, 0x80601020); // R=0x20 G=0x10 B=0x60 A=0x80
        pixelDataRecord(buf, PixelDataImage.FORMAT_PALETTE_ALPHA, 8, 0,
            new int[][] {{1, 1, 0}}, bytes(0));
        sourceTextureRecord(buf, false, "", true, 1);
        trailingNode(buf, "after-alpha");

        NifFile parsed = finish(buf, 3);
        PixelDataImage.Image image = PixelDataImage.decode(
            (NifFile.PixelData) parsed.records.get(1), (NifFile.PaletteData) parsed.records.get(0));
        assertEquals(4, image.bpp);
        assertArrayEquals(bytes(0x20, 0x10, 0x60, 0x80), image.levels.get(0));
    }

    @Test
    void rgbFixtureSlicesMipmapsVerbatim() {
        ByteBuffer buf = startStream(3);
        pixelDataRecord(buf, PixelDataImage.FORMAT_RGB, 24, -1,
            new int[][] {{2, 1, 0}, {1, 1, 6}}, bytes(1, 2, 3, 4, 5, 6, 7, 8, 9));
        sourceTextureRecord(buf, false, "", true, 0);
        trailingNode(buf, "after-rgb");

        NifFile parsed = finish(buf, 2);
        assertEquals(0, ((NiSourceTexture) parsed.records.get(1)).pixelData);
        PixelDataImage.Image image = PixelDataImage.decode(
            (NifFile.PixelData) parsed.records.get(0), null);
        assertEquals(3, image.bpp);
        assertEquals(2, image.levels.size());
        assertArrayEquals(bytes(1, 2, 3, 4, 5, 6), image.levels.get(0));
        assertArrayEquals(bytes(7, 8, 9), image.levels.get(1));
    }

    @Test
    void bgrFixtureSwapsRedBluePerPixel() {
        ByteBuffer buf = startStream(3);
        pixelDataRecord(buf, PixelDataImage.FORMAT_BGR, 24, -1,
            new int[][] {{2, 1, 0}}, bytes(1, 2, 3, 4, 5, 6));
        sourceTextureRecord(buf, false, "", true, 0);
        trailingNode(buf, "after-bgr");

        NifFile parsed = finish(buf, 2);
        PixelDataImage.Image image = PixelDataImage.decode(
            (NifFile.PixelData) parsed.records.get(0), null);
        assertArrayEquals(bytes(3, 2, 1, 6, 5, 4), image.levels.get(0));
    }

    @Test
    void dxtFixturePassesCompressedLevelsThrough() {
        ByteBuffer buf = startStream(3);
        pixelDataRecord(buf, PixelDataImage.FORMAT_DXT1, 32, -1,
            new int[][] {{4, 4, 0}}, bytes(10, 20, 30, 40, 50, 60, 70, 80));
        sourceTextureRecord(buf, false, "", true, 0);
        trailingNode(buf, "after-dxt");

        NifFile parsed = finish(buf, 2);
        PixelDataImage.Image image = PixelDataImage.decode(
            (NifFile.PixelData) parsed.records.get(0), null);
        assertTrue(image.compressed);
        assertEquals(PixelDataImage.GL_DXT1, image.format);
        assertArrayEquals(bytes(10, 20, 30, 40, 50, 60, 70, 80), image.levels.get(0));
    }

    @Test
    void externalAndDatalessSourcesKeepPriorLink() {
        ByteBuffer buf = startStream(3);
        sourceTextureRecord(buf, true, "textures\\foo.dds", false, -1); // record 0
        sourceTextureRecord(buf, false, "", false, -1); // record 1
        trailingNode(buf, "after-sources"); // record 2

        NifFile parsed = finish(buf, 2);
        NiSourceTexture external = (NiSourceTexture) parsed.records.get(0);
        assertTrue(external.external);
        assertEquals("textures\\foo.dds", external.file);
        assertEquals(-1, external.pixelData);
        NiSourceTexture dataless = (NiSourceTexture) parsed.records.get(1);
        assertFalse(dataless.external);
        assertEquals(-1, dataless.pixelData);
        assertEquals("after-sources", ((NiNode) parsed.records.get(2)).name);
    }

    private static NifFile.PixelData pixel(int format, int bitsPerPixel, int[][] mipmaps, byte[] data) {
        NifFile.PixelData pixel = new NifFile.PixelData("NiPixelData");
        pixel.format = format;
        pixel.bitsPerPixel = bitsPerPixel;
        for (int[] mip : mipmaps) {
            NifFile.PixelData.Mipmap m = new NifFile.PixelData.Mipmap();
            m.width = mip[0];
            m.height = mip[1];
            m.offset = mip[2];
            pixel.mipmaps.add(m);
        }
        pixel.data = data;
        return pixel;
    }

    private static NifFile.PaletteData palette(int... colors) {
        NifFile.PaletteData palette = new NifFile.PaletteData("NiPalette");
        palette.colors = colors.clone();
        return palette;
    }

    @Test
    void invalidTablesFailOpenToNull() {
        // No pixel data at all.
        assertNull(PixelDataImage.decode(null, null));
        assertNull(PixelDataImage.decode(pixel(PixelDataImage.FORMAT_RGB, 24,
            new int[0][], bytes(1, 2, 3)), null));
        // Unhandled format value.
        assertNull(PixelDataImage.decode(pixel(99, 24,
            new int[][] {{1, 1, 0}}, bytes(1, 2, 3)), null));
        // Zero-size base mip.
        assertNull(PixelDataImage.decode(pixel(PixelDataImage.FORMAT_RGB, 24,
            new int[][] {{0, 1, 0}}, bytes(1, 2, 3)), null));
        // Level runs past the pixel bytes.
        assertNull(PixelDataImage.decode(pixel(PixelDataImage.FORMAT_RGB, 24,
            new int[][] {{2, 2, 0}}, bytes(1, 2, 3)), null));
        assertNull(PixelDataImage.decode(pixel(PixelDataImage.FORMAT_RGB, 24,
            new int[][] {{1, 1, 100}}, bytes(1, 2, 3)), null));
        // Palettized without a palette, or without 8-bit indices.
        assertNull(PixelDataImage.decode(pixel(PixelDataImage.FORMAT_PALETTE, 8,
            new int[][] {{1, 1, 0}}, bytes(0)), null));
        assertNull(PixelDataImage.decode(pixel(PixelDataImage.FORMAT_PALETTE, 4,
            new int[][] {{1, 1, 0}}, bytes(0)), palette(0x00332211)));
        // Palette index past the retained entries.
        assertNull(PixelDataImage.decode(pixel(PixelDataImage.FORMAT_PALETTE, 8,
            new int[][] {{1, 1, 0}}, bytes(5)), palette(0x00332211, 0x00664455)));
        // Sanity: the same rows decode when valid.
        assertTrue(PixelDataImage.decode(pixel(PixelDataImage.FORMAT_RGB, 24,
            new int[][] {{1, 1, 0}}, bytes(1, 2, 3)), null) != null);
        assertTrue(PixelDataImage.decode(pixel(PixelDataImage.FORMAT_PALETTE, 8,
            new int[][] {{1, 1, 0}}, bytes(1)), palette(0x00332211, 0x00664455)) != null);
    }

    @Test
    void decodeDoesNotMutateSourceBytes() {
        byte[] data = bytes(1, 2, 3, 4, 5, 6);
        NifFile.PixelData pixel = pixel(PixelDataImage.FORMAT_BGR, 24,
            new int[][] {{2, 1, 0}}, data);
        PixelDataImage.Image image = PixelDataImage.decode(pixel, null);
        assertArrayEquals(bytes(3, 2, 1, 6, 5, 4), image.levels.get(0));
        assertArrayEquals(bytes(1, 2, 3, 4, 5, 6), data);
        // Levels are copies: reuse under a second decode stays stable.
        assertArrayEquals(image.levels.get(0),
            PixelDataImage.decode(pixel, null).levels.get(0));
        assertEquals(List.of(6), List.of(image.levels.get(0).length));
    }
}
