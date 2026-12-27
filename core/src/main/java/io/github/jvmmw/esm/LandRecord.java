/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.esm;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * One outdoor cell’s heightfield from the ESM: 65×65 heights and a 16×16
 * grid of texture ids. A cell is 8192 units on a side. LandMesh turns this
 * into GPU layers.
 */
public final class LandRecord {
    public static final int SIZE = 65;
    public static final int NUM_VERTS = SIZE * SIZE;
    public static final int CELL_SIZE = 8192;
    public static final int HEIGHT_SCALE = 8;
    public static final float DEFAULT_HEIGHT = -2048f;
    public static final int TEXTURE_SIZE = 16;
    public static final int NUM_TEXTURES = TEXTURE_SIZE * TEXTURE_SIZE;
    /** OpenMW {@code Scene::mCellLoadingThreshold}. */
    public static final float CELL_LOADING_THRESHOLD = 1024f;
    /** WNAM grid side (loadland.hpp:102-103 sGlobalMapLodSizeSqrt @ f4bec41). */
    public static final int WNAM_SIZE = 9;
    public static final int NUM_WNAM = WNAM_SIZE * WNAM_SIZE;
    /** VNML payload size: one signed normal per vertex, xyz (landrecorddata.hpp:28-29 @ f4bec41). */
    public static final int NUM_NORMALS = NUM_VERTS * 3;
    /** VCLR payload size: one unsigned RGB color per vertex (landrecorddata.hpp:36-37 @ f4bec41). */
    public static final int NUM_COLORS = NUM_VERTS * 3;
    /** DATA flag: heights and normals present (loadland.hpp:71 @ f4bec41). */
    public static final int FLAG_HEIGHTS_NORMALS = 0x1;
    /** DATA flag: vertex colors present (loadland.hpp:72 @ f4bec41). */
    public static final int FLAG_COLORS = 0x2;
    /** DATA flag: textures present (loadland.hpp:73 @ f4bec41). */
    public static final int FLAG_TEXTURES = 0x4;

    public int gridX;
    public int gridY;
    /** DATA flags (loadland.cpp:74-76 @ f4bec41); 0 when the record carries none. Retained, never gated on. */
    public int flags;
    public final float[] heights = new float[NUM_VERTS];
    public final int[] textures = new int[NUM_TEXTURES];
    /** Signed worldmap colors, 9x9 (loadland.cpp:112-116 @ f4bec41); empty when the record carries none. */
    public byte[] wnam = new byte[0];
    /** Signed vertex normals, 65x65x3 (landrecorddata.hpp:28-29 @ f4bec41); null when VNML is absent or short. */
    public byte[] normals;
    /** Unsigned vertex colors, 65x65x3 (landrecorddata.hpp:36-37 @ f4bec41); null when VCLR is absent or short. Read elements with {@code & 0xFF}. */
    public byte[] colors;
    public float minHeight = DEFAULT_HEIGHT;
    public float maxHeight = DEFAULT_HEIGHT;

    public static LandRecord flat(int gridX, int gridY) {
        LandRecord land = new LandRecord();
        land.gridX = gridX;
        land.gridY = gridY;
        Arrays.fill(land.heights, DEFAULT_HEIGHT);
        return land;
    }

    public static int cellGrid(float tes) {
        return (int) Math.floor(tes / CELL_SIZE);
    }

    /**
     * OpenMW {@code Scene::getNewGridCenter}: stay on {@code cur} while Chebyshev
     * distance to that cell’s centre is {@code ≤ 4096 + 1024}.
     */
    public static int[] newGridCenter(float tesX, float tesY, int curX, int curY) {
        float cx = curX * (float) CELL_SIZE + CELL_SIZE / 2f;
        float cy = curY * (float) CELL_SIZE + CELL_SIZE / 2f;
        float dist = Math.max(Math.abs(cx - tesX), Math.abs(cy - tesY));
        if (dist <= CELL_SIZE / 2f + CELL_LOADING_THRESHOLD) {
            return new int[] {curX, curY};
        }
        return new int[] {cellGrid(tesX), cellGrid(tesY)};
    }

    public float height(int x, int y) {
        return heights[x + y * SIZE];
    }

    public int texture(int tx, int ty) {
        return textures[tx + ty * TEXTURE_SIZE];
    }

    public int uniqueVtex() {
        Set<Integer> ids = new HashSet<>();
        for (int t : textures) {
            ids.add(t);
        }
        return ids.size();
    }
}
