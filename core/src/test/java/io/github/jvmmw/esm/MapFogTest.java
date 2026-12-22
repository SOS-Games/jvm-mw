package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Fog paint and interior transforms, hand-computed from
 * localmap.cpp:99-104, 432-471, 478-565 @ f4bec41.
 */
class MapFogTest {
    private static int alpha(byte[] fog, int texU, int texV) {
        return fog[texV * MapFog.FOG_RESOLUTION + texU] & 0xFF;
    }

    // Player at cell (0,0) centre: TES (4096, 4096) -> u = v = 0.5.
    // Explore radius 0.17*31 = 5.27, squared 27.7729.
    // Texel (15,15): dx = 15 - 15.5 = -0.5, dy = -0.5, dist2 = 0.5,
    // alpha = 0.5/27.7729*255 = 4.59 -> 4. Corner stays 255.
    @Test
    void paintCenterClearsAroundPlayer() {
        MapFog fog = new MapFog();
        fog.markExteriorRendered(0, 0);
        fog.updatePlayerExterior(4096f, 4096f);
        byte[] grid = fog.exteriorFog(0, 0);
        assertEquals(4, alpha(grid, 15, 15));
        assertEquals(4, alpha(grid, 16, 16));
        assertEquals(255, alpha(grid, 0, 0));
        assertEquals(255, alpha(grid, 31, 31));
        // Texel (20,15): dx = 4.5, dy = -0.5, dist2 = 20.5,
        // 20.5/27.7729*255 = 188.2 -> 188.
        assertEquals(188, alpha(grid, 20, 15));
    }

    // Paint is gated on the segment picture existing
    // (localmap.cpp:533 @ f4bec41): unrendered neighbours keep no fog.
    @Test
    void paintSkipsUnrenderedCells() {
        MapFog fog = new MapFog();
        fog.markExteriorRendered(0, 0);
        fog.updatePlayerExterior(4096f, 4096f);
        assertNull(fog.exteriorFog(1, 0));
        assertNull(fog.exteriorFog(-1, 0));
        assertFalse(fog.hasExteriorFog(2, 2));
    }

    // Player near the east edge: TES x = 8000 in cell 0 -> u = 8000/8192
    // = 0.9765625. exploreRadiusUV = 5.27/32 = 0.1646875.
    // mx=+1 affected (u + rUV > 1); mx=-1 not (u - rUV = 0.8119 >= 0).
    // In cell (1,0) texel (0,15): dx = (0 + 31) - 0.9765625*31 = 0.7265625,
    // dy = 15 - 15.5 = -0.5, dist2 = 0.7778, alpha = 0.7778/27.7729*255 = 7.14 -> 7.
    @Test
    void paintReachesEastNeighbourOnly() {
        MapFog fog = new MapFog();
        fog.markExteriorRendered(0, 0);
        fog.markExteriorRendered(1, 0);
        fog.markExteriorRendered(-1, 0);
        fog.updatePlayerExterior(8000f, 4096f);
        assertEquals(7, alpha(fog.exteriorFog(1, 0), 0, 15));
        // West neighbour fog was created by markExteriorRendered but
        // never painted: centre stays 255.
        assertEquals(255, alpha(fog.exteriorFog(-1, 0), 15, 15));
    }

    // isPositionExplored (localmap.cpp:467-470 @ f4bec41): alpha < 200.
    @Test
    void exploredThreshold() {
        MapFog fog = new MapFog();
        fog.markExteriorRendered(0, 0);
        fog.updatePlayerExterior(4096f, 4096f);
        // Texel (15,15) alpha 4 -> explored at nX = 15/31, nY = 15/31.
        assertTrue(fog.isPositionExplored(15f / 31f, 15f / 31f, 0, 0, false));
        // Corner alpha 255 -> not explored.
        assertFalse(fog.isPositionExplored(0f, 0f, 0, 0, false));
        // Missing segment -> false.
        assertFalse(fog.isPositionExplored(0.5f, 0.5f, 5, 5, false));
    }

    // Repeated paints only lower alpha (min rule, localmap.cpp:545-546).
    @Test
    void paintNeverRaisesAlpha() {
        MapFog fog = new MapFog();
        fog.markExteriorRendered(0, 0);
        fog.updatePlayerExterior(4096f, 4096f);
        int first = alpha(fog.exteriorFog(0, 0), 15, 15);
        fog.updatePlayerExterior(0f, 0f);
        assertEquals(first, alpha(fog.exteriorFog(0, 0), 15, 15));
    }

    // Cell decomposition at a negative position: TES (-4096,-4096) is
    // cell (-1,-1) centre (u = v = 0.5 by the ceil-minus-1 rule).
    @Test
    void negativeCellPaint() {
        MapFog fog = new MapFog();
        fog.markExteriorRendered(-1, -1);
        fog.updatePlayerExterior(-4096f, -4096f);
        assertEquals(4, alpha(fog.exteriorFog(-1, -1), 15, 15));
    }

    // Interior round trip (localmap.cpp:432-452 @ f4bec41) with a
    // north-marker angle: world -> map -> world returns the start.
    @Test
    void interiorRoundTrip() {
        MapFog fog = new MapFog();
        fog.setInteriorLayout("Addamasartus", -2000f, -1000f, 3000f, 4000f, 0.3f);
        float[] decomposed = fog.worldToInteriorMapPosition(1234f, 2345f);
        float[] back = fog.interiorMapToWorldPosition(decomposed[0], decomposed[1],
            (int) decomposed[2], (int) decomposed[3]);
        assertEquals(1234f, back[0], 0.01f);
        assertEquals(2345f, back[1], 0.01f);
        // Layout grid is {-1,-1,segsX,segsY} over padded bounds.
        assertEquals(-1, fog.interiorGrid()[0]);
        assertEquals(-1, fog.interiorGrid()[1]);
        assertTrue(fog.interiorGrid()[2] >= 1 && fog.interiorGrid()[3] >= 1);
    }

    // North angle from marker yaw (localmap.cpp:280-291 @ f4bec41):
    // north = (sin(rotZ), cos(rotZ)), angle = atan2(nx, ny) = rotZ.
    @Test
    void northAngleFromYaw() {
        assertEquals(0f, MapFog.northAngleFromMarkerYaw(0f), 0.0001f);
        assertEquals(1.2f, MapFog.northAngleFromMarkerYaw(1.2f), 0.0001f);
        assertEquals(-2.9f, MapFog.northAngleFromMarkerYaw(-2.9f), 0.0001f);
    }

    // Explored marking (windowmanagerimp.cpp:1126-1132 @ f4bec41):
    // first mark changes state, identical remark does not, and a new
    // name for the same cell updates the visited-location record.
    @Test
    void exploredMarking() {
        MapFog fog = new MapFog();
        assertTrue(fog.markExplored(-2, -9, "Seyda Neen"));
        assertFalse(fog.markExplored(-2, -9, "Seyda Neen"));
        assertTrue(fog.isExplored(-2, -9));
        assertEquals(1, fog.visitedLocations().size());
        assertTrue(fog.markExplored(-2, -9, ""));
        assertEquals(0, fog.visitedLocations().size());
        assertTrue(fog.markExplored(3, 4, ""));
        assertEquals(2, fog.exploredCells().size());
    }

    // Snapshot/restore round trip keeps fog bytes and explored cells.
    @Test
    void snapshotRoundTrip() {
        MapFog fog = new MapFog();
        fog.markExteriorRendered(0, 0);
        fog.updatePlayerExterior(4096f, 4096f);
        fog.markExplored(0, 0, "Balmora");
        fog.setInteriorLayout("Census Office", -500f, -500f, 1500f, 1500f, 0f);
        fog.markInteriorRendered(0, 0);
        fog.updatePlayerInterior(0f, 0f);

        MapFog.Snapshot snapshot = fog.snapshot();
        MapFog restored = new MapFog();
        restored.restore(snapshot);
        assertArrayEquals(fog.exteriorFog(0, 0), restored.exteriorFog(0, 0));
        assertEquals(fog.exploredCells(), restored.exploredCells());
        assertTrue(restored.isExplored(0, 0));
        // Interior fog survives under its cell id.
        restored.setInteriorLayout("Census Office", -500f, -500f, 1500f, 1500f, 0f);
        byte[] before = fog.interiorFog(0, 0);
        byte[] after = restored.interiorFog(0, 0);
        assertArrayEquals(before, after);
    }

    // Clear drops everything (localmap.cpp:106-110 @ f4bec41).
    @Test
    void clearDropsState() {
        MapFog fog = new MapFog();
        fog.markExteriorRendered(0, 0);
        fog.markExplored(0, 0, "X");
        fog.clear();
        assertEquals(0, fog.exteriorFogCellCount());
        assertEquals(0, fog.exploredCells().size());
    }
}
