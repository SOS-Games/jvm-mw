package io.github.jvmmw.render;

import io.github.jvmmw.esm.MapFog;
import io.github.jvmmw.save.CellStateRemainders;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * FTEX PNG decode to MapFog alpha (fogstate.cpp:59-87,
 * localmap.cpp:625-683 @ f4bec41): save flips vertically before
 * the PNG write and load flips after the read, so PNG row 0
 * lands on live texV 31.
 */
class FogTextureDecoderTest {
    private static int alpha(byte[] grid, int texU, int texV) {
        return grid[texV * MapFog.FOG_RESOLUTION + texU] & 0xFF;
    }

    private static byte[] png(int width, int height, int[][] pixels) throws IOException {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                image.setRGB(x, y, 0xFF000000);
            }
        }
        for (int[] pixel : pixels) {
            image.setRGB(pixel[0], pixel[1], pixel[2] << 24);
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(image, "png", out));
        return out.toByteArray();
    }

    private static byte[] fogPng() throws IOException {
        return png(32, 32, new int[][] {
            {0, 0, 10}, {31, 0, 20}, {0, 31, 30}, {31, 31, 40}, {16, 16, 50}
        });
    }

    private static CellStateRemainders.CellScalars scalars(String cellKey, boolean hasBounds,
                                                           float minX, float minY, float maxX, float maxY,
                                                           boolean hasAngle, float angle,
                                                           boolean hasCenter, float centerX, float centerY,
                                                           List<CellStateRemainders.FogTexture> textures) {
        return new CellStateRemainders.CellScalars(cellKey,
                false, 0f, true, 1,
                false, 0f, 0,
                hasBounds, minX, minY, maxX, maxY,
                hasAngle, angle,
                hasCenter, centerX, centerY,
                textures);
    }

    private static CellStateRemainders.CellScalars interior(
            List<CellStateRemainders.FogTexture> textures) {
        return scalars("I:Census Office", true, -1000f, -2000f, 3000f, 4000f,
                true, 0.25f, false, 0f, 0f, textures);
    }

    @Test
    void decodeAlphaCornersAndCenterAreFlipped() throws IOException {
        byte[] grid = FogTextureDecoder.decodeAlpha(fogPng());
        assertNotNull(grid);
        assertEquals(MapFog.FOG_TEXELS, grid.length);
        // PNG (0,0) is the first stored row: live south-west texel.
        assertEquals(10, alpha(grid, 0, 31));
        assertEquals(20, alpha(grid, 31, 31));
        assertEquals(30, alpha(grid, 0, 0));
        assertEquals(40, alpha(grid, 31, 0));
        assertEquals(50, alpha(grid, 16, 15));
        // Untouched texels stay fully fogged.
        assertEquals(255, alpha(grid, 8, 8));
    }

    @Test
    void decodeAlphaAbsentOrMalformedIsNull() throws IOException {
        assertNull(FogTextureDecoder.decodeAlpha((byte[]) null));
        assertNull(FogTextureDecoder.decodeAlpha(new byte[0]));
        assertNull(FogTextureDecoder.decodeAlpha(new byte[] {1, 2, 3, 4, 5, 6, 7, 8}));
        // PNG magic followed by junk never decodes.
        assertNull(FogTextureDecoder.decodeAlpha(new byte[] {
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3}));
        // A well-formed PNG at the wrong size is not a fog grid.
        assertNull(FogTextureDecoder.decodeAlpha(png(16, 16, new int[][] {})));
        // A minimal TGA header (type 2, 32x32, 32bpp): formats
        // 31..37 carry PNG, so TGA bytes are malformed here.
        byte[] tga = new byte[18 + 4];
        tga[2] = 2;
        tga[12] = 32;
        tga[16] = 32;
        assertNull(FogTextureDecoder.decodeAlpha(tga));
        assertNull(FogTextureDecoder.decodeAlpha((CellStateRemainders.FogTexture) null));
        assertNull(FogTextureDecoder.decodeAlpha(
                new CellStateRemainders.FogTexture(0, 0, new byte[0])));
    }

    @Test
    void decodeInteriorDefaultsCenterToBoundsMidpoint() throws IOException {
        byte[] image = fogPng();
        MapFog.InteriorState state = FogTextureDecoder.decodeInterior(interior(
                List.of(new CellStateRemainders.FogTexture(1, 2, image))));
        assertNotNull(state);
        assertEquals("Census Office", state.cellId());
        assertEquals(0.25f, state.northAngle(), 0f);
        assertEquals(-1000f, state.minX(), 0f);
        assertEquals(-2000f, state.minY(), 0f);
        assertEquals(3000f, state.maxX(), 0f);
        assertEquals(4000f, state.maxY(), 0f);
        // CNTR absent: fogstate.cpp:64-68 midpoint defaults.
        assertEquals(1000f, state.centerX(), 0f);
        assertEquals(1000f, state.centerY(), 0f);
        assertEquals(1, state.segments().size());
        MapFog.SegFog seg = state.segments().get(0);
        assertEquals(1, seg.segX());
        assertEquals(2, seg.segY());
        assertArrayEquals(FogTextureDecoder.decodeAlpha(image), seg.alpha());
    }

    @Test
    void decodeInteriorUsesStoredCenterAndZeroAngleDefault() throws IOException {
        byte[] image = fogPng();
        var texture = new CellStateRemainders.FogTexture(0, 0, image);
        MapFog.InteriorState stored = FogTextureDecoder.decodeInterior(
                scalars("I:X", true, 0f, 0f, 8192f, 8192f, true, -0.5f,
                        true, 123f, -456f, List.of(texture)));
        assertNotNull(stored);
        assertEquals(123f, stored.centerX(), 0f);
        assertEquals(-456f, stored.centerY(), 0f);
        assertEquals(-0.5f, stored.northAngle(), 0f);

        MapFog.InteriorState noAngle = FogTextureDecoder.decodeInterior(
                scalars("I:X", true, 0f, 0f, 8192f, 8192f, false, 9f,
                        false, 0f, 0f, List.of(texture)));
        assertNotNull(noAngle);
        assertEquals(0f, noAngle.northAngle(), 0f);
        assertEquals(4096f, noAngle.centerX(), 0f);
    }

    @Test
    void decodeInteriorSkipsBadSegmentsAndDuplicates() throws IOException {
        byte[] image = fogPng();
        byte[] other = png(32, 32, new int[][] {{0, 31, 77}});
        MapFog.InteriorState state = FogTextureDecoder.decodeInterior(interior(List.of(
                new CellStateRemainders.FogTexture(-1, 0, image),
                new CellStateRemainders.FogTexture(0, 0, image),
                new CellStateRemainders.FogTexture(0, 0, new byte[] {9, 9}),
                new CellStateRemainders.FogTexture(0, 0, other),
                new CellStateRemainders.FogTexture(3, 1, other),
                new CellStateRemainders.FogTexture(4, 1, new byte[] {9, 9}))));
        assertNotNull(state);
        // First decode of segment (0,0) wins upstream-style.
        assertEquals(2, state.segments().size());
        assertEquals(30, alpha(state.segments().get(0).alpha(), 0, 0));
        assertEquals(77, alpha(state.segments().get(1).alpha(), 0, 0));
    }

    @Test
    void decodeInteriorAbsentOrMalformedIsNull() throws IOException {
        byte[] image = fogPng();
        var good = new CellStateRemainders.FogTexture(0, 0, image);
        assertNull(FogTextureDecoder.decodeInterior(null));
        // HFOW stored 0: fogPresent gates the decode even with a
        // decodable texture attached.
        var flagZero = new CellStateRemainders.CellScalars("I:X",
                false, 0f, true, 0, false, 0f, 0,
                true, 0f, 0f, 10f, 10f, false, 0f, false, 0f, 0f, List.of(good));
        assertNull(FogTextureDecoder.decodeInterior(flagZero));
        // Exterior keys carry no interior BOUN/ANGL/CNTR layout.
        assertNull(FogTextureDecoder.decodeInterior(
                scalars("E:-1,4", true, 0f, 0f, 10f, 10f, false, 0f, false, 0f, 0f, List.of(good))));
        // No BOUN, no textures, only malformed textures, NaN bounds.
        assertNull(FogTextureDecoder.decodeInterior(
                scalars("I:X", false, 0f, 0f, 10f, 10f, false, 0f, false, 0f, 0f, List.of(good))));
        assertNull(FogTextureDecoder.decodeInterior(interior(List.of())));
        assertNull(FogTextureDecoder.decodeInterior(interior(
                List.of(new CellStateRemainders.FogTexture(0, 0, new byte[] {1})))));
        assertNull(FogTextureDecoder.decodeInterior(
                scalars("I:X", true, Float.NaN, 0f, 10f, 10f, false, 0f, false, 0f, 0f, List.of(good))));
    }

    private static CellStateRemainders.CellScalars exteriorScalars(String cellKey,
            List<CellStateRemainders.FogTexture> textures) {
        return scalars(cellKey, false, 0f, 0f, 0f, 0f, false, 0f, false, 0f, 0f, textures);
    }

    @Test
    void decodeExteriorReadsParsedGridAndLastTexture() throws IOException {
        byte[] first = png(32, 32, new int[][] {{0, 31, 11}});
        byte[] last = fogPng();
        FogTextureDecoder.ExteriorState state = FogTextureDecoder.decodeExterior(
                exteriorScalars("E:-1,4", List.of(
                        new CellStateRemainders.FogTexture(0, 0, first),
                        new CellStateRemainders.FogTexture(9, 9, last))));
        assertNotNull(state);
        assertEquals(-1, state.gridX());
        assertEquals(4, state.gridY());
        // Upstream reads mFogTextures.back() (localmap.cpp:274-275):
        // the last texture wins, its tile is unused.
        assertArrayEquals(FogTextureDecoder.decodeAlpha(last), state.alpha());
        assertEquals(10, alpha(state.alpha(), 0, 31));
    }

    @Test
    void decodeExteriorAbsentOrMalformedIsNull() throws IOException {
        byte[] image = fogPng();
        var good = new CellStateRemainders.FogTexture(0, 0, image);
        assertNull(FogTextureDecoder.decodeExterior(null));
        // Interior keys carry interior state, never exterior.
        assertNull(FogTextureDecoder.decodeExterior(interior(List.of(good))));
        // HFOW stored 0 gates the decode even with a good texture.
        var flagZero = new CellStateRemainders.CellScalars("E:-1,4",
                false, 0f, true, 0, false, 0f, 0,
                false, 0f, 0f, 0f, 0f, false, 0f, false, 0f, 0f, List.of(good));
        assertNull(FogTextureDecoder.decodeExterior(flagZero));
        // Unparseable grids fail open.
        assertNull(FogTextureDecoder.decodeExterior(exteriorScalars("E:", List.of(good))));
        assertNull(FogTextureDecoder.decodeExterior(exteriorScalars("E:1", List.of(good))));
        assertNull(FogTextureDecoder.decodeExterior(exteriorScalars("E:x,y", List.of(good))));
        assertNull(FogTextureDecoder.decodeExterior(exteriorScalars("E:1,2,3", List.of(good))));
        // No textures at all.
        assertNull(FogTextureDecoder.decodeExterior(exteriorScalars("E:-1,4", List.of())));
    }

    @Test
    void decodeExteriorBadLastTextureStaysNull() throws IOException {
        // An earlier decodable texture never substitutes for the
        // last one upstream reads.
        byte[] image = fogPng();
        var state = FogTextureDecoder.decodeExterior(exteriorScalars("E:3,-2", List.of(
                new CellStateRemainders.FogTexture(0, 0, image),
                new CellStateRemainders.FogTexture(0, 0, new byte[] {9, 9}))));
        assertNull(state);
    }

    @Test
    void decodedExteriorRestoresThroughMapFogSnapshot() throws IOException {
        byte[] image = fogPng();
        FogTextureDecoder.ExteriorState state = FogTextureDecoder.decodeExterior(
                exteriorScalars("E:-1,4",
                        List.of(new CellStateRemainders.FogTexture(0, 0, image))));
        assertNotNull(state);
        MapFog fog = new MapFog();
        java.util.Map<Long, byte[]> exterior = new java.util.HashMap<>();
        exterior.put(MapFog.packCell(state.gridX(), state.gridY()), state.alpha());
        fog.restore(new MapFog.Snapshot(List.of(), exterior, List.of()));
        assertArrayEquals(FogTextureDecoder.decodeAlpha(image), fog.exteriorFog(-1, 4));
        assertNull(fog.exteriorFog(0, 0));
    }

    @Test
    void decodedStateRestoresThroughMapFogSnapshot() throws IOException {
        byte[] image = fogPng();
        MapFog.InteriorState state = FogTextureDecoder.decodeInterior(
                scalars("I:Census Office", true, -1000f, -2000f, 3000f, 4000f,
                        true, 0f, false, 0f, 0f,
                        List.of(new CellStateRemainders.FogTexture(0, 0, image))));
        assertNotNull(state);
        MapFog fog = new MapFog();
        fog.restore(new MapFog.Snapshot(List.of(), java.util.Map.of(), List.of(state)));
        // Unpadded live bounds re-pad to the saved bounds at
        // angle 0, so the restored fog survives the layout check.
        fog.setInteriorLayout("Census Office", -500f, -1500f, 2500f, 3500f, 0f);
        assertArrayEquals(FogTextureDecoder.decodeAlpha(image), fog.interiorFog(0, 0));
    }
}
