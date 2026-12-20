package io.github.jvmmw.render;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Normals, heightfield grids, triangle dedupe, slope shading, tile map. */
class RecastMeshDebugTest {
    private static final float EPS = 1e-5f;

    private static RecastMeshDebug.TileInput tile(long generation, long revision, float[] vertices) {
        return new RecastMeshDebug.TileInput(0, 0, generation, revision,
            vertices, new int[] {0, 1, 2}, List.of(), 10f, 90f);
    }

    private static float[] flatTri(float z) {
        return new float[] {0, 0, z, 2, 0, z, 0, 2, z};
    }

    @Test
    void flatTriangleNormalIsUp() {
        // e0 = (2,0,0), e1 = (0,2,0); cross = (0*0-0*2, 0*0-2*0, 2*2-0*0) = (0,0,4) -> (0,0,1)
        float[] n = RecastMeshDebug.calculateNormals(flatTri(0), new int[] {0, 1, 2});
        assertEquals(3, n.length);
        assertEquals(0f, n[0], EPS);
        assertEquals(0f, n[1], EPS);
        assertEquals(1f, n[2], EPS);
    }

    @Test
    void degenerateTriangleKeepsZeroNormal() {
        // Collinear: e0=(1,0,0), e1=(2,0,0); cross = (0,0,0), length 0 stays zero.
        float[] verts = {0, 0, 0, 1, 0, 0, 2, 0, 0};
        float[] n = RecastMeshDebug.calculateNormals(verts, new int[] {0, 1, 2});
        assertEquals(0f, n[0], 0f);
        assertEquals(0f, n[1], 0f);
        assertEquals(0f, n[2], 0f);
    }

    @Test
    void heightfieldScaleIsCellOverSamplesMinusOne() {
        // 8192 / (65 - 1) = 8192 / 64 = 128
        assertEquals(128f, RecastMeshDebug.heightfieldScale(8192, 65), 0f);
    }

    @Test
    void heightfieldGridPositionsAndQuadSplit() {
        // cell (1,2) size 8192, scale 128, min (3,4), 2x2 samples heights 0,10,20,30.
        // x = 1*8192 + (3+ix)*128, y = 2*8192 + (4+iy)*128:
        // (8576,16896,0) (8704,16896,10) (8576,17024,20) (8704,17024,30)
        var hf = new RecastMeshDebug.HeightfieldInput(1, 2, 8192, 2, 3, 4, 65, 0f, 30f,
            new float[] {0, 10, 20, 30});
        RecastMeshDebug.RawMesh mesh = RecastMeshDebug.makeHeightfieldMesh(hf);
        assertArrayEquals(new float[] {
            8576, 16896, 0, 8704, 16896, 10, 8576, 17024, 20, 8704, 17024, 30}, mesh.vertices, EPS);
        // One quad split (a,b,c),(b,d,c) with a=0,b=1,c=2,d=3
        assertArrayEquals(new int[] {0, 1, 2, 1, 3, 2}, mesh.indices);
    }

    @Test
    void dedupeSortsUniqueAndIndexes() {
        // Soup tris: (0,0,0)(1,0,0)(0,1,0) and (1,0,0)(1,1,0)(0,1,0), shift (10,20,30).
        // Unique sorted: (0,0,0)=0 (0,1,0)=1 (1,0,0)=2 (1,1,0)=3
        float[] soup = {0, 0, 0, 1, 0, 0, 0, 1, 0, 1, 0, 0, 1, 1, 0, 0, 1, 0};
        RecastMeshDebug.RawMesh mesh = RecastMeshDebug.dedupeTriangles(soup, 10, 20, 30);
        assertArrayEquals(new float[] {
            10, 20, 30, 10, 21, 30, 11, 20, 30, 11, 21, 30}, mesh.vertices, EPS);
        // Tri0 corners -> 0,2,1 ; tri1 corners -> 2,3,1
        assertArrayEquals(new int[] {0, 2, 1, 2, 3, 1}, mesh.indices);
    }

    @Test
    void slopeFractionFlatToSteep() {
        // maxSlope 90deg: cos = 0, denom = 1 - 0 = 1
        // flat up=1: (1-1)/1 = 0 ; wall up=0: (1-0)/1 = 1 ; up=0.5: 0.5
        assertEquals(0f, RecastMeshDebug.slopeFraction(1f, 90f), EPS);
        assertEquals(1f, RecastMeshDebug.slopeFraction(0f, 90f), EPS);
        assertEquals(0.5f, RecastMeshDebug.slopeFraction(0.5f, 90f), EPS);
        // Down-facing folds by magnitude: |-1| -> 0
        assertEquals(0f, RecastMeshDebug.slopeFraction(-1f, 90f), EPS);
        // maxSlope 60deg: cos = 0.5, denom = 0.5; up=0 -> 1/0.5 = 2 clamped to 1
        assertEquals(1f, RecastMeshDebug.slopeFraction(0f, 60f), EPS);
        // up=0.75: (1-0.75)/0.5 = 0.5
        assertEquals(0.5f, RecastMeshDebug.slopeFraction(0.75f, 60f), EPS);
    }

    @Test
    void slopeColorRampGreenToRed() {
        // fraction 0: r=(int)(255*0)=0, g=(int)(255*1)=255 -> (0,1,0,1)
        assertArrayEquals(new float[] {0, 1, 0, 1}, RecastMeshDebug.slopeColor(0f), EPS);
        // fraction 1: r=255, g=0 -> (1,0,0,1)
        assertArrayEquals(new float[] {1, 0, 0, 1}, RecastMeshDebug.slopeColor(1f), EPS);
        // fraction 0.5: r=(int)(127.5)=127, g=(int)(127.5)=127 -> (127/255, 127/255, 0, 1)
        assertArrayEquals(new float[] {127 / 255f, 127 / 255f, 0, 1}, RecastMeshDebug.slopeColor(0.5f), EPS);
    }

    @Test
    void buildTileFlatDerivesNormalsUvsAndGreen() {
        // cellSize 10 -> texScale = 1/(10*10) = 0.01; maxSlope 90
        RecastMeshDebug.MeshData data = RecastMeshDebug.buildTile(
            flatTri(0), new int[] {0, 1, 2}, List.of(), 10f, 90f);
        assertArrayEquals(new int[] {0, 1, 2}, data.indices);
        // Normal (0,0,1); slope (1-1)/1 = 0 -> green (0,1,0,1)
        assertArrayEquals(new float[] {0, 0, 1}, data.normals, EPS);
        assertArrayEquals(new float[] {0f}, data.slopeFractions, EPS);
        assertArrayEquals(new float[] {0, 1, 0, 1}, data.triColors, EPS);
        assertEquals(0.01f, data.texScale, EPS);
        // UVs are (x*0.01, y*0.01): (0,0) (0.02,0) (0,0.02)
        assertArrayEquals(new float[] {0, 0, 0.02f, 0, 0, 0.02f}, data.uvs, EPS);
        assertEquals(90f, data.maxSlopeDegrees, 0f);
    }

    @Test
    void buildTileWallIsRed() {
        // Tri (0,0,0)(2,0,0)(0,0,2): e0=(2,0,0), e1=(0,0,2),
        // cross = (0*2-0*0, 0*0-2*2, 0) = (0,-4,0) -> (0,-1,0); up |nz| = 0 -> slope 1 -> red
        float[] verts = {0, 0, 0, 2, 0, 0, 0, 0, 2};
        RecastMeshDebug.MeshData data = RecastMeshDebug.buildTile(
            verts, new int[] {0, 1, 2}, List.of(), 10f, 90f);
        assertArrayEquals(new float[] {0, -1, 0}, data.normals, EPS);
        assertArrayEquals(new float[] {1f}, data.slopeFractions, EPS);
        assertArrayEquals(new float[] {1, 0, 0, 1}, data.triColors, EPS);
    }

    @Test
    void buildTileShiftsHeightfieldIndices() {
        // Base tri 3 verts + 2x2 heightfield 4 verts/6 indices shifted by 3.
        var hf = new RecastMeshDebug.HeightfieldInput(0, 0, 8192, 2, 0, 0, 65, 0f, 30f,
            new float[] {0, 10, 20, 30});
        RecastMeshDebug.MeshData data = RecastMeshDebug.buildTile(
            flatTri(0), new int[] {0, 1, 2}, List.of(hf), 10f, 90f);
        // 7 verts total; hf indices (0,1,2),(1,3,2) + 3 = (3,4,5),(4,6,5)
        assertEquals(21, data.vertices.length);
        assertArrayEquals(new int[] {0, 1, 2, 3, 4, 5, 4, 6, 5}, data.indices);
        // 3 tris -> 3 normals, 3 slope fractions
        assertEquals(9, data.normals.length);
        assertEquals(3, data.slopeFractions.length);
    }

    @Test
    void raggedArraysRejected() {
        assertThrows(IllegalArgumentException.class,
            () -> RecastMeshDebug.calculateNormals(new float[] {0, 0}, new int[] {0, 1, 2}));
        assertThrows(IllegalArgumentException.class,
            () -> RecastMeshDebug.dedupeTriangles(new float[] {0, 0, 0, 1, 0}, 0, 0, 0));
    }

    @Test
    void managerRebuildsOnlyOnVersionChange() {
        RecastMeshDebug debug = new RecastMeshDebug(false);
        // Disabled: update stores nothing.
        debug.update(List.of(tile(1, 0, flatTri(0))));
        assertEquals(0, debug.size());
        assertNull(debug.get(0, 0));

        debug.enable();
        debug.update(List.of(tile(1, 0, flatTri(0))));
        assertEquals(1, debug.size());
        RecastMeshDebug.MeshData first = debug.get(0, 0);

        // Same version, different verts: kept untouched.
        debug.update(List.of(tile(1, 0, flatTri(9))));
        assertSame(first, debug.get(0, 0));
        assertEquals(0f, debug.get(0, 0).vertices[2], 0f);

        // Revision bump: rebuilt.
        debug.update(List.of(tile(1, 1, flatTri(9))));
        assertNotSame(first, debug.get(0, 0));
        assertEquals(9f, debug.get(0, 0).vertices[2], EPS);

        // Generation bump also rebuilds; absent tile is dropped.
        debug.update(List.of(new RecastMeshDebug.TileInput(1, 0, 2, 1,
            flatTri(5), new int[] {0, 1, 2}, List.of(), 10f, 90f)));
        assertEquals(1, debug.size());
        assertNull(debug.get(0, 0));
        assertEquals(5f, debug.get(1, 0).vertices[2], EPS);

        debug.update(List.of());
        assertEquals(0, debug.size());

        debug.update(List.of(tile(3, 0, flatTri(0))));
        assertEquals(1, debug.size());
        debug.reset();
        assertEquals(0, debug.size());
    }

    @Test
    void toggleFlipsEnabled() {
        RecastMeshDebug debug = new RecastMeshDebug(true);
        // OpenMW hpp accessor at mwrender/recastmesh.hpp:39
        org.junit.jupiter.api.Assertions.assertTrue(debug.isEnabled());
        org.junit.jupiter.api.Assertions.assertFalse(debug.toggle());
        org.junit.jupiter.api.Assertions.assertFalse(debug.isEnabled());
        org.junit.jupiter.api.Assertions.assertTrue(debug.toggle());
    }
}
