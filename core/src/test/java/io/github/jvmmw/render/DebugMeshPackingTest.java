package io.github.jvmmw.render;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Segment/triangle packing offsets, empty inputs, and the 65535 short-index split. */
class DebugMeshPackingTest {
    private static final float EPS = 1e-5f;

    @Test
    void packSegmentsLayoutAtStrides() {
        // 2 verts; normal (0,0,1), uv (0,0), rgba from each quad
        float[] packed = DebugMeshPacking.packSegments(
            new float[] {1, 2, 3, 4, 5, 6},
            new float[] {0.1f, 0.2f, 0.3f, 0.4f, 0.5f, 0.6f, 0.7f, 0.8f});
        assertEquals(2 * DebugMeshPacking.STRIDE_FLOATS, packed.length);
        // vert 0 at offset 0: pos 0..2, normal 3..5, uv 6..7, rgba 8..11
        assertEquals(1f, packed[0], EPS);
        assertEquals(2f, packed[1], EPS);
        assertEquals(3f, packed[2], EPS);
        assertEquals(0f, packed[3], EPS);
        assertEquals(0f, packed[4], EPS);
        assertEquals(1f, packed[5], EPS);
        assertEquals(0f, packed[6], EPS);
        assertEquals(0f, packed[7], EPS);
        assertEquals(0.1f, packed[8], EPS);
        assertEquals(0.2f, packed[9], EPS);
        assertEquals(0.3f, packed[10], EPS);
        assertEquals(0.4f, packed[11], EPS);
        // vert 1 at offset 12, independent segment pair preserved
        assertEquals(4f, packed[12], EPS);
        assertEquals(5f, packed[13], EPS);
        assertEquals(6f, packed[14], EPS);
        assertEquals(1f, packed[17], EPS);
        assertEquals(0.5f, packed[20], EPS);
        assertEquals(0.8f, packed[23], EPS);
    }

    @Test
    void packSegmentsNullAndEmptyAreEmpty() {
        assertEquals(0, DebugMeshPacking.packSegments(null, null).length);
        assertEquals(0, DebugMeshPacking.packSegments(new float[0], new float[0]).length);
        assertEquals(0, DebugMeshPacking.packSegments(null, new float[] {1, 1, 1, 1}).length);
    }

    @Test
    void packSegmentsNullColorsFallBackToWhite() {
        float[] packed = DebugMeshPacking.packSegments(new float[] {1, 2, 3}, null);
        assertEquals(DebugMeshPacking.STRIDE_FLOATS, packed.length);
        assertEquals(1f, packed[8], EPS);
        assertEquals(1f, packed[9], EPS);
        assertEquals(1f, packed[10], EPS);
        assertEquals(1f, packed[11], EPS);
    }

    @Test
    void packTrianglesCopiesNormalsUvsAndTriColors() {
        // buildTile flat tri at z=0, cellSize 10 -> texScale 0.01, green (0,1,0,1)
        RecastMeshDebug.MeshData data = RecastMeshDebug.buildTile(
            new float[] {0, 0, 0, 2, 0, 0, 0, 2, 0}, new int[] {0, 1, 2}, List.of(), 10f, 90f);
        DebugMeshPacking.PackedTriangles packed = DebugMeshPacking.packTriangles(data);
        assertEquals(3 * DebugMeshPacking.STRIDE_FLOATS, packed.vertices.length);
        assertArrayEquals(new short[] {0, 1, 2}, packed.indices);
        assertArrayEquals(new int[] {3}, packed.chunkVertexCounts);
        assertArrayEquals(new int[] {3}, packed.chunkIndexCounts);
        // vert0: pos (0,0,0), normal (0,0,1), uv (0,0), rgb green alpha 1
        assertEquals(0f, packed.vertices[3], EPS);
        assertEquals(0f, packed.vertices[4], EPS);
        assertEquals(1f, packed.vertices[5], EPS);
        assertEquals(0f, packed.vertices[6], EPS);
        assertEquals(0f, packed.vertices[7], EPS);
        assertEquals(0f, packed.vertices[8], EPS);
        assertEquals(1f, packed.vertices[9], EPS);
        assertEquals(0f, packed.vertices[10], EPS);
        assertEquals(1f, packed.vertices[11], EPS);
        // vert1 uv (2*0.01, 0) at stride offset 12+6
        assertEquals(0.02f, packed.vertices[12 + 6], EPS);
        assertEquals(0f, packed.vertices[12 + 7], EPS);
        // vert2 uv (0, 0.02)
        assertEquals(0f, packed.vertices[24 + 6], EPS);
        assertEquals(0.02f, packed.vertices[24 + 7], EPS);
    }

    @Test
    void packTrianglesNullAndEmptyAreEmpty() {
        DebugMeshPacking.PackedTriangles fromNull = DebugMeshPacking.packTriangles(null);
        assertEquals(0, fromNull.vertices.length);
        assertEquals(0, fromNull.indices.length);
        RecastMeshDebug.MeshData empty = RecastMeshDebug.buildTile(
            new float[0], new int[0], List.of(), 10f, 90f);
        DebugMeshPacking.PackedTriangles fromEmpty = DebugMeshPacking.packTriangles(empty);
        assertEquals(0, fromEmpty.vertices.length);
        assertEquals(0, fromEmpty.indices.length);
    }

    @Test
    void packTrianglesSplitsBeforeShortWrapAround65535() {
        // 66000 verts as 22000 independent tris (3k, 3k+1, 3k+2).
        // Chunk cap is NavmeshDebug.MAX_VERTS = 65000 (< 65535):
        // chunk 1 takes 21666 tris = 64998 verts (next tri would make 65001),
        // chunk 2 takes the remaining 334 tris = 1002 verts.
        int verts = 66000;
        float[] positions = new float[verts * 3];
        for (int i = 0; i < verts; i++) {
            positions[i * 3] = i;
        }
        int[] indices = new int[verts];
        for (int i = 0; i < verts; i++) {
            indices[i] = i;
        }
        var data = new RecastMeshDebug.MeshData(positions, indices,
            new float[indices.length], null, null, null, 0.01f, 90f);
        DebugMeshPacking.PackedTriangles packed = DebugMeshPacking.packTriangles(data);
        assertArrayEquals(new int[] {64998, 1002}, packed.chunkVertexCounts);
        assertArrayEquals(new int[] {64998, 1002}, packed.chunkIndexCounts);
        assertEquals(verts * DebugMeshPacking.STRIDE_FLOATS, packed.vertices.length);
        assertEquals(verts, packed.indices.length);
        // MeshGpu uploads indices as raw GL_UNSIGNED_SHORT bytes, so the
        // Java sign bit above 32767 is the correct bit pattern, not a wrap;
        // the 65000 cap keeps every unsigned value below 65535.
        for (short index : packed.indices) {
            assertTrue(Short.toUnsignedInt(index) < 65000,
                "unsigned index out of chunk range: " + Short.toUnsignedInt(index));
        }
        // Chunk 2 indices restart at 0 (per-chunk local), chunk 1 ends at 64997.
        assertEquals(64997, Short.toUnsignedInt(packed.indices[64997]));
        assertEquals(0, packed.indices[64998]);
        assertEquals(1001, packed.indices[packed.indices.length - 1]);
    }

    @Test
    void sequentialIndicesAreZeroBased() {
        assertArrayEquals(new short[] {0, 1, 2, 3}, DebugMeshPacking.sequentialIndices(4));
        assertEquals(0, DebugMeshPacking.sequentialIndices(0).length);
    }
}
