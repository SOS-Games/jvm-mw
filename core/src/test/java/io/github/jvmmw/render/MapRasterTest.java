package io.github.jvmmw.render;

import io.github.jvmmw.esm.LandRecord;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Top-down raster shading (localmap.cpp:707-777 light rig
 * @ f4bec41): ambient 0.3 + diffuse 0.7 along (-0.3,-0.3,0.7).
 * Flat normal ndl = 0.7/sqrt(0.09+0.09+0.49) = 0.8573, shade 0.9001.
 */
class MapRasterTest {
    private static LandRecord flatLand(int gx, int gy, float height) {
        LandRecord land = LandRecord.flat(gx, gy);
        java.util.Arrays.fill(land.heights, height);
        return land;
    }

    private static int px(int[] argb, int x, int y) {
        return argb[y * MapRaster.RESOLUTION + x];
    }

    // Flat land at TES z=100 over water 0: band lerp t=(100-30)/120
    // between sand (0.72,0.65,0.48) and grass (0.42,0.50,0.30):
    // (0.545, 0.5625, 0.375) * 0.9001 * 255 = (125, 129, 86).
    @Test
    void flatTerrainShading() {
        int[] argb = MapRaster.rasterExteriorCell(0, 0, flatLand(0, 0, 100f), 0f, null);
        int center = px(argb, 128, 128);
        assertEquals(125, (center >>> 16) & 0xFF, 1);
        assertEquals(129, (center >>> 8) & 0xFF, 1);
        assertEquals(86, center & 0xFF, 1);
        assertEquals(0xFF, center >>> 24);
    }

    // Underwater texels tint blue-green and darken with depth.
    @Test
    void underwaterTint() {
        int[] shallow = MapRaster.rasterExteriorCell(0, 0, flatLand(0, 0, -10f), 0f, null);
        int[] deep = MapRaster.rasterExteriorCell(0, 0, flatLand(0, 0, -400f), 0f, null);
        int s = px(shallow, 128, 128);
        int d = px(deep, 128, 128);
        assertTrue(((s >>> 16) & 0xFF) < (d & 0xFF), "shallow stays bluer than red");
        assertTrue((d >>> 16 & 0xFF) < (s >>> 16 & 0xFF), "deep is darker in red");
    }

    // A flat quad above the terrain paints structure grey
    // (0.70,0.66,0.59) * 0.9001 * 255 = (160, 151, 135); below-terrain
    // triangles lose the depth test.
    @Test
    void trianglesRespectDepth() {
        float[] quad = {
            3000f, 3000f, 500f, 5000f, 3000f, 500f, 5000f, 5000f, 500f,
            3000f, 3000f, 500f, 5000f, 5000f, 500f, 3000f, 5000f, 500f};
        int[] argb = MapRaster.rasterExteriorCell(0, 0, flatLand(0, 0, 100f), 0f, quad);
        // World (4000,4000) -> pixel x = 4000/8192*256 = 125,
        // y from top = (1 - 4000/8192)*256 = 131.
        int center = px(argb, 125, 131);
        assertEquals(160, (center >>> 16) & 0xFF, 1);
        assertEquals(151, (center >>> 8) & 0xFF, 1);
        assertEquals(135, center & 0xFF, 1);

        float[] buried = {
            3000f, 3000f, 50f, 5000f, 3000f, 50f, 5000f, 5000f, 50f,
            3000f, 3000f, 50f, 5000f, 5000f, 50f, 3000f, 5000f, 50f};
        int[] under = MapRaster.rasterExteriorCell(0, 0, flatLand(0, 0, 100f), 0f, buried);
        assertEquals(125, (px(under, 125, 131) >>> 16) & 0xFF, 1);
    }

    // No land and no triangles: black clear (localmap.cpp:718 @ f4bec41).
    @Test
    void emptyRectIsBlack() {
        int[] argb = MapRaster.rasterRect(0f, 0f, 8192f, null);
        assertEquals(0xFF000000, argb[0]);
        assertEquals(0xFF000000, argb[argb.length - 1]);
    }

    // Height sampling is bilinear over the 65x65 grid.
    @Test
    void heightSampling() {
        LandRecord land = LandRecord.flat(0, 0);
        for (int y = 0; y < LandRecord.SIZE; y++) {
            for (int x = 0; x < LandRecord.SIZE; x++) {
                land.heights[x + y * LandRecord.SIZE] = x * 10f;
            }
        }
        // Centre of the cell: grid x = 32 -> 320.
        assertEquals(320f, MapRaster.sampleHeight(land, 4096f, 4096f), 0.01f);
        // Halfway between grid 32 and 33: 325.
        float halfStep = 8192f / 64f / 2f;
        assertEquals(325f, MapRaster.sampleHeight(land, 4096f + halfStep, 4096f), 0.01f);
        // Outside clamps to the edge.
        assertEquals(0f, MapRaster.sampleHeight(land, -100f, 0f), 0.01f);
        assertEquals(640f, MapRaster.sampleHeight(land, 9000f, 0f), 0.01f);
    }
}
