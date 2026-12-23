package io.github.jvmmw.render;

import io.github.jvmmw.esm.LandRecord;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Border vertex normals span neighbour heights (central difference
 * across the seam), so sun shading is continuous across tile edges.
 * Heights: west tile h=x; east tile jumps after the shared border
 * column (h(0)=64 matches, h(1)=200).
 */
class LandNormalSeamTest {

    private static LandRecord tile(int gx) {
        LandRecord land = LandRecord.flat(gx, 0);
        for (int y = 0; y < LandRecord.SIZE; y++) {
            for (int x = 0; x < LandRecord.SIZE; x++) {
                float h = gx == 0 ? x : (x == 0 ? 64f : 200f + (x - 1) * 10f);
                land.heights[x + y * LandRecord.SIZE] = h;
            }
        }
        return land;
    }

    private static float normalX(LandMesh.CpuMesh cpu, int fx, int fy) {
        int vi = fy * LandRecord.SIZE + fx;
        return cpu.interleaved[vi * MeshGpu.STRIDE_FLOATS + 3];
    }

    @Test
    void borderNormalsUseNeighbourHeights() {
        LandRecord west = tile(0);
        LandRecord east = tile(1);
        Map<Long, LandRecord> byGrid = LandMesh.indexLands(List.of(west, east));

        assertEquals(200f, LandMesh.sampleHeight(west, byGrid, 65, 5));
        assertEquals(64f, LandMesh.sampleHeight(west, null, 65, 5));

        LandMesh.CpuMesh westCpu = LandMesh.buildCpu(west, false, 0, byGrid);
        LandMesh.CpuMesh eastCpu = LandMesh.buildCpu(east, false, 0, byGrid);
        // Central difference at the shared border column: dx = 200-63
        // over nz = 2*128, so nx = -137/sqrt(137^2 + 256^2) on both sides.
        float expected = (float) (-137.0 / Math.sqrt(137.0 * 137.0 + 256.0 * 256.0));
        assertEquals(expected, normalX(westCpu, 64, 32), 1e-6);
        assertEquals(expected, normalX(eastCpu, 0, 32), 1e-6);
    }
}
