package io.github.jvmmw.render;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * Vertex-clustering coarsening for merged far chunks (docs/coarse-objects.md).
 * Vertices snapping to the same grid cell merge into one survivor; normals
 * average over the cluster. Load-time only, no per-frame cost. Grid 0 or
 * negative passes the input arrays through unchanged.
 */
final class FarDecimate {
    private FarDecimate() {
    }

    static final class Result {
        final float[] verts;
        final short[] indices;
        final int trisBefore;
        final int trisAfter;

        Result(float[] verts, short[] indices, int trisBefore, int trisAfter) {
            this.verts = verts;
            this.indices = indices;
            this.trisBefore = trisBefore;
            this.trisAfter = trisAfter;
        }
    }

    private static final class CellKey {
        final int x;
        final int y;
        final int z;

        CellKey(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        @Override
        public boolean equals(Object other) {
            if (!(other instanceof CellKey)) {
                return false;
            }
            CellKey k = (CellKey) other;
            return x == k.x && y == k.y && z == k.z;
        }

        @Override
        public int hashCode() {
            int h = x * 0x8da6b343;
            h ^= y * 0xd8163841;
            h ^= z * 0xcb1ab31f;
            return h;
        }
    }

    static Result decimate(float[] verts, short[] indices, int stride, float grid) {
        int trisBefore = indices.length / 3;
        if (grid <= 0f || verts.length < stride) {
            return new Result(verts, indices, trisBefore, trisBefore);
        }
        int count = verts.length / stride;
        Map<CellKey, Integer> cells = new HashMap<>();
        int[] remap = new int[count];
        float[] out = Arrays.copyOf(verts, verts.length);
        float[] normalSums = new float[count * 3];
        int[] normalCounts = new int[count];
        int kept = 0;
        for (int v = 0; v < count; v++) {
            int s = v * stride;
            CellKey key = new CellKey(
                (int) Math.floor(verts[s] / grid),
                (int) Math.floor(verts[s + 1] / grid),
                (int) Math.floor(verts[s + 2] / grid));
            Integer hit = cells.get(key);
            int target;
            if (hit == null) {
                target = kept++;
                cells.put(key, target);
            } else {
                target = hit;
            }
            remap[v] = target;
            if (hit == null) {
                // First vertex of this cell: claim its survivor slot. Slots are
                // handed out in first-seen order, which may lag the input index
                // once merges happened, so copy explicitly.
                System.arraycopy(verts, s, out, target * stride, stride);
            }
            normalSums[target * 3] += verts[s + 3];
            normalSums[target * 3 + 1] += verts[s + 4];
            normalSums[target * 3 + 2] += verts[s + 5];
            normalCounts[target]++;
        }
        for (int v = 0; v < kept; v++) {
            int n = normalCounts[v];
            if (n == 0) {
                continue;
            }
            float x = normalSums[v * 3] / n;
            float y = normalSums[v * 3 + 1] / n;
            float z = normalSums[v * 3 + 2] / n;
            float len = (float) Math.sqrt(x * x + y * y + z * z);
            int d = v * stride;
            if (len > 1e-8f) {
                out[d + 3] = x / len;
                out[d + 4] = y / len;
                out[d + 5] = z / len;
            }
        }
        short[] outIndices = new short[indices.length];
        int keptIndices = 0;
        for (int i = 0; i + 2 < indices.length; i += 3) {
            int a = remap[indices[i] & 0xffff];
            int b = remap[indices[i + 1] & 0xffff];
            int c = remap[indices[i + 2] & 0xffff];
            if (a == b || b == c || a == c) {
                continue;
            }
            outIndices[keptIndices++] = (short) a;
            outIndices[keptIndices++] = (short) b;
            outIndices[keptIndices++] = (short) c;
        }
        return new Result(
            Arrays.copyOf(out, kept * stride),
            Arrays.copyOf(outIndices, keptIndices),
            trisBefore,
            keptIndices / 3);
    }
}
