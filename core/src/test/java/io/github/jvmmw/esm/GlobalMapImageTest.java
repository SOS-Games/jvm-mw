package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Global map base/overlay building, values from
 * globalmap.cpp:156-179, 394-411 @ f4bec41 and the shipped palette.
 */
class GlobalMapImageTest {
    private static LandRecord landWithWnam(int gx, int gy, int value) {
        LandRecord land = LandRecord.flat(gx, gy);
        byte[] wnam = new byte[LandRecord.NUM_WNAM];
        java.util.Arrays.fill(wnam, (byte) value);
        land.wnam = wnam;
        return land;
    }

    // Palette spot values decoded from omw_map_color_palette.dds:
    // index 0 deep water (24,36,33), 128 sea level (66,48,33).
    @Test
    void paletteSpotValues() {
        assertEquals(0xFF182421, GlobalMapPalette.ARGB[0]);
        assertEquals(0xFF423021, GlobalMapPalette.ARGB[128]);
        assertEquals(GlobalMapPalette.ARGB[128], GlobalMapPalette.colorForWnam(0));
        assertEquals(GlobalMapPalette.ARGB[0], GlobalMapPalette.colorForWnam(-128));
        assertEquals(GlobalMapPalette.ARGB[255], GlobalMapPalette.colorForWnam(127));
        assertEquals(GlobalMapPalette.ARGB[0], GlobalMapPalette.colorForWnam(-500));
    }

    // lutIndex = wnam + 128 (globalmap.cpp:169 @ f4bec41); land texel
    // is index >= 128 (globalmap.cpp:178). Nearest 9x9 grid point:
    // texel (8,8) -> vertex (4,4) since 8*9/18 = 4.
    @Test
    void lutIndexAndLand() {
        byte[] wnam = new byte[LandRecord.NUM_WNAM];
        wnam[4 * 9 + 4] = 7;
        assertEquals(135, GlobalMapImage.lutIndexFor(wnam, 8, 8));
        assertTrue(GlobalMapImage.isLand(wnam, 8, 8));
        assertEquals(128, GlobalMapImage.lutIndexFor(wnam, 0, 0));
        assertEquals(0, GlobalMapImage.lutIndexFor(null, 0, 0));
        assertFalse(GlobalMapImage.isLand(null, 0, 0));
        byte[] sea = new byte[LandRecord.NUM_WNAM];
        java.util.Arrays.fill(sea, (byte) -20);
        assertEquals(108, GlobalMapImage.lutIndexFor(sea, 3, 3));
        assertFalse(GlobalMapImage.isLand(sea, 3, 3));
    }

    @Test
    void boundsOfCells() {
        assertNull(GlobalMapImage.boundsOf(new int[0][]));
        GlobalMapImage.Bounds bounds = GlobalMapImage.boundsOf(new int[][] {
            {-24, -21}, {24, 9}, {0, 0}});
        assertEquals(-24, bounds.minX());
        assertEquals(24, bounds.maxX());
        assertEquals(-21, bounds.minY());
        assertEquals(9, bounds.maxY());
        assertEquals(49 * GlobalMapImage.CELL_SIZE, bounds.width());
        assertEquals(31 * GlobalMapImage.CELL_SIZE, bounds.height());
    }

    // Base image: cell (0,1) sits above cell (0,0) (north up); a
    // missing LAND record paints index 0 everywhere (globalmap.cpp:166-169).
    @Test
    void baseImageOrientationAndMissingLand() {
        GlobalMapImage.Bounds bounds = new GlobalMapImage.Bounds(0, 0, 0, 1);
        Map<Long, LandRecord> lands = new HashMap<>();
        lands.put(GlobalMapImage.cellKey(0, 1), landWithWnam(0, 1, 0));
        int[] base = GlobalMapImage.buildBase(bounds, lands::get);
        assertEquals(GlobalMapImage.CELL_SIZE * GlobalMapImage.CELL_SIZE * 2, base.length);
        int w = bounds.width();
        assertEquals(GlobalMapPalette.ARGB[128], base[0]); // north cell, sea level
        assertEquals(GlobalMapPalette.ARGB[128], base[GlobalMapImage.CELL_SIZE - 1]);
        assertEquals(GlobalMapPalette.ARGB[0], base[w * GlobalMapImage.CELL_SIZE]); // south missing
        boolean[] mask = GlobalMapImage.buildLandMask(bounds, lands::get);
        assertTrue(mask[0]);
        assertFalse(mask[w * GlobalMapImage.CELL_SIZE]);
    }

    // Stamp downscales 2x2 blocks by box average and masks water
    // texels out (globalmap.cpp:394-411 @ f4bec41).
    @Test
    void stampDownscaleAndMask() {
        GlobalMapImage.Bounds bounds = new GlobalMapImage.Bounds(0, 0, 0, 0);
        boolean[] mask = new boolean[bounds.width() * bounds.height()];
        java.util.Arrays.fill(mask, true);
        int[] overlay = new int[mask.length];
        int res = 36;
        int[] cell = new int[res * res];
        for (int y = 0; y < res; y++) {
            for (int x = 0; x < res; x++) {
                cell[y * res + x] = 0xFF000000 | ((x * 7) << 16) | ((y * 3) << 8);
            }
        }
        GlobalMapImage.stampCell(overlay, bounds, mask, 0, 0, cell, res);
        // Texel (0,0) averages source (0..1, 0..1): R = (0+7+0+7)/4 = 3 (int div),
        // G = (0+0+3+3)/4 = 1.
        assertEquals(0xFF030100, overlay[0]);
        // Water-masked texel keeps the old overlay value.
        mask[0] = false;
        int[] overlay2 = new int[mask.length];
        overlay2[0] = 0x11223344;
        GlobalMapImage.stampCell(overlay2, bounds, mask, 0, 0, cell, res);
        assertEquals(0x11223344, overlay2[0]);
        // Out-of-bounds cell is skipped without throwing.
        GlobalMapImage.stampCell(overlay2, bounds, mask, 9, 9, cell, res);
    }
}
