package io.github.jvmmw.render;

import com.badlogic.gdx.math.Matrix4;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Slice 3 (batch_next25 contract) headless rows: grass merged into the far-chunk
 * pipeline. Pure CPU seams only -- {@code CellSceneBuilder.groundcoverKeep}
 * (production lands with Slice 3; contract edit 3 places it beside
 * {@code farStatKept}) and {@code FarMerger} vert/index counts, mirroring
 * {@code LandMeshCoarseTest.farStatSizeCullBoundary} /
 * {@code farMergerTransformsAndOffsets} and {@code FarDecimateTest}.
 *
 * <p>Not claimed headless: {@code MeshGpu} construction/emission, the forced
 * cutout material override (OpenMW {@code mwrender/groundcover.cpp:357-360}
 * @ f4bec41), shadow-cast skip, and the tile-level distance cap are GL-manual
 * (contract Slice 3 GL-manual steps 1-5). {@code worldFrag} unchanged is pinned
 * by the existing {@code WorldFragTest} / {@code ShadowVariantTest} sha pins at
 * parent close-out, not re-pinned here; this slice adds no shader text.
 */
class GroundcoverBakeTest {
    private static final int STRIDE = MeshGpu.STRIDE_FLOATS;

    private static float[] template(int verts) {
        float[] out = new float[verts * STRIDE];
        for (int v = 0; v < verts; v++) {
            int o = v * STRIDE;
            out[o] = v * 10f;
            out[o + 4] = 1f; // unit-Y normal tail sentinel position
        }
        return out;
    }

    private static void append(Map<String, CellSceneBuilder.FarMerger> groups, String key,
        float[] verts, short[] indices, Matrix4 m) {
        CellSceneBuilder.FarMerger merger =
            groups.computeIfAbsent(key, k -> new CellSceneBuilder.FarMerger());
        assertTrue(merger.tryAppend(verts, indices, m), "append failed for group " + key);
    }

    @Test
    void groundcoverKeepBoundary() {
        // Relaxed rule pinned pending the parent GL tune (contract Slice 3 edit 3):
        // 0.001 * dist, i.e. 1/10 of farStatKept's 0.01 size rule
        // (CellSceneBuilder.java:2259-2261, LandMeshCoarseTest.java:182-185).
        // Kept at exactly the threshold.
        assertTrue(CellSceneBuilder.groundcoverKeep(10f, 10000f));
        assertTrue(CellSceneBuilder.groundcoverKeep(100f, 100000f));
        assertTrue(CellSceneBuilder.groundcoverKeep(0f, 0f));
        // Culled just below the threshold and beyond it.
        assertFalse(CellSceneBuilder.groundcoverKeep(9.9f, 10000f));
        assertFalse(CellSceneBuilder.groundcoverKeep(10f, 100000f));
        // Small-radius tuft that farStatKept culls is kept for groundcover.
        assertFalse(CellSceneBuilder.farStatKept(10f, 10000f));
        assertTrue(CellSceneBuilder.groundcoverKeep(10f, 10000f));
        assertTrue(CellSceneBuilder.groundcoverKeep(10f, 1000f));
    }

    @Test
    void mergerCountsSumTemplateVerts() {
        // R4 single group: entries land with vertCount = sum(template verts),
        // matching flushFarChunk grouping (CellSceneBuilder.java:3000-3013).
        float[] tri = template(3);
        short[] idx = {0, 1, 2};
        CellSceneBuilder.FarMerger merger = new CellSceneBuilder.FarMerger();
        assertTrue(merger.tryAppend(tri, idx, new Matrix4().setToTranslation(100f, 0f, 0f)));
        assertTrue(merger.tryAppend(tri, idx, new Matrix4().setToTranslation(200f, 0f, 0f)));
        assertEquals(6, merger.vertCount);
        assertEquals(6, merger.indexCount);
        assertEquals(3, merger.indices[3]);
        assertEquals(4, merger.indices[4]);
        assertEquals(5, merger.indices[5]);
        assertEquals(200f, merger.verts[3 * STRIDE], 1e-4f);
    }

    @Test
    void mergerOneGroupPerSignature() {
        // Keys stand in for farSignature(src) (private, CellSceneBuilder.java:3112,
        // applied at :3041): one merged FarMerger per distinct signature, so the
        // grouping key count equals the distinct-signature count (expected
        // 1-3 draws/tile once grass material signatures are known at GL close-out).
        float[] tri = template(3);
        short[] triIdx = {0, 1, 2};
        float[] quad = template(4);
        short[] quadIdx = {0, 1, 2, 0, 2, 3};
        Map<String, CellSceneBuilder.FarMerger> groups = new LinkedHashMap<>();
        Matrix4 id = new Matrix4();
        append(groups, "sigA", tri, triIdx, id);
        append(groups, "sigA", tri, triIdx, new Matrix4().setToTranslation(50f, 0f, 0f));
        append(groups, "sigB", quad, quadIdx, id);
        assertEquals(2, groups.size());
        assertEquals(6, groups.get("sigA").vertCount);
        assertEquals(6, groups.get("sigA").indexCount);
        assertEquals(4, groups.get("sigB").vertCount);
        assertEquals(6, groups.get("sigB").indexCount);
    }

    @Test
    void densitySurvivorsBakeWithoutSecondThinning() {
        // Density accumulator sequence is pinned once, via the owning slice's
        // API, as Slice 1 T6 (density 0.5 over 4 refs in one cell -> indices
        // 1,3 survive; GroundcoverParseTest). It is referenced here, not
        // duplicated as a second implementation: Slice 3 edit 3 forbids
        // thinning again in the bake, so both survivors must land in full.
        float[] tri = template(3);
        short[] idx = {0, 1, 2};
        CellSceneBuilder.FarMerger merger = new CellSceneBuilder.FarMerger();
        assertTrue(merger.tryAppend(tri, idx, new Matrix4().setToTranslation(10f, 0f, 0f)));
        assertTrue(merger.tryAppend(tri, idx, new Matrix4().setToTranslation(30f, 0f, 0f)));
        assertEquals(2 * 3, merger.vertCount);
        assertEquals(2 * 3, merger.indexCount);
        assertEquals(10f, merger.verts[0], 1e-4f);
        assertEquals(30f, merger.verts[3 * STRIDE], 1e-4f);
    }
}
