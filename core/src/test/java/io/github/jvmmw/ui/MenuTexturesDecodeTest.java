package io.github.jvmmw.ui;

import io.github.sosgames.engine.gl.DdsImage;
import io.github.sosgames.engine.gl.DdsParser;
import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pixel-exact checks for the menu DDS decoder on synthetic files,
 * with every expected channel computed by hand from the DXT rules
 * (565 expanded as v*255/max; mixes divide with truncation).
 * Phase 94 gate: pin the pixels before the two DDS paths (this CPU
 * decode vs engine-gl DdsParser slicing for GPU upload) can unify.
 */
class MenuTexturesDecodeTest {
    private static final int FOURCC_DXT1 = 0x31545844;
    private static final int FOURCC_DXT3 = 0x33545844;
    private static final int FOURCC_DXT5 = 0x35545844;

    private static byte[] dds(int width, int height, int pfFlags, int fourCC, int rgbBits,
                              int rMask, int gMask, int bMask, int aMask, byte[] payload) {
        ByteBuffer buf = ByteBuffer.allocate(128 + payload.length).order(ByteOrder.LITTLE_ENDIAN);
        buf.putInt(0x20534444); // "DDS "
        buf.putInt(124);
        buf.putInt(0); // flags
        buf.putInt(height);
        buf.putInt(width);
        buf.putInt(0); // pitch
        buf.putInt(0); // depth
        buf.putInt(1); // mipmaps
        buf.position(buf.position() + 44); // reserved
        buf.putInt(32); // pfSize
        buf.putInt(pfFlags);
        buf.putInt(fourCC);
        buf.putInt(rgbBits);
        buf.putInt(rMask);
        buf.putInt(gMask);
        buf.putInt(bMask);
        buf.putInt(aMask);
        buf.position(128);
        buf.put(payload);
        return buf.array();
    }

    private static byte[] dxtBlock(int c0, int c1, int indices) {
        ByteBuffer buf = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN);
        buf.putShort((short) c0);
        buf.putShort((short) c1);
        buf.putInt(indices);
        return buf.array();
    }

    private static int[] pixel(byte[] rgba, int width, int x, int y) {
        int o = 8 + (y * width + x) * 4;
        return new int[] {rgba[o] & 0xFF, rgba[o + 1] & 0xFF, rgba[o + 2] & 0xFF, rgba[o + 3] & 0xFF};
    }

    private static void assertPixel(byte[] rgba, int width, int x, int y,
                                    int r, int g, int b, int a) {
        int[] want = {r, g, b, a};
        int[] got = pixel(rgba, width, x, y);
        assertArrayEquals(want, got, "pixel " + x + "," + y);
    }

    // c0=white(0xFFFF) > c1=black: mixes are (2*c0+c1)/3=170 and
    // (c0+2*c1)/3=85. Row 0 indices 0,1,2,3 -> 0 | 1<<2 | 2<<4 | 3<<6 = 228.
    @Test
    void dxt1FourColorBlock() {
        byte[] file = dds(4, 4, 0x4, FOURCC_DXT1, 0, 0, 0, 0, 0,
            dxtBlock(0xFFFF, 0x0000, 228));
        byte[] rgba = MenuTextures.decodeDds(file);
        assertPixel(rgba, 4, 0, 0, 255, 255, 255, 255);
        assertPixel(rgba, 4, 1, 0, 0, 0, 0, 255);
        assertPixel(rgba, 4, 2, 0, 170, 170, 170, 255);
        assertPixel(rgba, 4, 3, 0, 85, 85, 85, 255);
        assertPixel(rgba, 4, 0, 1, 255, 255, 255, 255);
    }

    // c0=black < c1=white: three-color mode, mix(1,2)=255/2=127 and
    // index 3 is transparent black. Row 0 indices 3,2,1,0 -> 3|2<<2|1<<4 = 27.
    @Test
    void dxt1TransparentIndexWhenC0BelowC1() {
        byte[] file = dds(4, 4, 0x4, FOURCC_DXT1, 0, 0, 0, 0, 0,
            dxtBlock(0x0000, 0xFFFF, 27));
        byte[] rgba = MenuTextures.decodeDds(file);
        assertPixel(rgba, 4, 0, 0, 0, 0, 0, 0);
        assertPixel(rgba, 4, 1, 0, 127, 127, 127, 255);
        assertPixel(rgba, 4, 2, 0, 255, 255, 255, 255);
        assertPixel(rgba, 4, 3, 0, 0, 0, 0, 255);
    }

    // DXT3 alpha: byte 0 = 0xF8 -> pixel 0 nibble 8 (*17 = 136),
    // pixel 1 nibble F (*17 = 255); color block all index 0, black.
    @Test
    void dxt3ExplicitAlphaNibbles() {
        ByteBuffer payload = ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN);
        payload.put((byte) 0xF8);
        for (int i = 0; i < 7; i++) {
            payload.put((byte) 0xFF);
        }
        payload.put(dxtBlock(0, 0, 0));
        byte[] file = dds(4, 4, 0x4, FOURCC_DXT3, 0, 0, 0, 0, 0, payload.array());
        byte[] rgba = MenuTextures.decodeDds(file);
        assertPixel(rgba, 4, 0, 0, 0, 0, 0, 136);
        assertPixel(rgba, 4, 1, 0, 0, 0, 0, 255);
        assertPixel(rgba, 4, 3, 3, 0, 0, 0, 255);
    }

    // DXT5 alpha interp, a0=255 > a1=0: table 255,0,6*255/7=218,
    // 5*255/7=182, 4*255/7=145, 3*255/7=109, 2*255/7=72, 255/7=36.
    // Indices 2,3,7,1 -> 48-bit LE 2 | 3<<3 | 7<<6 | 1<<9 = 986 = DA 03 00..
    @Test
    void dxt5InterpolatedAlpha() {
        ByteBuffer payload = ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN);
        payload.put((byte) 255).put((byte) 0);
        payload.put(new byte[] {(byte) 0xDA, 0x03, 0, 0, 0, 0});
        payload.put(dxtBlock(0, 0, 0));
        byte[] file = dds(4, 4, 0x4, FOURCC_DXT5, 0, 0, 0, 0, 0, payload.array());
        byte[] rgba = MenuTextures.decodeDds(file);
        assertPixel(rgba, 4, 0, 0, 0, 0, 0, 218);
        assertPixel(rgba, 4, 1, 0, 0, 0, 0, 182);
        assertPixel(rgba, 4, 2, 0, 0, 0, 0, 36);
        assertPixel(rgba, 4, 3, 0, 0, 0, 0, 0);
    }

    // Raw 32bpp: masks pick channels out of each LE pixel word.
    // Pixel 0 word 0x44332211 -> R 0x33, G 0x22, B 0x11, A 0x44.
    // Pixel 1 word 0xFF0000FF -> R 0, G 0, B 255, A 255.
    @Test
    void raw32BitMasks() {
        ByteBuffer payload = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN);
        payload.putInt(0x44332211);
        payload.putInt(0xFF0000FF);
        byte[] file = dds(2, 1, 0x41, 0, 32,
            0x00FF0000, 0x0000FF00, 0x000000FF, 0xFF000000, payload.array());
        byte[] rgba = MenuTextures.decodeDds(file);
        assertPixel(rgba, 2, 0, 0, 0x33, 0x22, 0x11, 0x44);
        assertPixel(rgba, 2, 1, 0, 0, 0, 255, 255);
    }

    // The other DDS path slices the same files for GPU upload: its
    // level 0 must be byte-identical to the payload both decoders read.
    @Test
    void engineGlSlicingAgreesOnSameFiles() {
        byte[] block = dxtBlock(0xFFFF, 0x0000, 228);
        byte[] file = dds(4, 4, 0x4, FOURCC_DXT1, 0, 0, 0, 0, 0, block);
        DdsImage image = DdsParser.parse(file, "synthetic-dxt1");
        assertEquals(4, image.width);
        assertEquals(4, image.height);
        assertTrue(image.compressed);
        assertEquals(DdsImage.FORMAT_DXT1, image.format);
        assertEquals(1, image.levels.size());
        byte[] level = new byte[image.levels.get(0).remaining()];
        image.levels.get(0).get(level);
        assertArrayEquals(block, level);

        ByteBuffer payload = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN);
        payload.putInt(0x44332211);
        payload.putInt(0xFF0000FF);
        byte[] rawFile = dds(2, 1, 0x41, 0, 32,
            0x00FF0000, 0x0000FF00, 0x000000FF, 0xFF000000, payload.array());
        DdsImage raw = DdsParser.parse(rawFile, "synthetic-raw");
        assertEquals(4, raw.bpp);
        byte[] rawLevel = new byte[raw.levels.get(0).remaining()];
        raw.levels.get(0).get(rawLevel);
        assertArrayEquals(payload.array(), rawLevel);
    }
}
