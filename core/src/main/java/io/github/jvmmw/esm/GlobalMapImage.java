package io.github.jvmmw.esm;

import java.util.function.Function;

/**
 * CPU-built world-map pictures (mwrender/globalmap.cpp @ f4bec41):
 * the base image paints each cell from its 9x9 WNAM colors through
 * the palette LUT (CreateMapWorkItem, globalmap.cpp:142-215), and
 * the overlay stamps explored cells' local-map pictures over it
 * (exploreCell, globalmap.cpp:394-411), masked to land texels.
 * Images here are row-major ARGB with row 0 at the north edge,
 * matching a libGDX Pixmap.
 */
public final class GlobalMapImage {
    /** settings-default.cfg:164 @ f4bec41 (global map cell size). */
    public static final int CELL_SIZE = 18;

    /** Exterior cell bounds (globalmap.cpp:270-282 @ f4bec41). */
    public record Bounds(int minX, int maxX, int minY, int maxY, int cellSize) {
        public Bounds(int minX, int maxX, int minY, int maxY) {
            this(minX, maxX, minY, maxY, CELL_SIZE);
        }

        public int widthCells() {
            return maxX - minX + 1;
        }

        public int heightCells() {
            return maxY - minY + 1;
        }

        public int width() {
            return widthCells() * cellSize;
        }

        public int height() {
            return heightCells() * cellSize;
        }

        public boolean contains(int gx, int gy) {
            return gx >= minX && gx <= maxX && gy >= minY && gy <= maxY;
        }
    }

    private GlobalMapImage() {
    }

    /** Bounds over the given {gx, gy} exterior cells, or null when empty. */
    public static Bounds boundsOf(int[][] cells) {
        return boundsOf(cells, CELL_SIZE);
    }

    /** Bounds at an explicit global-map cell size, or null when empty. */
    public static Bounds boundsOf(int[][] cells, int cellSize) {
        if (cells == null || cells.length == 0) {
            return null;
        }
        int minX = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int minY = Integer.MAX_VALUE;
        int maxY = Integer.MIN_VALUE;
        for (int[] cell : cells) {
            minX = Math.min(minX, cell[0]);
            maxX = Math.max(maxX, cell[0]);
            minY = Math.min(minY, cell[1]);
            maxY = Math.max(maxY, cell[1]);
        }
        return new Bounds(minX, maxX, minY, maxY, Math.max(1, cellSize));
    }

    public static long cellKey(int gx, int gy) {
        return ((long) gx << 32) | (gy & 0xFFFFFFFFL);
    }

    /**
     * Base image texel for one cell-local texel
     * (globalmap.cpp:156-179 @ f4bec41): nearest WNAM grid point
     * {@code (cellX * 9) / cellSize}, LUT index wnam + 128, no-land
     * cells fall back to index 0.
     */
    public static int lutIndexFor(byte[] wnam, int cellX, int cellY) {
        return lutIndexFor(wnam, cellX, cellY, CELL_SIZE);
    }

    public static int lutIndexFor(byte[] wnam, int cellX, int cellY, int cellSize) {
        if (wnam == null || wnam.length < LandRecord.NUM_WNAM) {
            return 0;
        }
        int vertexX = (cellX * LandRecord.WNAM_SIZE) / cellSize;
        int vertexY = (cellY * LandRecord.WNAM_SIZE) / cellSize;
        return wnam[vertexY * LandRecord.WNAM_SIZE + vertexX] + 128;
    }

    /** Land mask texel (globalmap.cpp:178 @ f4bec41): lutIndex &gt;= 128. */
    public static boolean isLand(byte[] wnam, int cellX, int cellY) {
        return lutIndexFor(wnam, cellX, cellY) >= 128;
    }

    public static boolean isLand(byte[] wnam, int cellX, int cellY, int cellSize) {
        return lutIndexFor(wnam, cellX, cellY, cellSize) >= 128;
    }

    /**
     * Base ARGB image (row 0 = north) from per-cell LAND records;
     * {@code landByCell} maps packed cell key (see {@link #cellKey})
     * to the record, or null.
     */
    public static int[] buildBase(Bounds bounds, Function<Long, LandRecord> landByCell) {
        int cellSize = bounds.cellSize();
        int[] image = new int[bounds.width() * bounds.height()];
        for (int gy = bounds.minY(); gy <= bounds.maxY(); gy++) {
            for (int gx = bounds.minX(); gx <= bounds.maxX(); gx++) {
                LandRecord land = landByCell == null ? null : landByCell.apply(cellKey(gx, gy));
                byte[] wnam = land == null ? null : land.wnam;
                for (int cellY = 0; cellY < cellSize; cellY++) {
                    int pixY = (bounds.maxY() - gy) * cellSize + (cellSize - 1 - cellY);
                    for (int cellX = 0; cellX < cellSize; cellX++) {
                        int pixX = (gx - bounds.minX()) * cellSize + cellX;
                        int lutIndex = lutIndexFor(wnam, cellX, cellY, cellSize);
                        image[pixY * bounds.width() + pixX] = GlobalMapPalette.ARGB[lutIndex];
                    }
                }
            }
        }
        return image;
    }

    /** Land mask over the base image (row 0 = north), same layout. */
    public static boolean[] buildLandMask(Bounds bounds, Function<Long, LandRecord> landByCell) {
        int cellSize = bounds.cellSize();
        boolean[] mask = new boolean[bounds.width() * bounds.height()];
        for (int gy = bounds.minY(); gy <= bounds.maxY(); gy++) {
            for (int gx = bounds.minX(); gx <= bounds.maxX(); gx++) {
                LandRecord land = landByCell == null ? null : landByCell.apply(cellKey(gx, gy));
                byte[] wnam = land == null ? null : land.wnam;
                for (int cellY = 0; cellY < cellSize; cellY++) {
                    int pixY = (bounds.maxY() - gy) * cellSize + (cellSize - 1 - cellY);
                    for (int cellX = 0; cellX < cellSize; cellX++) {
                        int pixX = (gx - bounds.minX()) * cellSize + cellX;
                        mask[pixY * bounds.width() + pixX] = isLand(wnam, cellX, cellY, cellSize);
                    }
                }
            }
        }
        return mask;
    }

    /**
     * Stamp one explored cell's local-map picture (square
     * {@code srcRes} ARGB, row 0 = north) into the overlay at the
     * cell's rect, box-downscaled to CELL_SIZE and alpha-masked to
     * land texels (exploreCell + the alpha-textured quad,
     * globalmap.cpp:369-384, 394-411 @ f4bec41). Cells outside the
     * bounds or without a picture are skipped.
     */
    public static void stampCell(int[] overlay, Bounds bounds, boolean[] landMask,
                                 int gx, int gy, int[] cellArgb, int srcRes) {
        if (overlay == null || cellArgb == null || bounds == null || !bounds.contains(gx, gy)) {
            return;
        }
        int cellSize = bounds.cellSize();
        int originX = (gx - bounds.minX()) * cellSize;
        int originY = (bounds.maxY() - gy) * cellSize;
        for (int cy = 0; cy < cellSize; cy++) {
            int srcY0 = cy * srcRes / cellSize;
            int srcY1 = Math.max(srcY0 + 1, (cy + 1) * srcRes / cellSize);
            for (int cx = 0; cx < cellSize; cx++) {
                int dst = (originY + cy) * bounds.width() + originX + cx;
                if (landMask != null && !landMask[dst]) {
                    continue;
                }
                int srcX0 = cx * srcRes / cellSize;
                int srcX1 = Math.max(srcX0 + 1, (cx + 1) * srcRes / cellSize);
                long sumA = 0;
                long sumR = 0;
                long sumG = 0;
                long sumB = 0;
                int count = 0;
                for (int sy = srcY0; sy < srcY1 && sy < srcRes; sy++) {
                    for (int sx = srcX0; sx < srcX1 && sx < srcRes; sx++) {
                        int px = cellArgb[sy * srcRes + sx];
                        sumA += px >>> 24;
                        sumR += (px >>> 16) & 0xFF;
                        sumG += (px >>> 8) & 0xFF;
                        sumB += px & 0xFF;
                        count++;
                    }
                }
                if (count == 0) {
                    continue;
                }
                int argb = ((int) (sumA / count) << 24)
                    | ((int) (sumR / count) << 16)
                    | ((int) (sumG / count) << 8)
                    | (int) (sumB / count);
                overlay[dst] = argb;
            }
        }
    }
}
