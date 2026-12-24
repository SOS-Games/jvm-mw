package io.github.jvmmw.render;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Recast input-mesh tile overlay data (the toggle behind the RecastMesh
 * render mode): the raw triangles and heightfields a tile feeds Recast,
 * merged into one vertex/index bundle with per-triangle normals, UVs and
 * slope colors. Pure data builder over plain arrays — no GL calls.
 * Vertices stay in Morrowind world coordinates (x, y, z-up).
 */
public final class RecastMeshDebug {
    /** One sliced heightfield patch of a tile, mirroring the C++ struct fields. */
    // OpenMW components/detournavigator/recastmesh.hpp:83-94 @ f4bec41
    public record HeightfieldInput(int cellX, int cellY, int cellSize, int length,
                                   int minX, int minY, int originalSize,
                                   float minHeight, float maxHeight, float[] heights) {
    }

    /** One tile's Recast input: base mesh, heightfields, version, slope settings. */
    public record TileInput(int tileX, int tileY, long generation, long revision,
                            float[] vertices, int[] indices,
                            List<HeightfieldInput> heightfields,
                            float cellSize, float maxSlopeDegrees) {
    }

    /** Raw merged mesh before normals/colors are derived. */
    public static final class RawMesh {
        public final float[] vertices;
        public final int[] indices;

        RawMesh(float[] vertices, int[] indices) {
            this.vertices = vertices;
            this.indices = indices;
        }
    }

    /** Display bundle for one tile: merged geometry plus slope shading inputs. */
    public static final class MeshData {
        public final float[] vertices;
        public final int[] indices;
        /** One normal per triangle (3 floats each), as OpenMW writes them. */
        public final float[] normals;
        /** One (u,v) pair per vertex. */
        public final float[] uvs;
        /** One RGBA quadruple per triangle. */
        public final float[] triColors;
        /** Normalized slope per triangle, 0 flat to 1 at/over max slope. */
        public final float[] slopeFractions;
        public final float texScale;
        public final float maxSlopeDegrees;

        MeshData(float[] vertices, int[] indices, float[] normals, float[] uvs,
                 float[] triColors, float[] slopeFractions, float texScale, float maxSlopeDegrees) {
            this.vertices = vertices;
            this.indices = indices;
            this.normals = normals;
            this.uvs = uvs;
            this.triColors = triColors;
            this.slopeFractions = slopeFractions;
            this.texScale = texScale;
            this.maxSlopeDegrees = maxSlopeDegrees;
        }
    }

    static final class Entry {
        long generation;
        long revision;
        MeshData data;

        Entry(long generation, long revision, MeshData data) {
            this.generation = generation;
            this.revision = revision;
            this.data = data;
        }
    }

    private boolean enabled;
    private final Map<Long, Entry> groups = new HashMap<>();
    private long version;

    // OpenMW apps/openmw/mwrender/recastmesh.cpp:20-26 @ f4bec41
    public RecastMeshDebug(boolean enabled) {
        this.enabled = enabled;
    }

    // OpenMW apps/openmw/mwrender/recastmesh.cpp:34-42 @ f4bec41
    public boolean toggle() {
        if (enabled) {
            disable();
        } else {
            enable();
        }
        return enabled;
    }

    // OpenMW apps/openmw/mwrender/recastmesh.cpp:108-112 @ f4bec41
    public void enable() {
        enabled = true;
    }

    // OpenMW apps/openmw/mwrender/recastmesh.cpp:114-118 @ f4bec41
    public void disable() {
        enabled = false;
    }

    // OpenMW apps/openmw/mwrender/recastmesh.hpp:39 @ f4bec41
    public boolean isEnabled() {
        return enabled;
    }

    // OpenMW apps/openmw/mwrender/recastmesh.cpp:102-106 @ f4bec41
    public void reset() {
        if (!groups.isEmpty()) {
            groups.clear();
            version++;
        }
    }

    /** Bumps whenever stored tiles change; GL halves poll it instead of reflecting. */
    public long version() {
        return version;
    }

    /** Live stored entries for the same-package GL half (Java accessor). */
    Map<Long, Entry> entries() {
        return groups;
    }

    // OpenMW components/detournavigator/version.hpp:14-22 @ f4bec41
    public static boolean sameVersion(long generationA, long revisionA, long generationB, long revisionB) {
        return generationA == generationB && revisionA == revisionB;
    }

    /** Packs a tile position the way std::map<TilePosition, ...> keys it (Java accessor). */
    public static long tileKey(int tileX, int tileY) {
        return ((long) tileX << 32) | (tileY & 0xFFFFFFFFL);
    }

    /**
     * Rebuilds tiles whose version changed, drops tiles no longer
     * present, keeps the rest untouched. OpenMW reaches the same net
     * state with two passes (recastmesh.cpp:49-76 then :78-99); the
     * single pass here has the same observable result on plain data.
     * While disabled nothing is stored, so enabling does not backfill
     * until the next update.
     */
    // OpenMW apps/openmw/mwrender/recastmesh.cpp:44-100 @ f4bec41
    public void update(List<TileInput> tiles) {
        if (!enabled) {
            return;
        }
        Map<Long, TileInput> incoming = new HashMap<>();
        for (TileInput tile : tiles) {
            incoming.put(tileKey(tile.tileX(), tile.tileY()), tile);
        }
        int before = groups.size();
        groups.keySet().retainAll(incoming.keySet());
        boolean changed = groups.size() != before;
        for (Map.Entry<Long, TileInput> e : incoming.entrySet()) {
            TileInput tile = e.getValue();
            Entry old = groups.get(e.getKey());
            if (old != null && sameVersion(old.generation, old.revision, tile.generation(), tile.revision())) {
                continue;
            }
            MeshData built = buildTile(tile.vertices(), tile.indices(), tile.heightfields(),
                tile.cellSize(), tile.maxSlopeDegrees());
            if (old == null) {
                groups.put(e.getKey(), new Entry(tile.generation(), tile.revision(), built));
            } else {
                old.generation = tile.generation();
                old.revision = tile.revision();
                old.data = built;
            }
            changed = true;
        }
        if (changed) {
            version++;
        }
    }

    /** Stored bundle for a tile, or null when absent (Java accessor). */
    public MeshData get(int tileX, int tileY) {
        Entry entry = groups.get(tileKey(tileX, tileY));
        return entry == null ? null : entry.data;
    }

    /** Number of stored tiles (Java accessor). */
    public int size() {
        return groups.size();
    }

    /**
     * One normal per triangle: cross(v1-v0, v2-v0),
     * normalized in place; a zero-length cross stays zero (osg's
     * normalize leaves the vector alone when the length is not > 0).
     */
    // OpenMW components/sceneutil/recastmesh.cpp:20-39 @ f4bec41
    public static float[] calculateNormals(float[] vertices, int[] indices) {
        if (vertices.length % 3 != 0 || indices.length % 3 != 0) {
            throw new IllegalArgumentException("vertices and indices must be multiples of 3");
        }
        float[] result = new float[indices.length];
        for (int i = 0; i < indices.length; i += 3) {
            int i0 = indices[i] * 3;
            int i1 = indices[i + 1] * 3;
            int i2 = indices[i + 2] * 3;
            float e0x = vertices[i1] - vertices[i0];
            float e0y = vertices[i1 + 1] - vertices[i0 + 1];
            float e0z = vertices[i1 + 2] - vertices[i0 + 2];
            float e1x = vertices[i2] - vertices[i0];
            float e1y = vertices[i2 + 1] - vertices[i0 + 1];
            float e1z = vertices[i2 + 2] - vertices[i0 + 2];
            float nx = e0y * e1z - e0z * e1y;
            float ny = e0z * e1x - e0x * e1z;
            float nz = e0x * e1y - e0y * e1x;
            float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
            if (len > 0f) {
                nx /= len;
                ny /= len;
                nz /= len;
            }
            result[i] = nx;
            result[i + 1] = ny;
            result[i + 2] = nz;
        }
        return result;
    }

    // OpenMW components/detournavigator/recastmeshbuilder.cpp:38-41 @ f4bec41
    public static float heightfieldScale(int cellSize, int dataSize) {
        return (float) cellSize / (dataSize - 1);
    }

    /**
     * Grid mesh for one heightfield patch. OpenMW builds a Bullet
     * btHeightfieldTerrainShape (upAxis 2, no quad flip), scales it by
     * cellSize/(originalSize-1) on x/y, then shifts by cell origin plus
     * (minX, minY)*scale and the min/max height midpoint
     * (recastmeshbuilder.cpp:98-133); Bullet centers the grid and the
     * height range, so the shifts cancel the centering and each sample
     * lands at cellOrigin + (min + index)*scale with z = height. The
     * Bullet body is external to the tree, so the grid is emitted
     * directly: quads split (a,b,c),(b,d,c), which gives flat patches a
     * +z normal under calculateNormals.
     */
    // OpenMW components/detournavigator/recastmeshbuilder.cpp:98-133 @ f4bec41
    public static RawMesh makeHeightfieldMesh(HeightfieldInput heightfield) {
        int length = heightfield.length();
        if (length <= 0 || heightfield.heights().length % length != 0) {
            throw new IllegalArgumentException("heights length must be a multiple of length");
        }
        int width = heightfield.heights().length / length;
        float scale = heightfieldScale(heightfield.cellSize(), heightfield.originalSize());
        float originX = heightfield.cellX() * (float) heightfield.cellSize();
        float originY = heightfield.cellY() * (float) heightfield.cellSize();
        float[] vertices = new float[width * length * 3];
        for (int iy = 0; iy < length; iy++) {
            for (int ix = 0; ix < width; ix++) {
                int v = (ix + iy * width) * 3;
                vertices[v] = originX + (heightfield.minX() + ix) * scale;
                vertices[v + 1] = originY + (heightfield.minY() + iy) * scale;
                vertices[v + 2] = heightfield.heights()[ix + iy * width];
            }
        }
        int quads = Math.max(0, width - 1) * Math.max(0, length - 1);
        int[] indices = new int[quads * 6];
        int w = 0;
        for (int iy = 0; iy < length - 1; iy++) {
            for (int ix = 0; ix < width - 1; ix++) {
                int a = ix + iy * width;
                int b = a + 1;
                int c = a + width;
                int d = c + 1;
                indices[w++] = a;
                indices[w++] = b;
                indices[w++] = c;
                indices[w++] = b;
                indices[w++] = d;
                indices[w++] = c;
            }
        }
        return new RawMesh(vertices, indices);
    }

    /**
     * Dedupes a triangle soup (9 floats per triangle) into shared
     * vertices: collect every corner, sort lexicographically, drop
     * exact duplicates, then index each corner by binary search.
     * The shift is added to the unique vertices afterwards.
     */
    // OpenMW components/detournavigator/recastmeshbuilder.cpp:53-96 @ f4bec41
    public static RawMesh dedupeTriangles(float[] triSoup, float shiftX, float shiftY, float shiftZ) {
        if (triSoup.length % 9 != 0) {
            throw new IllegalArgumentException("triSoup length must be a multiple of 9, got " + triSoup.length);
        }
        int corners = triSoup.length / 3;
        float[][] unique = new float[corners][];
        for (int i = 0; i < corners; i++) {
            unique[i] = new float[] {triSoup[i * 3], triSoup[i * 3 + 1], triSoup[i * 3 + 2]};
        }
        Arrays.sort(unique, (a, b) -> {
            int c = Float.compare(a[0], b[0]);
            if (c != 0) {
                return c;
            }
            c = Float.compare(a[1], b[1]);
            return c != 0 ? c : Float.compare(a[2], b[2]);
        });
        List<float[]> deduped = new ArrayList<>();
        for (float[] v : unique) {
            int n = deduped.size();
            if (n == 0 || !sameVertex(deduped.get(n - 1), v)) {
                deduped.add(v);
            }
        }
        int[] indices = new int[corners];
        for (int i = 0; i < corners; i++) {
            float[] corner = {triSoup[i * 3], triSoup[i * 3 + 1], triSoup[i * 3 + 2]};
            indices[i] = indexOfVertex(deduped, corner);
        }
        float[] vertices = new float[deduped.size() * 3];
        for (int i = 0; i < deduped.size(); i++) {
            vertices[i * 3] = deduped.get(i)[0] + shiftX;
            vertices[i * 3 + 1] = deduped.get(i)[1] + shiftY;
            vertices[i * 3 + 2] = deduped.get(i)[2] + shiftZ;
        }
        return new RawMesh(vertices, indices);
    }

    private static boolean sameVertex(float[] a, float[] b) {
        return a[0] == b[0] && a[1] == b[1] && a[2] == b[2];
    }

    private static int indexOfVertex(List<float[]> sorted, float[] corner) {
        int lo = 0;
        int hi = sorted.size() - 1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            float[] v = sorted.get(mid);
            int c = Float.compare(v[0], corner[0]);
            if (c == 0) {
                c = Float.compare(v[1], corner[1]);
            }
            if (c == 0) {
                c = Float.compare(v[2], corner[2]);
            }
            if (c < 0) {
                lo = mid + 1;
            } else if (c > 0) {
                hi = mid - 1;
            } else {
                return mid;
            }
        }
        // Signed-zero corners compare unequal above but equal with ==.
        for (int i = 0; i < sorted.size(); i++) {
            if (sameVertex(sorted.get(i), corner)) {
                return i;
            }
        }
        throw new IllegalArgumentException("corner not in unique vertex list");
    }

    /**
     * Normalized slope 0 (flat) to 1 (at or over maxSlopeDegrees):
     * (1 - |up|) / (1 - cos(maxSlope)), clamped. OpenMW feeds the
     * Recast-space normal's y (up) into duDebugDrawTriMeshSlope after
     * swapping y/z (sceneutil/recastmesh.cpp:66-72); swapping axes
     * reflects the triangle, flipping the normal sign, so the up
     * magnitude is what survives — hence the absolute value on the
     * Morrowind z component here.
     */
    // OpenMW components/sceneutil/recastmesh.cpp:66-72 @ f4bec41
    public static float slopeFraction(float normalUp, float maxSlopeDegrees) {
        float maxSlopeCos = (float) Math.cos(Math.toRadians(maxSlopeDegrees));
        float denom = 1.0f - maxSlopeCos;
        if (denom <= 0f) {
            return 0f;
        }
        float fraction = (1.0f - Math.abs(normalUp)) / denom;
        if (fraction < 0f) {
            return 0f;
        }
        return Math.min(fraction, 1.0f);
    }

    /** Slope ramp: green when flat, red at max slope (truncated byte casts). */
    // OpenMW components/sceneutil/util.cpp:173-182 @ f4bec41
    public static float[] slopeColor(float fraction) {
        int r = (int) (255 * fraction);
        int g = (int) (255 * (1.0f - fraction));
        return ActorsPathsDebug.colourFromRGBA(ActorsPathsDebug.duRGBA(r, g, 0, 255));
    }

    /**
     * Merges a tile's base mesh with its heightfield meshes (each
     * appended with indices shifted by the running vertex count),
     * then derives per-triangle normals, slope fractions/colors and
     * UVs (x, y scaled by texScale). OpenMW swaps y/z per vertex
     * before the normal pass and the slope draw
     * (sceneutil/recastmesh.cpp:66-72); the swap reflects triangles,
     * which flips normal signs but not magnitudes, so computing in
     * Morrowind space and folding the sign in slopeFraction gives the
     * same shading inputs. texScale is 1/(cellSize*10) as at :70 —
     * a zero cellSize divides by zero exactly as the float math does
     * in C++.
     */
    // OpenMW components/sceneutil/recastmesh.cpp:44-75 @ f4bec41
    public static MeshData buildTile(float[] vertices, int[] indices,
                                     List<HeightfieldInput> heightfields,
                                     float cellSize, float maxSlopeDegrees) {
        if (vertices == null) {
            vertices = new float[0];
        }
        if (indices == null) {
            indices = new int[0];
        }
        if (vertices.length % 3 != 0 || indices.length % 3 != 0) {
            throw new IllegalArgumentException("vertices and indices must be multiples of 3");
        }
        List<float[]> vertChunks = new ArrayList<>();
        List<int[]> indexChunks = new ArrayList<>();
        vertChunks.add(Arrays.copyOf(vertices, vertices.length));
        indexChunks.add(Arrays.copyOf(indices, indices.length));
        int vertCount = vertices.length / 3;
        if (heightfields != null) {
            for (HeightfieldInput heightfield : heightfields) {
                RawMesh hfMesh = makeHeightfieldMesh(heightfield);
                int indexShift = vertCount;
                vertChunks.add(hfMesh.vertices);
                int[] shifted = new int[hfMesh.indices.length];
                for (int i = 0; i < shifted.length; i++) {
                    shifted[i] = hfMesh.indices[i] + indexShift;
                }
                indexChunks.add(shifted);
                vertCount += hfMesh.vertices.length / 3;
            }
        }
        float[] mergedVertices = new float[vertCount * 3];
        int[] mergedIndexInts;
        int vo = 0;
        for (float[] chunk : vertChunks) {
            System.arraycopy(chunk, 0, mergedVertices, vo, chunk.length);
            vo += chunk.length;
        }
        int io = 0;
        int indexTotal = 0;
        for (int[] chunk : indexChunks) {
            indexTotal += chunk.length;
        }
        mergedIndexInts = new int[indexTotal];
        for (int[] chunk : indexChunks) {
            System.arraycopy(chunk, 0, mergedIndexInts, io, chunk.length);
            io += chunk.length;
        }
        float[] normals = calculateNormals(mergedVertices, mergedIndexInts);
        float texScale = 1.0f / (cellSize * 10.0f);
        float[] uvs = new float[vertCount * 2];
        for (int i = 0; i < vertCount; i++) {
            uvs[i * 2] = mergedVertices[i * 3] * texScale;
            uvs[i * 2 + 1] = mergedVertices[i * 3 + 1] * texScale;
        }
        int tris = mergedIndexInts.length / 3;
        float[] triColors = new float[tris * 4];
        float[] slopeFractions = new float[tris];
        for (int t = 0; t < tris; t++) {
            float fraction = slopeFraction(normals[t * 3 + 2], maxSlopeDegrees);
            slopeFractions[t] = fraction;
            System.arraycopy(slopeColor(fraction), 0, triColors, t * 4, 4);
        }
        return new MeshData(mergedVertices, mergedIndexInts, normals, uvs,
            triColors, slopeFractions, texScale, maxSlopeDegrees);
    }
}
