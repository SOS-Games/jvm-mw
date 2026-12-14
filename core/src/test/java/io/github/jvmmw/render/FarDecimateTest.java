package io.github.jvmmw.render;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Vertex clustering on synthetic far-chunk arrays. No GL. */
class FarDecimateTest {
    private static final int STRIDE = MeshGpu.STRIDE_FLOATS;

    private static float[] vert(float x, float y, float z, float nx, float ny, float nz) {
        float[] v = new float[STRIDE];
        v[0] = x;
        v[1] = y;
        v[2] = z;
        v[3] = nx;
        v[4] = ny;
        v[5] = nz;
        return v;
    }

    private static float[] join(float[]... verts) {
        float[] out = new float[verts.length * STRIDE];
        for (int i = 0; i < verts.length; i++) {
            System.arraycopy(verts[i], 0, out, i * STRIDE, STRIDE);
        }
        return out;
    }

    @Test
    void gridZeroPassesThroughUnchanged() {
        float[] verts = join(vert(0, 0, 0, 0, 1, 0), vert(10, 0, 0, 0, 1, 0), vert(0, 10, 0, 0, 1, 0));
        short[] indices = {0, 1, 2};
        FarDecimate.Result r = FarDecimate.decimate(verts, indices, STRIDE, 0f);
        assertSame(verts, r.verts);
        assertSame(indices, r.indices);
        assertEquals(1, r.trisBefore);
        assertEquals(1, r.trisAfter);
    }

    @Test
    void nearbyVerticesMergeAndAveragedNormalsNormalize() {
        // A and B share a 24-unit cell; C is its own cell. Normal of A is +x by
        // 2, B is +y by 2, so the survivor normal is the normalized diagonal.
        float[] verts = join(
            vert(1, 1, 1, 2, 0, 0),
            vert(5, 5, 5, 0, 2, 0),
            vert(100, 0, 0, 0, 0, 1));
        short[] indices = {0, 1, 2};
        FarDecimate.Result r = FarDecimate.decimate(verts, indices, STRIDE, 24f);
        assertEquals(2, r.verts.length / STRIDE);
        float diag = (float) (1 / Math.sqrt(2));
        assertEquals(diag, r.verts[3], 1e-5f);
        assertEquals(diag, r.verts[4], 1e-5f);
        assertEquals(0f, r.verts[5], 1e-5f);
        // The only triangle used both merged vertices, so it drops out.
        assertEquals(1, r.trisBefore);
        assertEquals(0, r.trisAfter);
    }

    @Test
    void distinctCellsKeepTrianglesAndRemapIndices() {
        float[] verts = join(
            vert(1, 1, 1, 0, 1, 0),
            vert(5, 5, 5, 0, 1, 0),
            vert(100, 0, 0, 0, 1, 0),
            vert(0, 100, 0, 0, 1, 0));
        short[] indices = {0, 2, 3, 1, 3, 2};
        FarDecimate.Result r = FarDecimate.decimate(verts, indices, STRIDE, 24f);
        assertEquals(2, r.trisAfter);
        assertEquals(3, r.verts.length / STRIDE);
        // Survivor order is first-seen: A(0), C(2)->1, D(3)->2. Second triangle
        // referenced merged B, so it now reads 0,2,1.
        assertArrayEquals(new short[] {0, 1, 2, 0, 2, 1}, r.indices);
        for (short index : r.indices) {
            assertTrue(index >= 0 && index < 3);
        }
    }
}
