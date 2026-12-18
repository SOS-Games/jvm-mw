package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** Map transforms: local pixels, exterior split, global image space, marker size, clamps, zoom. */
class MapMathTest {
    // mapwindow.cpp:87-90, 111-114, 253-259 @ f4bec41. Grid for
    // center (0,0) radius 1 is left -1, bottom 1; widget 256.
    @Test
    void localPosition() {
        int[] grid = MapMath.createRect(0, 0, 1);
        assertArrayEquals(new int[] {-1, -1, 1, 1}, grid);
        assertEquals(2, MapMath.rectWidth(grid));
        assertArrayEquals(new int[] {768, 768}, MapMath.canvasSize(grid, 256));
        // (0 + 0 - (-1)) * 256 = 256; (0.5 - 0 + 1) * 256 = 384.
        assertArrayEquals(new int[] {256, 384}, MapMath.getPosition(0, 0, 0f, 0.5f, -1, 1, 256));
        // (0 + 1 + 1) * 256 = 512; (1 + 1 + 1) * 256 = 768.
        assertArrayEquals(new int[] {512, 768}, MapMath.getPosition(1, -1, 0f, 1f, -1, 1, 256));
    }

    // mapwindow.cpp:261-293 @ f4bec41: floor into cells, nX fraction,
    // nY flipped. World (20480, 4096) is cell (2,0) at (0.5, 0.5):
    // pixel ((0.5+2+1)*256, (0.5-0+1)*256) = (896, 384).
    @Test
    void exteriorMarkerPositionAndCentering() {
        MapMath.MarkerPosition position = MapMath.exteriorMarkerPosition(20480f, 4096f, -1, 1, 256);
        assertEquals(2, position.cellX());
        assertEquals(0, position.cellY());
        assertEquals(0.5f, position.nx(), 0.0001f);
        assertEquals(0.5f, position.ny(), 0.0001f);
        assertEquals(896, position.pixelX());
        assertEquals(384, position.pixelY());
        // Half-size 16/2 = 8: (896-8, 384-8).
        assertArrayEquals(new int[] {888, 376, 16, 16},
            MapMath.markerCoordinates(20480f, 4096f, 16, -1, 1, 256));
        assertArrayEquals(new int[] {888, 376, 16, 16},
            MapMath.markerCoordinates(position, 16));
        // Odd size 7: integer half 3.
        assertArrayEquals(new int[] {893, 381, 7, 7},
            MapMath.markerCoordinates(position, 7));
        // Negative world floors into cell -1.
        MapMath.MarkerPosition negative = MapMath.exteriorMarkerPosition(-1f, -1f, -1, 1, 256);
        assertEquals(-1, negative.cellX());
        assertEquals(-1, negative.cellY());
    }

    // globalmap.cpp:306-311 with mapwindow.cpp:1212-1217 @ f4bec41.
    // Bounds cells x[-4,2] (7 wide), y[-6,4] (11 tall), image
    // 700x1100: world (0,0) -> x (0+4)/7*700 = 400;
    // y (1 - (0+6)/11) * 1100 = 500. Zoom 2 doubles both.
    @Test
    void globalImageSpace() {
        float[] point = MapMath.worldPosToGlobalMapImageSpace(0f, 0f, 1f, -4, -6, 2, 4, 700, 1100);
        assertEquals(400f, point[0], 0.001f);
        assertEquals(500f, point[1], 0.001f);
        float[] zoomed = MapMath.worldPosToGlobalMapImageSpace(0f, 0f, 2f, -4, -6, 2, 4, 700, 1100);
        assertEquals(800f, zoomed[0], 0.001f);
        assertEquals(1000f, zoomed[1], 0.001f);
    }

    // mapwindow.cpp:1196-1202 @ f4bec41: 12 * zoom base; below zoom 1
    // scaled by sqrt(weight); at zoom >= 1 only weight 0 shows.
    @Test
    void markerSizeMonotonic() {
        assertEquals(6f, MapMath.getMarkerSize(1, 0.5f), 0.001f);
        assertEquals(12f, MapMath.getMarkerSize(4, 0.5f), 0.001f);
        assertEquals(18f, MapMath.getMarkerSize(9, 0.5f), 0.001f);
        assertEquals(12f, MapMath.getMarkerSize(0, 1f), 0.001f);
        assertEquals(0f, MapMath.getMarkerSize(3, 1f), 0.001f);
        assertEquals(24f, MapMath.getMarkerSize(0, 2f), 0.001f);
        assertEquals(0f, MapMath.getMarkerSize(3, 2f), 0.001f);
    }

    // mapwindow.cpp:1088-1098 @ f4bec41: cell (0,0) center world
    // (4096, 4096) -> image ((0.5+4)/7*700, (1-(0.5+6)/11)*1100)
    // = (450, 450); size 12, half 6 -> (444, 444, 12, 12).
    @Test
    void createMarkerCoords() {
        assertArrayEquals(new int[] {444, 444, 12, 12},
            MapMath.createMarkerCoords(0f, 0f, 0f, 1f, -4, -6, 2, 4, 700, 1100));
    }

    // mapwindow.cpp:92-102 @ f4bec41: radius 1 unless zooming and
    // distant terrain are both on; then camera cells clamp [1, max].
    @Test
    void viewingDistanceClamp() {
        assertEquals(1, MapMath.localViewingDistance(24576f, 5, false, true));
        assertEquals(1, MapMath.localViewingDistance(24576f, 5, true, false));
        // 24576 / 8192 = 3 cells.
        assertEquals(3, MapMath.localViewingDistance(24576f, 5, true, true));
        assertEquals(5, MapMath.localViewingDistance(819200f, 5, true, true));
        // (int)(100 / 8192) = 0, clamped up to the radius.
        assertEquals(1, MapMath.localViewingDistance(100f, 5, true, true));
    }

    // mapwindow.cpp:42, 945-947, 1007-1017, 1235-1251 @ f4bec41.
    @Test
    void zoomAndPan() {
        assertEquals(1.08f, MapMath.zoomFactor(1), 0.0001f);
        assertEquals(1.08f, MapMath.zoomFactor(0), 0.0001f);
        assertEquals(1f / 1.08f, MapMath.zoomFactor(-1), 0.0001f);
        // Center (100-50) = 50; round(50 * 2) + 50 = 150.
        assertArrayEquals(new int[] {150, 150}, MapMath.zoomedViewOffset(100, 100, 50, 50, 2f));
        // round(50 * 0.5) + 50 = 75.
        assertArrayEquals(new int[] {75, 75}, MapMath.zoomedViewOffset(100, 100, 50, 50, 0.5f));
        // Center -50 (view 0, cursor 50): round(-25) + 50 = 25.
        assertArrayEquals(new int[] {25, 25}, MapMath.zoomedViewOffset(0, 0, 50, 50, 0.5f));
        assertArrayEquals(new int[] {115, 95}, MapMath.draggedViewOffset(100, 100, 10, 10, 25, 5));
    }
}
