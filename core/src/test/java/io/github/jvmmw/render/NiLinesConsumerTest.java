package io.github.jvmmw.render;

import com.badlogic.gdx.math.Matrix4;

import io.github.jvmmw.nif.NifFile;
import io.github.jvmmw.nif.NiNode;
import io.github.jvmmw.nif.NiSkinData;
import io.github.jvmmw.nif.NiSkinInstance;
import io.github.jvmmw.nif.NiTriBasedGeom;
import io.github.jvmmw.nif.NiTriShapeData;
import io.github.jvmmw.nif.SkinWeights;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * NiLines consumer gate (nifloader.cpp:1535-1543 @ f4bec41): a NiLines
 * geom over retained NiLinesData yields its derived pairs; every other
 * combination falls back to the prior triangle path (null). The GL half
 * (MeshGpu.primitive = GL_LINES in uploadLines) needs a GL context and
 * is not exercised here; ForwardRenderer draws mesh.primitive.
 *
 * <p>Batch BK W2: skinned geoms take the same pairs through
 * {@code uploadSkinned} (the {@code skinnedIndices} seam), and the skin
 * weights that feed both skin paths are asserted present via
 * {@link SkinWeights#extract} on an in-memory skinned lines fixture.
 * GL upload/draw still needs a context and is not exercised here.
 */
class NiLinesConsumerTest {

    /** LinesData via reflection: its constructor is package-private to io.github.jvmmw.nif. */
    private static NifFile.LinesData linesData(short[] lines) throws Exception {
        var ctor = NifFile.LinesData.class.getDeclaredConstructor(String.class);
        ctor.setAccessible(true);
        NifFile.LinesData data = ctor.newInstance("NiLinesData");
        data.recordName = "NiLinesData";
        data.lines = lines;
        return data;
    }

    private static NiTriBasedGeom geom(boolean lines) {
        NiTriBasedGeom g = new NiTriBasedGeom();
        g.recordName = lines ? "NiLines" : "NiTriShape";
        g.lines = lines;
        return g;
    }

    @Test
    void linesGeomOverLinesDataYieldsPairs() throws Exception {
        short[] pairs = {0, 1, 2, 0};
        assertSame(pairs, NifSceneBuilder.linesIndices(geom(true), linesData(pairs)));
    }

    @Test
    void absentCasesKeepTrianglePath() throws Exception {
        short[] pairs = {0, 1};
        // Not a NiLines geom.
        assertNull(NifSceneBuilder.linesIndices(geom(false), linesData(pairs)));
        // NiLines with no derived pairs (all connectivity flags clear).
        assertNull(NifSceneBuilder.linesIndices(geom(true), linesData(new short[0])));
        // NiLines flag on plain triangle data (malformed pairing).
        NiTriShapeData tri = new NiTriShapeData();
        tri.triangles = new short[] {0, 1, 2};
        assertNull(NifSceneBuilder.linesIndices(geom(true), tri));
    }

    @Test
    void farMergerRangeKeepsLinePairsOnlyFullyInside() {
        int s = MeshGpu.STRIDE_FLOATS;
        float[] verts = new float[4 * s];
        short[] idx = {0, 1, 2, 3};
        CellSceneBuilder.FarMerger merger = new CellSceneBuilder.FarMerger();
        merger.appendRange(verts, idx, new Matrix4(), 0, 3, 2);
        assertEquals(3, merger.vertCount);
        assertArrayEquals(new short[] {0, 1}, merger.trimIndices());
        merger.reset();
        merger.appendRange(verts, idx, new Matrix4(), 2, 4, 2);
        assertArrayEquals(new short[] {0, 1}, merger.trimIndices());
    }

    /** LinesData with three resolvable vertices (pairs set by the caller). */
    private static NifFile.LinesData linesFixture(short[] pairs) throws Exception {
        NifFile.LinesData data = linesData(pairs);
        data.numVertices = 3;
        data.vertices = new float[] {0, 0, 0, 1, 0, 0, 1, 1, 0};
        data.normals = new float[] {0, 0, 1, 0, 0, 1, 0, 0, 1};
        return data;
    }

    /** In-memory skinned file: one named bone weighted onto all three vertices. */
    private static NifFile skinnedFile(NiTriBasedGeom geom, NiTriShapeData data) {
        NifFile nif = new NifFile();
        NiNode root = new NiNode();
        root.name = "Root";
        nif.records.add(root);
        root.recordIndex = 0;
        NiNode bone = new NiNode();
        bone.name = "Bip0";
        bone.recordIndex = nif.records.size();
        nif.records.add(bone);
        root.children.add(bone.recordIndex);
        NiSkinInstance skin = new NiSkinInstance();
        skin.bones.add(bone.recordIndex);
        NiSkinData skinData = new NiSkinData();
        NiSkinData.Bone skinBone = new NiSkinData.Bone();
        skinBone.weights.add(new NiSkinData.Weight(0, 2f));
        skinBone.weights.add(new NiSkinData.Weight(1, 1f));
        skinBone.weights.add(new NiSkinData.Weight(2, 1f));
        skinData.bones.add(skinBone);
        skin.recordIndex = nif.records.size();
        nif.records.add(skin);
        skinData.recordIndex = nif.records.size();
        nif.records.add(skinData);
        skin.data = skinData.recordIndex;
        data.recordIndex = nif.records.size();
        nif.records.add(data);
        geom.recordIndex = nif.records.size();
        nif.records.add(geom);
        root.children.add(geom.recordIndex);
        geom.data = data.recordIndex;
        geom.skin = skin.recordIndex;
        nif.roots.add(0);
        return nif;
    }

    @Test
    void skinnedLinesFixtureKeepsPairsAndSkinWeights() throws Exception {
        NiTriBasedGeom geom = geom(true);
        geom.name = "Tri Lines";
        short[] pairs = {0, 1, 1, 2};
        NifFile.LinesData data = linesFixture(pairs);
        NifFile nif = skinnedFile(geom, data);

        // Admission inputs for both skinned gates: no triangles, but a
        // derived pair exists, so the geom is admitted instead of dropped.
        assertEquals(0, data.triangles.length);
        assertSame(pairs, NifSceneBuilder.linesIndices(geom, data));
        assertSame(pairs, NifSceneBuilder.skinnedIndices(geom, data));

        // Skin weights present for the same fixture: the arrays feeding
        // GPU bone buffers (NPC path) are per-vertex, independent of the
        // GL_LINES primitive; the CPU reskin reads the same NiSkinData.
        SkinWeights weights = SkinWeights.extract(nif, geom, data.numVertices);
        assertNotNull(weights);
        assertEquals(1, weights.boneCount);
        assertEquals(12, weights.boneIndices.length);
        assertEquals(12, weights.boneWeights.length);
        assertEquals(0, weights.uninfluencedVertices);
        for (int v = 0; v < 3; v++) {
            float sum = 0f;
            for (int s = 0; s < 4; s++) {
                sum += weights.boneWeights[v * 4 + s];
            }
            assertEquals(1f, sum, 1e-6);
            assertEquals(0, weights.boneIndex(v, 0));
        }
    }

    @Test
    void skinnedTriangleGeomKeepsTriangleIndices() throws Exception {
        NiTriBasedGeom geom = geom(false);
        geom.name = "Tri Body";
        NiTriShapeData data = new NiTriShapeData();
        data.recordName = "NiTriShapeData";
        data.numVertices = 3;
        data.vertices = new float[] {0, 0, 0, 1, 0, 0, 0, 1, 0};
        data.normals = new float[] {0, 0, 1, 0, 0, 1, 0, 0, 1};
        data.triangles = new short[] {0, 1, 2};
        NifFile nif = skinnedFile(geom, data);

        // Rigid/skinned triangle regression: fall back to the same
        // triangle array, skin extraction unchanged.
        assertNull(NifSceneBuilder.linesIndices(geom, data));
        assertSame(data.triangles, NifSceneBuilder.skinnedIndices(geom, data));
        assertNotNull(SkinWeights.extract(nif, geom, data.numVertices));
    }

    @Test
    void malformedSkinnedLinesKeepPriorDrop() throws Exception {
        NiTriBasedGeom geom = geom(true);
        geom.name = "Tri Lines";
        NifFile.LinesData data = linesFixture(new short[0]);
        skinnedFile(geom, data);

        // No derived pairs and no triangles: both skinned gates still drop.
        assertNull(NifSceneBuilder.linesIndices(geom, data));
        assertSame(data.triangles, NifSceneBuilder.skinnedIndices(geom, data));
        assertTrue(data.triangles.length < 3);
    }
}
