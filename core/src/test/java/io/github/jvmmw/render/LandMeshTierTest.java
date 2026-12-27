package io.github.jvmmw.render;

import io.github.jvmmw.esm.LandRecord;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Second coarse land tier (stride 8, fps lever 4 / batch BD W2): slot codec
 * v2, pure ring selection, and stride-8 geometry against independent
 * full-resolution builds. Headless: CPU builders are pure heightfield math.
 * No GL or frame-rate claims; visual/pop validation is owed separately.
 */
class LandMeshTierTest {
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
    void tierStrides() {
        assertEquals(1, LandMesh.Tier.FINE.stride);
        assertEquals(4, LandMesh.Tier.COARSE4.stride);
        assertEquals(LandMesh.COARSE_STRIDE, LandMesh.Tier.COARSE4.stride);
        assertEquals(8, LandMesh.Tier.COARSE8.stride);
        assertEquals(LandMesh.COARSE8_STRIDE, LandMesh.Tier.COARSE8.stride);
    }

    @Test
    void slotRoundTripsAllTiers() {
        for (LandMesh.Tier tier : LandMesh.Tier.values()) {
            for (int fe = 0; fe < 16; fe++) {
                int slot = LandMesh.slotFor(tier, fe);
                assertEquals(tier, LandMesh.tierOfSlot(slot), "tier of slot " + slot);
                int wantFe = tier == LandMesh.Tier.FINE ? 0 : fe;
                assertEquals(wantFe, LandMesh.fineEdgesOfSlot(slot),
                    "fineEdges of slot " + slot);
            }
        }
        // Fine-edge bits above bit 3 are masked, as v1 masked them.
        assertEquals(LandMesh.slotFor(LandMesh.Tier.COARSE8, 0x1f),
            LandMesh.slotFor(LandMesh.Tier.COARSE8, 15));
    }

    @Test
    void v1CodepointsDecodeIdentically() {
        // V1 encoding: slot(false, _) == 0, slot(true, fe) == 16 + (fe & 15).
        for (int fe = 0; fe < 16; fe++) {
            assertEquals(0, LandMesh.slotFor(LandMesh.Tier.FINE, fe));
            assertEquals(16 + fe, LandMesh.slotFor(LandMesh.Tier.COARSE4, fe));
        }
        assertEquals(LandMesh.Tier.FINE, LandMesh.tierOfSlot(0));
        assertEquals(0, LandMesh.fineEdgesOfSlot(0));
        for (int fe = 0; fe < 16; fe++) {
            assertEquals(LandMesh.Tier.COARSE4, LandMesh.tierOfSlot(16 + fe));
            assertEquals(fe, LandMesh.fineEdgesOfSlot(16 + fe));
        }
        // V2 codepoints sit above every v1 slot and do not alias them.
        for (int fe = 0; fe < 16; fe++) {
            assertEquals(32 + fe, LandMesh.slotFor(LandMesh.Tier.COARSE8, fe));
            assertEquals(LandMesh.Tier.COARSE8, LandMesh.tierOfSlot(32 + fe));
            assertEquals(fe, LandMesh.fineEdgesOfSlot(32 + fe));
        }
    }

    @Test
    void unknownSlotsFailOpenToFine() {
        int[] bad = {1, 2, 7, 15, 48, 49, 1000, Integer.MAX_VALUE, -1, Integer.MIN_VALUE};
        for (int slot : bad) {
            assertEquals(LandMesh.Tier.FINE, LandMesh.tierOfSlot(slot), "slot " + slot);
            assertEquals(0, LandMesh.fineEdgesOfSlot(slot), "slot " + slot);
        }
        assertEquals(0, LandMesh.slotFor(null, 9));
    }

    @Test
    void selectionBoundaries() {
        // Radius 5: fine through 6, coarse-4 at 7..10, coarse-8 from 11.
        assertEquals(LandMesh.Tier.FINE, LandMesh.tierForChebyshev(0, 5));
        assertEquals(LandMesh.Tier.FINE, LandMesh.tierForChebyshev(6, 5));
        assertEquals(LandMesh.Tier.COARSE4, LandMesh.tierForChebyshev(7, 5));
        assertEquals(LandMesh.Tier.COARSE4, LandMesh.tierForChebyshev(10, 5));
        assertEquals(LandMesh.Tier.COARSE8, LandMesh.tierForChebyshev(11, 5));
        assertEquals(LandMesh.Tier.COARSE8, LandMesh.tierForChebyshev(17, 5));
        // Radius 0: fine through 1, coarse-4 at 2..5, coarse-8 from 6.
        assertEquals(LandMesh.Tier.FINE, LandMesh.tierForChebyshev(1, 0));
        assertEquals(LandMesh.Tier.COARSE4, LandMesh.tierForChebyshev(2, 0));
        assertEquals(LandMesh.Tier.COARSE4, LandMesh.tierForChebyshev(5, 0));
        assertEquals(LandMesh.Tier.COARSE8, LandMesh.tierForChebyshev(6, 0));
    }

    @Test
    void borderStrideDerivation() {
        assertEquals(1, LandMesh.borderStrideForTier(LandMesh.Tier.FINE));
        assertEquals(1, LandMesh.borderStrideForTier(LandMesh.Tier.COARSE4));
        assertEquals(4, LandMesh.borderStrideForTier(LandMesh.Tier.COARSE8));
        assertEquals(1, LandMesh.borderStrideForTier(null));
    }

    @Test
    void coarse8SamplesFullHeightsAtStridePoints() {
        LandRecord land = bumpy(3, -2);
        LandMesh.CpuMesh full = LandMesh.buildCpu(land, LandMesh.Tier.FINE, 0, null);
        LandMesh.CpuMesh coarse8 = LandMesh.buildCpu(land, LandMesh.Tier.COARSE8, 0, null);
        assertEquals(9 * 9 * MeshGpu.STRIDE_FLOATS, coarse8.interleaved.length);
        assertEquals(8 * 8 * 6, coarse8.indices.length);
        for (int cy = 0; cy < 9; cy++) {
            for (int cx = 0; cx < 9; cx++) {
                int coarseVi = cy * 9 + cx;
                int fullVi = (cy * 8) * 65 + cx * 8;
                for (int comp = 0; comp < 3; comp++) {
                    assertEquals(vert(full.interleaved, fullVi, comp),
                        vert(coarse8.interleaved, coarseVi, comp), 0f,
                        "comp " + comp + " at coarse8 " + cx + "," + cy);
                }
            }
        }
    }

    @Test
    void coarse8FlaggedEdgeCarriesStride4Border() {
        LandRecord land = bumpy(3, -2);
        LandMesh.CpuMesh full = LandMesh.buildCpu(land, LandMesh.Tier.FINE, 0, null);
        LandMesh.CpuMesh coarse8 = LandMesh.buildCpu(land, LandMesh.Tier.COARSE8,
            LandMesh.EDGE_EAST, null);
        // 9x9 grid + border verts at fy % 4 == 0 that are not grid rows (fy % 8 == 0).
        assertEquals((9 * 9 + 8) * MeshGpu.STRIDE_FLOATS, coarse8.interleaved.length);
        float edgeX = (land.gridX + 1) * (float) LandRecord.CELL_SIZE;
        int seen = 0;
        int nVerts = coarse8.interleaved.length / MeshGpu.STRIDE_FLOATS;
        for (int vi = 0; vi < nVerts; vi++) {
            if (vert(coarse8.interleaved, vi, 0) == edgeX) {
                int fy = Math.round(vert(coarse8.interleaved, vi, 7) * 64f);
                assertEquals(0, fy % 4, "east border vert off stride-4 at fine y=" + fy);
                int fullVi = fy * 65 + 64;
                assertEquals(vert(full.interleaved, fullVi, 2),
                    vert(coarse8.interleaved, vi, 2), 0f, "height at fine y=" + fy);
                seen++;
            }
        }
        assertEquals(17, seen, "east border verts at every stride-4 point");
    }

    @Test
    void coarse8FullFineBorderViaBuilderSeam() {
        LandRecord land = bumpy(3, -2);
        LandMesh.CpuMesh full = LandMesh.buildCpu(land, LandMesh.Tier.FINE, 0, null);
        LandMesh.CpuMesh coarse8 = LandMesh.buildCoarse(land, 8, LandMesh.EDGE_EAST, 1, null);
        assertEquals((9 * 9 + 56) * MeshGpu.STRIDE_FLOATS, coarse8.interleaved.length);
        float edgeX = (land.gridX + 1) * (float) LandRecord.CELL_SIZE;
        float[] byFineY = new float[65];
        boolean[] seen = new boolean[65];
        int nVerts = coarse8.interleaved.length / MeshGpu.STRIDE_FLOATS;
        for (int vi = 0; vi < nVerts; vi++) {
            if (vert(coarse8.interleaved, vi, 0) == edgeX) {
                int fy = Math.round(vert(coarse8.interleaved, vi, 7) * 64f);
                assertFalse(seen[fy], "duplicate east border vert at fine y=" + fy);
                seen[fy] = true;
                byFineY[fy] = vert(coarse8.interleaved, vi, 2);
            }
        }
        for (int fy = 0; fy < 65; fy++) {
            assertTrue(seen[fy], "missing east border vert at fine y=" + fy);
            assertEquals(vert(full.interleaved, fy * 65 + 64, 2), byFineY[fy], 0f,
                "height mismatch at fine y=" + fy);
        }
    }

    @Test
    void booleanBuilderMatchesTierBuilder() {
        // The boolean (v1) entry points delegate to COARSE4/FINE; vertex and
        // index arrays must agree exactly for every fine-edge combination.
        LandRecord land = bumpy(3, -2);
        int[] edgeSets = {0, LandMesh.EDGE_EAST, LandMesh.EDGE_EAST | LandMesh.EDGE_SOUTH, 15};
        for (int fe : edgeSets) {
            LandMesh.CpuMesh v1 = LandMesh.buildCpu(land, true, fe, null);
            LandMesh.CpuMesh v2 = LandMesh.buildCpu(land, LandMesh.Tier.COARSE4, fe, null);
            assertArrayEquals(v1.interleaved, v2.interleaved, "verts fe=" + fe);
            assertArrayEquals(v1.indices, v2.indices, "indices fe=" + fe);
            LandMesh.CpuMesh v1Fine = LandMesh.buildCpu(land, false, fe, null);
            LandMesh.CpuMesh v2Fine = LandMesh.buildCpu(land, LandMesh.Tier.FINE, fe, null);
            assertArrayEquals(v1Fine.interleaved, v2Fine.interleaved, "fine verts fe=" + fe);
            assertArrayEquals(v1Fine.indices, v2Fine.indices, "fine indices fe=" + fe);
        }
    }

    @Test
    void cacheKeepsTiersSeparate() {
        LandRecord land = bumpy(61, 60);
        assertFalse(LandMesh.ready(land, LandMesh.Tier.COARSE8, 0));
        assertFalse(LandMesh.ready(land, LandMesh.Tier.COARSE4, 0));
        assertFalse(LandMesh.ready(land, LandMesh.Tier.FINE, 0));
        LandMesh.prepare(land, LandMesh.Tier.COARSE8, 0, null);
        assertTrue(LandMesh.ready(land, LandMesh.Tier.COARSE8, 0));
        assertFalse(LandMesh.ready(land, LandMesh.Tier.COARSE8, LandMesh.EDGE_WEST));
        assertFalse(LandMesh.ready(land, LandMesh.Tier.COARSE4, 0));
        assertFalse(LandMesh.ready(land, true, 0));
        // The v1 boolean path still lands in the COARSE4 slot, not COARSE8.
        LandMesh.prepare(land, true, 0, null);
        assertTrue(LandMesh.ready(land, LandMesh.Tier.COARSE4, 0));
        assertTrue(LandMesh.ready(land, true, 0));
        assertFalse(LandMesh.ready(land, false, 0));
    }

    @Test
    void coarse8TrianglesFaceUp() {
        LandRecord land = bumpy(3, -2);
        for (int fe : new int[] {0, LandMesh.EDGE_EAST | LandMesh.EDGE_SOUTH}) {
            LandMesh.CpuMesh coarse8 = LandMesh.buildCpu(land, LandMesh.Tier.COARSE8, fe, null);
            for (int t = 0; t + 2 < coarse8.indices.length; t += 3) {
                int a = coarse8.indices[t];
                int b = coarse8.indices[t + 1];
                int c = coarse8.indices[t + 2];
                float ux = vert(coarse8.interleaved, b, 0) - vert(coarse8.interleaved, a, 0);
                float uy = vert(coarse8.interleaved, b, 1) - vert(coarse8.interleaved, a, 1);
                float vx = vert(coarse8.interleaved, c, 0) - vert(coarse8.interleaved, a, 0);
                float vy = vert(coarse8.interleaved, c, 1) - vert(coarse8.interleaved, a, 1);
                float cross = ux * vy - uy * vx;
                assertTrue(cross >= 0f, "down-facing tri " + (t / 3) + " fe=" + fe + " cross=" + cross);
            }
        }
    }
}
