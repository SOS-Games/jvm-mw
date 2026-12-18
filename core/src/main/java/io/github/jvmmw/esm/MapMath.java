package io.github.jvmmw.esm;

/**
 * Pure map transforms from mapwindow.cpp: cell-grid to widget pixels
 * (LocalMapBase), exterior world decomposition, global-map image
 * space, aggregated marker size and coords, viewing-distance clamp,
 * and zoom/pan offset math. Interior cell decomposition needs the
 * local-map render target, so callers supply normalized cell
 * coordinates directly. Rects are {left, top, right, bottom} and
 * coords are {left, top, width, height}, matching MyGUI IntRect and
 * IntCoord.
 */
public final class MapMath {
    /** constants.hpp:25 @ f4bec41 (CellSizeInUnits). */
    public static final int CELL_SIZE_IN_UNITS = 8192;
    /** constants.hpp:29 @ f4bec41 (CellGridRadius). */
    public static final int CELL_GRID_RADIUS = 1;
    /** mapwindow.cpp:42 @ f4bec41 (zoom speed). */
    public static final float ZOOM_SPEED = 1.08f;

    /** A marker decomposed to cell, normalized position, and pixels. */
    public record MarkerPosition(int cellX, int cellY, float nx, float ny, int pixelX, int pixelY) {
    }

    private MapMath() {
    }

    // mapwindow.cpp:87-90 @ f4bec41 (createRect).
    public static int[] createRect(int centerX, int centerY, int radius) {
        return new int[] {centerX - radius, centerY - radius, centerX + radius, centerY + radius};
    }

    /** Rect width, right - left (mapwindow.cpp:227 uses width() + 1). */
    public static int rectWidth(int[] rect) {
        return rect[2] - rect[0];
    }

    /** Rect height, bottom - top. */
    public static int rectHeight(int[] rect) {
        return rect[3] - rect[1];
    }

    // mapwindow.cpp:92-102 @ f4bec41 (getLocalViewingDistance): zoom
    // or distant terrain off pins the radius at CellGridRadius;
    // otherwise the camera distance in cells clamps into
    // [CellGridRadius, maxLocalViewingDistance].
    public static int localViewingDistance(float cameraViewingDistance, int maxLocalViewingDistance,
                                           boolean allowZooming, boolean distantTerrain) {
        if (!allowZooming) {
            return CELL_GRID_RADIUS;
        }
        if (!distantTerrain) {
            return CELL_GRID_RADIUS;
        }
        int viewingDistanceInCells = (int) (cameraViewingDistance / CELL_SIZE_IN_UNITS);
        return Math.max(CELL_GRID_RADIUS, Math.min(viewingDistanceInCells, maxLocalViewingDistance));
    }

    // mapwindow.cpp:111-114 @ f4bec41 (setCanvasSize helper).
    public static int[] canvasSize(int[] grid, int widgetSize) {
        return new int[] {widgetSize * (rectWidth(grid) + 1), widgetSize * (rectHeight(grid) + 1)};
    }

    // mapwindow.cpp:253-259 @ f4bec41 (LocalMapBase::getPosition):
    // normalized cell coords to widget pixels. std::round rounds
    // halves away from zero.
    public static int[] getPosition(int cellX, int cellY, float nx, float ny,
                                    int gridLeft, int gridBottom, int widgetSize) {
        return new int[] {
            stdRound((nx + cellX - gridLeft) * widgetSize),
            stdRound((ny - cellY + gridBottom) * widgetSize)
        };
    }

    /** Marker position from supplied normalized cell coordinates. */
    public static MarkerPosition markerPosition(int cellX, int cellY, float nx, float ny,
                                                int gridLeft, int gridBottom, int widgetSize) {
        int[] pixel = getPosition(cellX, cellY, nx, ny, gridLeft, gridBottom, widgetSize);
        return new MarkerPosition(cellX, cellY, nx, ny, pixel[0], pixel[1]);
    }

    // mapwindow.cpp:261-285 @ f4bec41 (getMarkerPosition, exterior
    // arm) with util.hpp:29-34 (floor division into cells). Image
    // space is -Y up, cells are Y up, hence nY = 1 - fraction.
    public static MarkerPosition exteriorMarkerPosition(float worldX, float worldY,
                                                        int gridLeft, int gridBottom, int widgetSize) {
        int cellX = (int) Math.floor(worldX / CELL_SIZE_IN_UNITS);
        int cellY = (int) Math.floor(worldY / CELL_SIZE_IN_UNITS);
        float nx = (worldX - CELL_SIZE_IN_UNITS * cellX) / CELL_SIZE_IN_UNITS;
        float ny = 1f - (worldY - CELL_SIZE_IN_UNITS * cellY) / CELL_SIZE_IN_UNITS;
        return markerPosition(cellX, cellY, nx, ny, gridLeft, gridBottom, widgetSize);
    }

    // mapwindow.cpp:287-293 @ f4bec41 (getMarkerCoordinates):
    // integer half-size centering (markerSize / 2 on the unsigned
    // short). Takes an exterior world position.
    public static int[] markerCoordinates(float worldX, float worldY, int markerSize,
                                          int gridLeft, int gridBottom, int widgetSize) {
        MarkerPosition position = exteriorMarkerPosition(worldX, worldY, gridLeft, gridBottom, widgetSize);
        int halfMarkerSize = markerSize / 2;
        return new int[] {position.pixelX() - halfMarkerSize, position.pixelY() - halfMarkerSize,
            markerSize, markerSize};
    }

    // mapwindow.cpp:322-328 @ f4bec41 (updateMarkerCoordinates):
    // recentering an already-decomposed marker.
    public static int[] markerCoordinates(MarkerPosition position, int markerSize) {
        return new int[] {position.pixelX() - markerSize / 2, position.pixelY() - markerSize / 2,
            markerSize, markerSize};
    }

    // globalmap.cpp:306-311 @ f4bec41 (worldPosToImageSpace) with
    // mapwindow.cpp:1212-1217 (worldPosToGlobalMapImageSpace): the
    // unzoomed image position times the global zoom. Cell bounds and
    // image size come from the global map render target.
    public static float[] worldPosToGlobalMapImageSpace(float worldX, float worldY, float zoom,
                                                        int minCellX, int minCellY, int maxCellX, int maxCellY,
                                                        int imageWidth, int imageHeight) {
        float imageX = (worldX / CELL_SIZE_IN_UNITS - minCellX) / (maxCellX - minCellX + 1) * imageWidth;
        float imageY = (1f - (worldY / CELL_SIZE_IN_UNITS - minCellY) / (maxCellY - minCellY + 1)) * imageHeight;
        return new float[] {imageX * zoom, imageY * zoom};
    }

    // mapwindow.cpp:1196-1202 @ f4bec41 (getMarkerSize). Below zoom 1
    // the size grows with sqrt(weight) so aggregated markers stay
    // visible; at zoom 1 and above only weight-0 originals show.
    public static float getMarkerSize(int aggregatedWeight, float globalMapZoom) {
        float markerSize = 12f * globalMapZoom;
        if (globalMapZoom < 1f) {
            return (float) (markerSize * Math.sqrt(aggregatedWeight));
        }
        return aggregatedWeight != 0 ? 0f : markerSize;
    }

    // mapwindow.cpp:1088-1098 @ f4bec41 (createMarkerCoords): the
    // cell center (x + 0.5, y + 0.5) in world units, to image space,
    // centered by half the marker size with truncating casts.
    public static int[] createMarkerCoords(float cellX, float cellY, float aggregatedWeight, float zoom,
                                           int minCellX, int minCellY, int maxCellX, int maxCellY,
                                           int imageWidth, int imageHeight) {
        float[] world = worldPosToGlobalMapImageSpace((cellX + 0.5f) * CELL_SIZE_IN_UNITS,
            (cellY + 0.5f) * CELL_SIZE_IN_UNITS, zoom, minCellX, minCellY, maxCellX, maxCellY,
            imageWidth, imageHeight);
        float markerSize = getMarkerSize((int) aggregatedWeight, zoom);
        float halfMarkerSize = markerSize / 2.0f;
        return new int[] {(int) (world[0] - halfMarkerSize), (int) (world[1] - halfMarkerSize),
            (int) markerSize, (int) markerSize};
    }

    // mapwindow.cpp:945-947 @ f4bec41 (onMapZoomed): wheel sign to
    // zoom factor. rel == 0 counts as zoom in.
    public static float zoomFactor(int rel) {
        boolean zoomOut = rel < 0;
        return zoomOut ? 1f / ZOOM_SPEED : ZOOM_SPEED;
    }

    // mapwindow.cpp:1007-1017 @ f4bec41 (zoomOnCursor): the view
    // offset rescales around the cursor so the cursor point stays
    // fixed. Returns {offsetX, offsetY}.
    public static int[] zoomedViewOffset(int viewOffsetX, int viewOffsetY, int cursorX, int cursorY,
                                         float speedDiff) {
        int centerX = viewOffsetX - cursorX;
        int centerY = viewOffsetY - cursorY;
        return new int[] {stdRound(centerX * speedDiff) + cursorX, stdRound(centerY * speedDiff) + cursorY};
    }

    // mapwindow.cpp:1235-1251 @ f4bec41 (onMouseDrag): the view
    // offset follows the drag delta.
    public static int[] draggedViewOffset(int viewOffsetX, int viewOffsetY, int lastX, int lastY,
                                          int x, int y) {
        return new int[] {viewOffsetX + (x - lastX), viewOffsetY + (y - lastY)};
    }

    // std::round: halves away from zero (mapwindow.cpp:257 @ f4bec41).
    private static int stdRound(float value) {
        return (int) (value >= 0f ? Math.floor(value + 0.5f) : Math.ceil(value - 0.5f));
    }
}
