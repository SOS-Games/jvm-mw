package io.github.jvmmw.render;

import io.github.sosgames.engine.threed.VertexLayout;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Pure packing of debug overlay arrays into the interleaved vertex
 * layout {@code MeshGpu} draws: position3 + normal3 + uv2 + rgba4,
 * 12 floats per vertex. Stride and offsets come from the shared
 * engine-3d {@code VertexLayout} definition both sides read.
 * No GL calls, so this runs headless in tests.
 *
 * TES arrays stay z-up Morrowind coordinates: whatever is packed here
 * must be parented under the rotated cellRoot (the PathgridDebug rule),
 * never baked with a -90 degree X rotation. The frozen builders
 * (ActorsPathsDebug, RecastMeshDebug) already emit Morrowind-order
 * coordinates, so packing copies positions as-is with no y/z swap.
 *
 * DIFFERS: the interleaved stride packing itself is Java-only (OpenMW
 * hands OSG arrays to DebugDraw); the vertex/color accumulation it
 * mirrors is detourdebugdraw.cpp:52-85,101-110 below, and the chunk
 * limit follows NavmeshDebug.MAX_VERTS (65000, NavmeshDebug.java:22),
 * which keeps every short index positive.
 */
public final class DebugMeshPacking {
    public static final int STRIDE_FLOATS = VertexLayout.POSITION_NORMAL_UV_COLOR.strideFloats();
    private static final int NORMAL_OFFSET = VertexLayout.POSITION_NORMAL_UV_COLOR.offsetOf("normal");
    private static final int UV_OFFSET = VertexLayout.POSITION_NORMAL_UV_COLOR.offsetOf("uv");
    private static final int COLOR_OFFSET = VertexLayout.POSITION_NORMAL_UV_COLOR.offsetOf("color");
    public static final int MAX_VERTS = NavmeshDebug.MAX_VERTS;

    private DebugMeshPacking() {
    }

    /** One packed triangle soup: chunk-concatenated vertices and per-chunk local short indices. */
    public static final class PackedTriangles {
        public final float[] vertices;
        public final short[] indices;
        /** Vertices per chunk block inside {@code vertices}, in order. */
        public final int[] chunkVertexCounts;
        /** Indices per chunk block inside {@code indices}, in order. */
        public final int[] chunkIndexCounts;

        PackedTriangles(float[] vertices, short[] indices, int[] chunkVertexCounts, int[] chunkIndexCounts) {
            this.vertices = vertices;
            this.indices = indices;
            this.chunkVertexCounts = chunkVertexCounts;
            this.chunkIndexCounts = chunkIndexCounts;
        }

        PackedTriangles(float[] vertices, short[] indices) {
            this(vertices, indices,
                new int[] {vertices.length / STRIDE_FLOATS}, new int[] {indices.length});
        }
    }

    // OpenMW components/sceneutil/detourdebugdraw.cpp:52-85 @ f4bec41
    // OpenMW components/sceneutil/detourdebugdraw.cpp:101-110 @ f4bec41
    public static float[] packSegments(float[] xyz, float[] rgba) {
        int verts = xyz == null ? 0 : xyz.length / 3;
        if (verts == 0) {
            return new float[0];
        }
        float[] out = new float[verts * STRIDE_FLOATS];
        for (int i = 0; i < verts; i++) {
            int o = i * STRIDE_FLOATS;
            int s = i * 3;
            out[o] = xyz[s];
            out[o + 1] = xyz[s + 1];
            out[o + 2] = xyz[s + 2];
            out[o + NORMAL_OFFSET] = 0f;
            out[o + NORMAL_OFFSET + 1] = 0f;
            out[o + NORMAL_OFFSET + 2] = 1f;
            out[o + UV_OFFSET] = 0f;
            out[o + UV_OFFSET + 1] = 0f;
            int c = i * 4;
            out[o + COLOR_OFFSET] = rgba != null && c < rgba.length ? rgba[c] : 1f;
            out[o + COLOR_OFFSET + 1] = rgba != null && c + 1 < rgba.length ? rgba[c + 1] : 1f;
            out[o + COLOR_OFFSET + 2] = rgba != null && c + 2 < rgba.length ? rgba[c + 2] : 1f;
            out[o + COLOR_OFFSET + 3] = rgba != null && c + 3 < rgba.length ? rgba[c + 3] : 1f;
        }
        return out;
    }

    // OpenMW components/sceneutil/detourdebugdraw.cpp:87-99 @ f4bec41
    /** Sequential short indices 0..count-1, the PathgridDebug buildLines pattern. */
    public static short[] sequentialIndices(int count) {
        short[] indices = new short[Math.max(0, count)];
        for (int i = 0; i < indices.length; i++) {
            indices[i] = (short) i;
        }
        return indices;
    }

    // OpenMW components/sceneutil/recastmesh.cpp:44-75 @ f4bec41
    public static PackedTriangles packTriangles(RecastMeshDebug.MeshData data) {
        if (data == null) {
            return emptyPacked();
        }
        float[] vertices = data.vertices == null ? new float[0] : data.vertices;
        int[] indices = data.indices == null ? new int[0] : data.indices;
        if (vertices.length % 3 != 0 || indices.length % 3 != 0) {
            throw new IllegalArgumentException("vertices and indices must be multiples of 3");
        }
        int verts = vertices.length / 3;
        int tris = indices.length / 3;
        if (verts == 0 || tris == 0) {
            return emptyPacked();
        }
        for (int index : indices) {
            if (index < 0 || index >= verts) {
                throw new IllegalArgumentException("index out of range: " + index);
            }
        }
        List<float[]> chunkVerts = new ArrayList<>();
        List<short[]> chunkIndices = new ArrayList<>();
        List<Integer> chunkVertCounts = new ArrayList<>();
        List<Integer> chunkIndexCounts = new ArrayList<>();
        ChunkBuilder chunk = new ChunkBuilder(verts);
        for (int t = 0; t < tris; t++) {
            int i0 = indices[t * 3];
            int i1 = indices[t * 3 + 1];
            int i2 = indices[t * 3 + 2];
            int needed = 0;
            if (!chunk.hasVertex(i0)) {
                needed++;
            }
            if (i1 != i0 && !chunk.hasVertex(i1)) {
                needed++;
            }
            if (i2 != i0 && i2 != i1 && !chunk.hasVertex(i2)) {
                needed++;
            }
            if (chunk.vertCount + needed > MAX_VERTS && chunk.vertCount > 0) {
                chunk.flushTo(chunkVerts, chunkIndices, chunkVertCounts, chunkIndexCounts);
            }
            chunk.addIndex(data, t, i0);
            chunk.addIndex(data, t, i1);
            chunk.addIndex(data, t, i2);
        }
        if (chunk.vertCount > 0 || chunk.idxCount > 0) {
            chunk.flushTo(chunkVerts, chunkIndices, chunkVertCounts, chunkIndexCounts);
        }
        int totalVerts = 0;
        int totalIndices = 0;
        for (int n : chunkVertCounts) {
            totalVerts += n;
        }
        for (int n : chunkIndexCounts) {
            totalIndices += n;
        }
        float[] packedVerts = new float[totalVerts * STRIDE_FLOATS];
        short[] packedIndices = new short[totalIndices];
        int vo = 0;
        int io = 0;
        int[] vertCounts = new int[chunkVertCounts.size()];
        int[] indexCounts = new int[chunkIndexCounts.size()];
        for (int c = 0; c < chunkVerts.size(); c++) {
            System.arraycopy(chunkVerts.get(c), 0, packedVerts, vo, chunkVerts.get(c).length);
            vo += chunkVerts.get(c).length;
            System.arraycopy(chunkIndices.get(c), 0, packedIndices, io, chunkIndices.get(c).length);
            io += chunkIndices.get(c).length;
            vertCounts[c] = chunkVertCounts.get(c);
            indexCounts[c] = chunkIndexCounts.get(c);
        }
        return new PackedTriangles(packedVerts, packedIndices, vertCounts, indexCounts);
    }

    private static PackedTriangles emptyPacked() {
        return new PackedTriangles(new float[0], new short[0], new int[] {0}, new int[] {0});
    }

    /** Growable accumulator for one under-limit chunk; flushes duplicate shared vertices per chunk. */
    private static final class ChunkBuilder {
        private float[] vertsBuf = new float[1024 * STRIDE_FLOATS];
        private short[] idxBuf = new short[1024];
        private int vertCount;
        private int idxCount;
        private final int[] local;
        private int mark;

        ChunkBuilder(int verts) {
            local = new int[verts];
            Arrays.fill(local, -1);
        }

        boolean hasVertex(int ref) {
            return local[ref] == mark;
        }

        int addIndex(RecastMeshDebug.MeshData data, int tri, int ref) {
            int localIndex;
            if (local[ref] == mark) {
                localIndex = local[ref];
            } else {
                localIndex = vertCount++;
                local[ref] = mark;
                // localIndex equals the pre-increment count, so write at that slot.
                writeVertex(data, tri, ref, localIndex);
            }
            if (idxCount == idxBuf.length) {
                idxBuf = Arrays.copyOf(idxBuf, idxBuf.length * 2);
            }
            idxBuf[idxCount++] = (short) localIndex;
            return localIndex;
        }

        private void writeVertex(RecastMeshDebug.MeshData data, int tri, int ref, int slot) {
            if ((slot + 1) * STRIDE_FLOATS > vertsBuf.length) {
                vertsBuf = Arrays.copyOf(vertsBuf, vertsBuf.length * 2);
            }
            int o = slot * STRIDE_FLOATS;
            int s = ref * 3;
            vertsBuf[o] = data.vertices[s];
            vertsBuf[o + 1] = data.vertices[s + 1];
            vertsBuf[o + 2] = data.vertices[s + 2];
            if (data.normals != null && tri * 3 + 2 < data.normals.length) {
                vertsBuf[o + NORMAL_OFFSET] = data.normals[tri * 3];
                vertsBuf[o + NORMAL_OFFSET + 1] = data.normals[tri * 3 + 1];
                vertsBuf[o + NORMAL_OFFSET + 2] = data.normals[tri * 3 + 2];
            } else {
                vertsBuf[o + NORMAL_OFFSET] = 0f;
                vertsBuf[o + NORMAL_OFFSET + 1] = 0f;
                vertsBuf[o + NORMAL_OFFSET + 2] = 1f;
            }
            if (data.uvs != null && ref * 2 + 1 < data.uvs.length) {
                vertsBuf[o + UV_OFFSET] = data.uvs[ref * 2];
                vertsBuf[o + UV_OFFSET + 1] = data.uvs[ref * 2 + 1];
            } else {
                vertsBuf[o + UV_OFFSET] = 0f;
                vertsBuf[o + UV_OFFSET + 1] = 0f;
            }
            if (data.triColors != null && tri * 4 + 3 < data.triColors.length) {
                vertsBuf[o + COLOR_OFFSET] = data.triColors[tri * 4];
                vertsBuf[o + COLOR_OFFSET + 1] = data.triColors[tri * 4 + 1];
                vertsBuf[o + COLOR_OFFSET + 2] = data.triColors[tri * 4 + 2];
                vertsBuf[o + COLOR_OFFSET + 3] = data.triColors[tri * 4 + 3];
            } else {
                vertsBuf[o + COLOR_OFFSET] = 1f;
                vertsBuf[o + COLOR_OFFSET + 1] = 1f;
                vertsBuf[o + COLOR_OFFSET + 2] = 1f;
                vertsBuf[o + COLOR_OFFSET + 3] = 1f;
            }
        }

        void flushTo(List<float[]> chunkVerts, List<short[]> chunkIndices,
                     List<Integer> chunkVertCounts, List<Integer> chunkIndexCounts) {
            chunkVerts.add(Arrays.copyOf(vertsBuf, vertCount * STRIDE_FLOATS));
            chunkIndices.add(Arrays.copyOf(idxBuf, idxCount));
            chunkVertCounts.add(vertCount);
            chunkIndexCounts.add(idxCount);
            vertCount = 0;
            idxCount = 0;
            mark++;
            if (mark == Integer.MAX_VALUE) {
                Arrays.fill(local, -1);
                mark = 0;
            }
        }
    }
}
