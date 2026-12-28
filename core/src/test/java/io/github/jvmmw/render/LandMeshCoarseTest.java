package io.github.jvmmw.render;

import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;

import io.github.jvmmw.esm.LandRecord;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Coarse far-land geometry (phase 63). No window: the CPU builders are pure
 * heightfield math, so sampled heights and the fine-edge seam are testable
 * headless against an independent full-resolution build.
 */
class LandMeshCoarseTest {
    private static LandRecord bumpy(int gx, int gy) {
        LandRecord land = LandRecord.flat(gx, gy);
        for (int y = 0; y < LandRecord.SIZE; y++) {
            for (int x = 0; x < LandRecord.SIZE; x++) {
                land.heights[x + y * LandRecord.SIZE] =
                    x * 1.7f + y * 0.31f + ((x * 31 + y * 17) % 7) * 11f;
            }
        }
        return land;
    }

    private static float vert(float[] buf, int vi, int comp) {
        return buf[vi * MeshGpu.STRIDE_FLOATS + comp];
    }

    @Test
    void fullBuildKeeps65Grid() {
        LandMesh.CpuMesh full = LandMesh.buildCpu(bumpy(3, -2), false, 0, null);
        assertEquals(65 * 65 * MeshGpu.STRIDE_FLOATS, full.interleaved.length);
        assertEquals(64 * 64 * 6, full.indices.length);
    }

    @Test
    void coarseSamplesFullHeightsAtStridePoints() {
        LandRecord land = bumpy(3, -2);
        LandMesh.CpuMesh full = LandMesh.buildCpu(land, false, 0, null);
        LandMesh.CpuMesh coarse = LandMesh.buildCpu(land, true, 0, null);
        assertEquals(17 * 17 * MeshGpu.STRIDE_FLOATS, coarse.interleaved.length);
        assertEquals(16 * 16 * 6, coarse.indices.length);
        for (int cy = 0; cy < 17; cy++) {
            for (int cx = 0; cx < 17; cx++) {
                int coarseVi = cy * 17 + cx;
                int fullVi = (cy * 4) * 65 + cx * 4;
                for (int comp = 0; comp < 3; comp++) {
                    assertEquals(vert(full.interleaved, fullVi, comp),
                        vert(coarse.interleaved, coarseVi, comp), 0f,
                        "comp " + comp + " at coarse " + cx + "," + cy);
                }
            }
        }
    }

    @Test
    void fineEastEdgeMatchesFullEastEdgeExactly() {
        LandRecord land = bumpy(3, -2);
        LandMesh.CpuMesh full = LandMesh.buildCpu(land, false, 0, null);
        LandMesh.CpuMesh coarse = LandMesh.buildCpu(land, true, LandMesh.EDGE_EAST, null);
        // 17x17 grid + 48 fine-only border verts on the east edge.
        assertEquals((17 * 17 + 48) * MeshGpu.STRIDE_FLOATS, coarse.interleaved.length);
        float edgeX = (land.gridX + 1) * (float) LandRecord.CELL_SIZE;
        // Coarse border verts at edgeX, in build order: grid stride rows plus appended
        // fine rows are not sorted, so key them by their y position instead.
        float[] byFineY = new float[65];
        boolean[] seen = new boolean[65];
        int nEdge = coarse.interleaved.length / MeshGpu.STRIDE_FLOATS;
        for (int vi = 0; vi < nEdge; vi++) {
            if (vert(coarse.interleaved, vi, 0) == edgeX) {
                int fy = Math.round(vert(coarse.interleaved, vi, 7) * 64f);
                assertFalse(seen[fy], "duplicate east border vert at fine y=" + fy);
                seen[fy] = true;
                byFineY[fy] = vert(coarse.interleaved, vi, 2);
            }
        }
        for (int fy = 0; fy < 65; fy++) {
            assertTrue(seen[fy], "missing east border vert at fine y=" + fy);
            int fullVi = fy * 65 + 64;
            assertEquals(vert(full.interleaved, fullVi, 0), edgeX, 0f);
            assertEquals(vert(full.interleaved, fullVi, 2), byFineY[fy], 0f,
                "height mismatch at fine y=" + fy);
        }
    }

    @Test
    void weightPackCoversBothChunksExactlyOnce() {
        java.util.List<String> layers = new java.util.ArrayList<>();
        for (int i = 0; i < 10; i++) {
            layers.add("tex" + i);
        }
        java.util.List<String> samples = new java.util.ArrayList<>();
        for (int t = 0; t < 17 * 17; t++) {
            samples.add(layers.get(t % 10));
        }
        LandMesh.WeightPack first = LandMesh.packWeights(samples, layers, 0);
        LandMesh.WeightPack second = LandMesh.packWeights(samples, layers, 8);
        for (int t = 0; t < samples.size(); t++) {
            int layer = t % 10;
            int sum = 0;
            for (int c = 0; c < 4; c++) {
                sum += first.low[t * 4 + c] & 0xff;
                sum += first.high[t * 4 + c] & 0xff;
                sum += second.low[t * 4 + c] & 0xff;
                sum += second.high[t * 4 + c] & 0xff;
            }
            assertEquals(255, sum, "texel " + t + " layer " + layer);
            // The single hot channel must be the layer's own channel in its chunk's pack.
            LandMesh.WeightPack pack = layer < 8 ? first : second;
            int local = layer % 8;
            byte[] img = local < 4 ? pack.low : pack.high;
            assertEquals((byte) 255, img[t * 4 + (local & 3)], "texel " + t);
        }
    }

    @org.junit.jupiter.api.Test
    void farMergerTransformsAndOffsets() {
        float[] verts = new float[3 * MeshGpu.STRIDE_FLOATS];
        // Triangle (0,0,0) (10,0,0) (0,10,0), unit-X normals, sentinel tail floats.
        float[][] pos = {{0, 0, 0}, {10, 0, 0}, {0, 10, 0}};
        for (int v = 0; v < 3; v++) {
            int o = v * MeshGpu.STRIDE_FLOATS;
            verts[o] = pos[v][0];
            verts[o + 1] = pos[v][1];
            verts[o + 2] = pos[v][2];
            verts[o + 3] = 1f;
            for (int a = 6; a < MeshGpu.STRIDE_FLOATS; a++) {
                verts[o + a] = 100f + a;
            }
        }
        short[] idx = {0, 1, 2};
        CellSceneBuilder.FarMerger merger = new CellSceneBuilder.FarMerger();
        Matrix4 shift = new Matrix4().setToTranslation(100f, 200f, 300f);
        assertTrue(merger.tryAppend(verts, idx, shift));
        assertEquals(3, merger.vertCount);
        int s = MeshGpu.STRIDE_FLOATS;
        assertEquals(100f, merger.verts[0], 1e-4f);
        assertEquals(200f, merger.verts[1], 1e-4f);
        assertEquals(300f, merger.verts[2], 1e-4f);
        assertEquals(1f, merger.verts[3], 1e-4f);
        assertEquals(106f, merger.verts[6], 1e-4f);
        // Second append under a 90-degree Z rotation: normals rotate, indices offset.
        Matrix4 rot = new Matrix4().setToRotation(new Vector3(0, 0, 1), 90f);
        assertTrue(merger.tryAppend(verts, idx, rot));
        assertEquals(6, merger.vertCount);
        assertEquals(0f, merger.verts[3 * s + 3], 1e-4f);
        assertEquals(1f, merger.verts[3 * s + 4], 1e-4f);
        assertEquals(3, merger.indices[3]);
        assertEquals(4, merger.indices[4]);
        assertEquals(5, merger.indices[5]);
    }

    @org.junit.jupiter.api.Test
    void farMergerSplitAndRange() {
        int total = 66000;
        float[] verts = new float[total * MeshGpu.STRIDE_FLOATS];
        short[] idx = {0, 1, 2, (short) 65000, (short) 65001, (short) 65002};
        CellSceneBuilder.FarMerger merger = new CellSceneBuilder.FarMerger();
        Matrix4 id = new Matrix4();
        org.junit.jupiter.api.Assertions.assertFalse(merger.tryAppend(verts, idx, id));
        merger.appendRange(verts, idx, id, 0, 65000, 3);
        assertEquals(65000, merger.vertCount);
        assertEquals(3, merger.indexCount);
        merger.reset();
        merger.appendRange(verts, idx, id, 65000, total, 3);
        assertEquals(1000, merger.vertCount);
        assertEquals(3, merger.indexCount);
        assertEquals(0, merger.indices[0]);
        assertEquals(1, merger.indices[1]);
        assertEquals(2, merger.indices[2]);
    }

    @org.junit.jupiter.api.Test
    void farStatSizeCullBoundary() {
        // 0.01 rule: kept at exactly 1% of distance, dropped below, kept at distance 0.
        org.junit.jupiter.api.Assertions.assertTrue(CellSceneBuilder.farStatKept(100f, 10000f));
        org.junit.jupiter.api.Assertions.assertFalse(CellSceneBuilder.farStatKept(99.9f, 10000f));
        org.junit.jupiter.api.Assertions.assertTrue(CellSceneBuilder.farStatKept(0f, 0f));
        org.junit.jupiter.api.Assertions.assertFalse(CellSceneBuilder.farStatKept(10f, 100000f));
    }

    @Test
    void cacheKeepsDetailClassesSeparate() {
        LandRecord land = bumpy(41, 40);
        assertFalse(LandMesh.ready(land, false, 0));
        assertFalse(LandMesh.ready(land, true, LandMesh.EDGE_WEST));
        LandMesh.prepare(land, true, LandMesh.EDGE_WEST, null);
        assertTrue(LandMesh.ready(land, true, LandMesh.EDGE_WEST));
        assertFalse(LandMesh.ready(land, false, 0));
        assertFalse(LandMesh.ready(land, true, 0));
        LandMesh.prepare(land, false, 0, null);
        assertTrue(LandMesh.ready(land, false, 0));
    }

    @Test
    void coarseTrianglesFaceUp() {
        LandMesh.CpuMesh coarse = LandMesh.buildCpu(bumpy(3, -2), true,
            LandMesh.EDGE_EAST | LandMesh.EDGE_SOUTH, null);
        for (int t = 0; t + 2 < coarse.indices.length; t += 3) {
            int a = coarse.indices[t];
            int b = coarse.indices[t + 1];
            int c = coarse.indices[t + 2];
            float ux = vert(coarse.interleaved, b, 0) - vert(coarse.interleaved, a, 0);
            float uy = vert(coarse.interleaved, b, 1) - vert(coarse.interleaved, a, 1);
            float vx = vert(coarse.interleaved, c, 0) - vert(coarse.interleaved, a, 0);
            float vy = vert(coarse.interleaved, c, 1) - vert(coarse.interleaved, a, 1);
            float cross = ux * vy - uy * vx;
            assertTrue(cross >= 0f, "down-facing tri " + (t / 3) + " cross=" + cross);
        }
    }
}
