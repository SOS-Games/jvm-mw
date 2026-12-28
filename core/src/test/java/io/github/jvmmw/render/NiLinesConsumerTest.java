package io.github.jvmmw.render;

import com.badlogic.gdx.math.Matrix4;

import io.github.jvmmw.nif.NifFile;
import io.github.jvmmw.nif.NiTriBasedGeom;
import io.github.jvmmw.nif.NiTriShapeData;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * NiLines consumer gate (nifloader.cpp:1535-1543 @ f4bec41): a NiLines
 * geom over retained NiLinesData yields its derived pairs; every other
 * combination falls back to the prior triangle path (null). The GL half
 * (MeshGpu.primitive = GL_LINES in uploadLines) needs a GL context and
 * is not exercised here; ForwardRenderer draws mesh.primitive.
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
}
