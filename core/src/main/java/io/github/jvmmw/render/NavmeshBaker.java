package io.github.jvmmw.render;

import io.github.jvmmw.esm.EsmFile;
import io.github.jvmmw.esm.LandRecord;

import org.recast4j.recast.AreaModification;
import org.recast4j.recast.PolyMesh;
import org.recast4j.recast.PolyMeshDetail;
import org.recast4j.recast.RecastBuilder;
import org.recast4j.recast.RecastBuilder.RecastBuilderResult;
import org.recast4j.recast.RecastBuilderConfig;
import org.recast4j.recast.RecastConfig;
import org.recast4j.recast.RecastConstants.PartitionType;
import org.recast4j.recast.geom.SimpleInputGeomProvider;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Walkable Recast surface for the loaded cells. Prefers OpenMW’s navmesh.db
 * (umo) and keeps tiles when the 5×5 moves. If that file is missing, bakes
 * the center cell from land and CollisionMesh shack tris. Cracked sqlite tiles are
 * rebaked one Recast square at a time in TES space so they join the live
 * mesh. Straight wander dests query the same tiles through Detour.
 *
 * <p>AvoidNode triangles (CollisionTris avoid list) never enter the
 * walkable soup: recast4j 1.5.7 TriMesh/InputGeomProvider carry no
 * per-triangle area (RecastVoxelization assigns the single walkable
 * areaMod to every soup triangle), so each avoid triangle stamps a
 * blocked convex volume instead — the recast4j-native area channel
 * RecastBuilder applies in buildCompactHeightfield. Upstream stamps
 * the same AreaType_null at rasterize time (navigatorimpl.cpp:54-63,
 * areatype.hpp:10, makenavmesh.cpp:200-222 @ f4bec41); region
 * building skips null cells, so stamped footprints bake no polys.
 * No avoid triangles = no volumes = byte-identical bake.
 */
public final class NavmeshBaker {
    public static final float SCALE = 0.029411764705882353f;
    static final float HALF_X = 29.279995f;
    static final float HALF_Y = 28.479998f;
    static final float HALF_Z = 66.5f;
    private static final float CELL_SIZE = 0.2f;
    private static final float CELL_HEIGHT = 0.2f;
    private static final int TILE_SIZE = 128;
    private static final int BORDER = 16;
    private static final float LIFT = 6f;
    /** Blocked area id for AvoidNode stamps: RC_NULL_AREA (areatype.hpp:10 @ f4bec41). */
    static final int AVOID_AREA = 0;
    private static final AreaModification AVOID_AREA_MOD = new AreaModification(AVOID_AREA);
    public static String lastBakeWhy = "";

    static float walkableHeight() {
        return 2f * HALF_Z * SCALE;
    }

    static float walkableRadius() {
        return (float) (Math.max(HALF_X, HALF_Y) * Math.sqrt(2.0) * SCALE);
    }

    static float walkableClimb() {
        return 34f * SCALE;
    }

    private NavmeshBaker() {
    }

    public static Result bake(CollisionTris collision, EsmFile.LoadedCell cell) {
        NavmeshCache.request(cell, collision);
        return new Result();
    }

    static List<NavmeshCache.Tile> bakeRuntime(CollisionTris collision, EsmFile.LoadedCell cell) {
        List<NavmeshCache.Tile> out = new ArrayList<>();
        if (collision == null || cell == null) {
            return out;
        }
        FloatBuf gl = new FloatBuf();
        float minX;
        float maxX;
        float minZ;
        float maxZ;
        if (cell.interior) {
            minX = minZ = Float.NEGATIVE_INFINITY;
            maxX = maxZ = Float.POSITIVE_INFINITY;
        } else {
            float originX = cell.gridX * (float) LandRecord.CELL_SIZE;
            float originY = cell.gridY * (float) LandRecord.CELL_SIZE;
            float pad = BORDER * CELL_SIZE / SCALE;
            minX = originX - pad;
            maxX = originX + LandRecord.CELL_SIZE + pad;
            minZ = -(originY + LandRecord.CELL_SIZE) - pad;
            maxZ = -originY + pad;
            LandRecord land = centerLand(cell);
            if (land != null) {
                addLand(land, gl);
            }
        }
        collision.appendObjectTris(minX, maxX, minZ, maxZ, gl);
        FloatBuf glAvoid = new FloatBuf();
        collision.appendAvoidTris(minX, maxX, minZ, maxZ, glAvoid);
        if (gl.size() < 9) {
            return out;
        }
        float[] verts = new float[gl.size()];
        int[] faces = new int[gl.size() / 3];
        for (int i = 0; i < gl.size(); i += 3) {
            verts[i] = gl.get(i) * SCALE;
            verts[i + 1] = gl.get(i + 1) * SCALE;
            verts[i + 2] = gl.get(i + 2) * SCALE;
            faces[i / 3] = i / 3;
        }
        SimpleInputGeomProvider geom = new SimpleInputGeomProvider(verts, faces);
        float[] avoidRecast = new float[glAvoid.size()];
        for (int i = 0; i < glAvoid.size(); i++) {
            avoidRecast[i] = glAvoid.get(i) * SCALE;
        }
        stampAvoidConvexVolumes(geom, avoidRecast);
        RecastConfig cfg = recastConfig();
        RecastBuilder builder = new RecastBuilder();
        @SuppressWarnings("unchecked")
        List<RecastBuilderResult> tiles = builder.buildTiles(geom, cfg, Optional.empty());
        float inv = 1f / SCALE;
        for (RecastBuilderResult tile : tiles) {
            if (tile == null) {
                continue;
            }
            PolyMesh mesh = tile.getMesh();
            PolyMeshDetail detail = tile.getMeshDetail();
            NavmeshCache.Tile packed = new NavmeshCache.Tile();
            packed.x = tile.tileX;
            packed.y = tile.tileZ;
            packed.mesh = mesh;
            packed.detail = detail;
            packed.tesSpace = false;
            packed.inputSoup = verts;
            if (mesh != null && mesh.npolys > 0) {
                packed.polys = mesh.npolys;
            }
            if (detail != null && detail.ntris > 0) {
                for (int m = 0; m < detail.nmeshes; m++) {
                    int vertBase = detail.meshes[m * 4];
                    int triBase = detail.meshes[m * 4 + 2];
                    int triCount = detail.meshes[m * 4 + 3];
                    for (int t = 0; t < triCount; t++) {
                        int to = (triBase + t) * 4;
                        float[] tri = new float[9];
                        for (int k = 0; k < 3; k++) {
                            int vi = vertBase + detail.tris[to + k];
                            float glX = detail.verts[vi * 3] * inv;
                            float glY = detail.verts[vi * 3 + 1] * inv;
                            float glZ = detail.verts[vi * 3 + 2] * inv;
                            int o = k * 3;
                            tri[o] = glX;
                            tri[o + 1] = -glZ;
                            tri[o + 2] = glY + LIFT;
                        }
                        packed.tris.add(tri);
                    }
                }
            }
            if (packed.polys > 0 || !packed.tris.isEmpty()) {
                if (packed.polys <= 0) {
                    packed.polys = 1;
                }
                out.add(packed);
            }
        }
        return out;
    }

    /**
     * One Recast tile in sqlite space (TES x/height/y). Used to fill a cracked
     * db tile without rebaking the rest of Town.
     */
    public static NavmeshCache.Tile bakeRecastTile(CollisionTris collision, EsmFile.LoadedCell cell, int tx, int ty) {
        return bakeRecastTile(gatherTesRecast(collision, cell, tx, ty),
            gatherTesAvoidRecast(collision, tx, ty), tx, ty);
    }

    public static NavmeshCache.Tile bakeRecastTile(float[] packed, int tx, int ty) {
        return bakeRecastTile(packed, null, tx, ty);
    }

    /** Bake one TES recast tile, stamping packedAvoid (Recast-space avoid triples; null/empty = none) as blocked volumes. */
    public static NavmeshCache.Tile bakeRecastTile(float[] packed, float[] packedAvoid, int tx, int ty) {
        if (packed == null || packed.length < 9) {
            return null;
        }
        int[] faces = new int[packed.length / 3];
        for (int i = 0; i < faces.length; i++) {
            faces[i] = i;
        }
        SimpleInputGeomProvider geom = new SimpleInputGeomProvider(packed, faces);
        stampAvoidConvexVolumes(geom, packedAvoid);
        RecastConfig cfg = recastConfig();
        float ymin = packed[1];
        float ymax = packed[1];
        for (int i = 1; i < packed.length; i += 3) {
            ymin = Math.min(ymin, packed[i]);
            ymax = Math.max(ymax, packed[i]);
        }
        float[] bmin = { 0f, ymin - 1f, 0f };
        float[] bmax = { TILE_SIZE * CELL_SIZE, ymax + 1f, TILE_SIZE * CELL_SIZE };
        RecastBuilderConfig tileCfg = new RecastBuilderConfig(cfg, bmin, bmax, tx, ty);
        RecastBuilderResult built = new RecastBuilder().build(geom, tileCfg);
        if (built == null) {
            lastBakeWhy = "built-null";
            return null;
        }
        PolyMesh mesh = built.getMesh();
        PolyMeshDetail detail = built.getMeshDetail();
        if (mesh == null || mesh.npolys <= 0) {
            lastBakeWhy = "npolys=" + (mesh == null ? "null" : mesh.npolys)
                + " nverts=" + (mesh == null ? 0 : mesh.nverts)
                + " cfg=" + tileCfg.bmin[0] + "," + tileCfg.bmin[2]
                + " v0=" + packed[0] + "," + packed[2];
            return null;
        }
        NavmeshCache.Tile out = new NavmeshCache.Tile();
        out.x = tx;
        out.y = ty;
        out.mesh = mesh;
        out.detail = detail;
        out.tesSpace = true;
        out.inputSoup = packed;
        out.polys = mesh.npolys;
        float inv = 1f / SCALE;
        if (detail != null && detail.ntris > 0) {
            for (int m = 0; m < detail.nmeshes; m++) {
                int vertBase = detail.meshes[m * 4];
                int triBase = detail.meshes[m * 4 + 2];
                int triCount = detail.meshes[m * 4 + 3];
                for (int t = 0; t < triCount; t++) {
                    int to = (triBase + t) * 4;
                    float[] tri = new float[9];
                    for (int k = 0; k < 3; k++) {
                        int vi = vertBase + detail.tris[to + k];
                        int o = k * 3;
                        tri[o] = detail.verts[vi * 3] * inv;
                        tri[o + 1] = detail.verts[vi * 3 + 2] * inv;
                        tri[o + 2] = detail.verts[vi * 3 + 1] * inv + LIFT;
                    }
                    out.tris.add(tri);
                }
            }
        }
        lastBakeWhy = "ok polys=" + mesh.npolys + " tris=" + out.tris.size();
        return out.tris.isEmpty() ? null : out;
    }

    /** Recast verts (x, height, tesY) * scale for one tile plus Recast border. */
    public static float[] gatherTesRecast(CollisionTris collision, EsmFile.LoadedCell cell, int tx, int ty) {
        float tileTes = TILE_SIZE * CELL_SIZE / SCALE;
        float pad = BORDER * CELL_SIZE / SCALE;
        float minX = tx * tileTes - pad;
        float maxX = (tx + 1) * tileTes + pad;
        float minY = ty * tileTes - pad;
        float maxY = (ty + 1) * tileTes + pad;
        FloatBuf recast = new FloatBuf();
        if (cell != null) {
            if (cell.land != null && landOverlap(cell.land, minX, maxX, minY, maxY)) {
                addLandTes(cell.land, recast, minX, maxX, minY, maxY);
            }
            for (LandRecord land : cell.lands) {
                if (land != cell.land && landOverlap(land, minX, maxX, minY, maxY)) {
                    addLandTes(land, recast, minX, maxX, minY, maxY);
                }
            }
            addSeamStitch(cell, recast, minX, maxX, minY, maxY);
        }
        FloatBuf gl = new FloatBuf();
        if (collision != null) {
            collision.appendObjectTris(minX, maxX, -maxY, -minY, gl);
        }
        for (int i = 0; i + 2 < gl.size(); i += 3) {
            recast.add(gl.get(i) * SCALE);
            recast.add(gl.get(i + 1) * SCALE);
            recast.add(-gl.get(i + 2) * SCALE);
        }
        return recast.toArray();
    }

    /**
     * AvoidNode triangles for one TES recast tile as Recast-space triples,
     * mirroring gatherTesRecast's GL->recast conversion (x, height, -z,
     * all * SCALE) over the same tile+border box. Empty when the tile has
     * no avoid chunks (or collision is null), so callers stay fail-open.
     */
    public static float[] gatherTesAvoidRecast(CollisionTris collision, int tx, int ty) {
        if (collision == null) {
            return new float[0];
        }
        float tileTes = TILE_SIZE * CELL_SIZE / SCALE;
        float pad = BORDER * CELL_SIZE / SCALE;
        float minX = tx * tileTes - pad;
        float maxX = (tx + 1) * tileTes + pad;
        float minY = ty * tileTes - pad;
        float maxY = (ty + 1) * tileTes + pad;
        FloatBuf gl = new FloatBuf();
        collision.appendAvoidTris(minX, maxX, -maxY, -minY, gl);
        FloatBuf recast = new FloatBuf();
        for (int i = 0; i + 2 < gl.size(); i += 3) {
            recast.add(gl.get(i) * SCALE);
            recast.add(gl.get(i + 1) * SCALE);
            recast.add(-gl.get(i + 2) * SCALE);
        }
        return recast.toArray();
    }

    /**
     * Stamp Recast-space avoid triples as blocked (AreaType_null)
     * convex volumes on geom, one per triangle: the triangle's XZ
     * footprint over its Y band (padded one cell), expanded by the
     * walkable radius. Expansion matches upstream order, where null
     * spans exist before erosion (makenavmesh.cpp:221-222 rasterize,
     * :447-451 compact+erode @ f4bec41) while recast4j stamps after
     * erosion (RecastBuilder.buildCompactHeightfield). Returns the
     * volume count; null/short input adds nothing. Triangles are 9
     * floats (x, y, z) * 3; a trailing partial triangle is ignored.
     */
    static int stampAvoidConvexVolumes(SimpleInputGeomProvider geom, float[] recastAvoidTris) {
        if (geom == null || recastAvoidTris == null || recastAvoidTris.length < 9) {
            return 0;
        }
        float expand = walkableRadius();
        int added = 0;
        for (int i = 0; i + 8 < recastAvoidTris.length; i += 9) {
            float[] tri = new float[9];
            System.arraycopy(recastAvoidTris, i, tri, 0, 9);
            float ymin = Math.min(tri[1], Math.min(tri[4], tri[7]));
            float ymax = Math.max(tri[1], Math.max(tri[4], tri[7]));
            geom.addConvexVolume(offsetAvoidTriangle(tri, expand),
                ymin - CELL_HEIGHT, ymax + CELL_HEIGHT, AVOID_AREA_MOD);
            added++;
        }
        return added;
    }

    /**
     * XZ-offset one Recast-space triangle (9 floats) outward by expand
     * (recast units): offset edge lines intersected at new corners,
     * winding preserved, corner displacement clamped. Y components
     * pass through per corner. A degenerate XZ triangle (segment or
     * point, e.g. a vertical wall) becomes a rectangle strip (square
     * for a point) so it still stamps. expand <= 0 returns a copy.
     */
    static float[] offsetAvoidTriangle(float[] tri, float expand) {
        if (tri == null) {
            return new float[9];
        }
        float[] copy = new float[9];
        System.arraycopy(tri, 0, copy, 0, Math.min(9, tri.length));
        if (tri.length < 9 || expand <= 0f) {
            return copy;
        }
        float[] xs = {tri[0], tri[3], tri[6]};
        float[] zs = {tri[2], tri[5], tri[8]};
        float cx = (xs[0] + xs[1] + xs[2]) / 3f;
        float cz = (zs[0] + zs[1] + zs[2]) / 3f;
        float area2 = (xs[1] - xs[0]) * (zs[2] - zs[0]) - (xs[2] - xs[0]) * (zs[1] - zs[0]);
        float maxEdge2 = 0f;
        for (int e = 0; e < 3; e++) {
            float ddx = xs[(e + 1) % 3] - xs[e];
            float ddz = zs[(e + 1) % 3] - zs[e];
            maxEdge2 = Math.max(maxEdge2, ddx * ddx + ddz * ddz);
        }
        if (Math.abs(area2) > 1e-6f * maxEdge2) {
            float[] ox = new float[3];
            float[] oz = new float[3];
            float[] ex = new float[3];
            float[] ez = new float[3];
            for (int e = 0; e < 3; e++) {
                int a = e;
                int b = (e + 1) % 3;
                float ddx = xs[b] - xs[a];
                float ddz = zs[b] - zs[a];
                float len = (float) Math.sqrt(ddx * ddx + ddz * ddz);
                float nx = -ddz / len;
                float nz = ddx / len;
                float mx = (xs[a] + xs[b]) * 0.5f - cx;
                float mz = (zs[a] + zs[b]) * 0.5f - cz;
                if (nx * mx + nz * mz < 0f) {
                    nx = -nx;
                    nz = -nz;
                }
                ex[e] = ddx;
                ez[e] = ddz;
                ox[e] = xs[a] + nx * expand;
                oz[e] = zs[a] + nz * expand;
            }
            float limit = expand * 4f + (float) Math.sqrt(maxEdge2);
            float[] expanded = new float[9];
            for (int v = 0; v < 3; v++) {
                int prev = (v + 2) % 3;
                float d1x = ex[prev];
                float d1z = ez[prev];
                float d2x = ex[v];
                float d2z = ez[v];
                float det = d1x * d2z - d2x * d1z;
                float vx = xs[v];
                float vz = zs[v];
                if (Math.abs(det) > 1e-12f) {
                    float rx = ox[v] - ox[prev];
                    float rz = oz[v] - oz[prev];
                    float t = (rx * d2z - rz * d2x) / det;
                    vx = ox[prev] + d1x * t;
                    vz = oz[prev] + d1z * t;
                    float dvx = vx - xs[v];
                    float dvz = vz - zs[v];
                    float dist = (float) Math.sqrt(dvx * dvx + dvz * dvz);
                    if (dist > limit && dist > 0f) {
                        vx = xs[v] + dvx / dist * limit;
                        vz = zs[v] + dvz / dist * limit;
                    }
                }
                expanded[v * 3] = vx;
                expanded[v * 3 + 1] = tri[v * 3 + 1];
                expanded[v * 3 + 2] = vz;
            }
            return expanded;
        }
        // Degenerate XZ: farthest pair is the strip spine.
        float sx = xs[0];
        float sz = zs[0];
        float exx = xs[0];
        float ezz = zs[0];
        float best = -1f;
        for (int e = 0; e < 3; e++) {
            int a = e;
            int b = (e + 1) % 3;
            float ddx = xs[b] - xs[a];
            float ddz = zs[b] - zs[a];
            float d2 = ddx * ddx + ddz * ddz;
            if (d2 > best) {
                best = d2;
                sx = xs[a];
                sz = zs[a];
                exx = xs[b];
                ezz = zs[b];
            }
        }
        if (best <= 1e-18f) {
            return new float[] {
                sx - expand, 0f, sz - expand,
                sx + expand, 0f, sz - expand,
                sx + expand, 0f, sz + expand,
                sx - expand, 0f, sz + expand};
        }
        float len = (float) Math.sqrt(best);
        float nx = -(ezz - sz) / len * expand;
        float nz = (exx - sx) / len * expand;
        return new float[] {
            sx + nx, 0f, sz + nz,
            exx + nx, 0f, ezz + nz,
            exx - nx, 0f, ezz - nz,
            sx - nx, 0f, sz - nz};
    }

    /** Fills the thin TES cell-edge crack Recast otherwise erodes away. */
    private static void addSeamStitch(EsmFile.LoadedCell cell, FloatBuf recast, float minX, float maxX, float minY,
        float maxY) {
        float cellTes = LandRecord.CELL_SIZE;
        float half = 128f;
        float step = 128f;
        int gx0 = (int) Math.floor(minX / cellTes);
        int gx1 = (int) Math.ceil(maxX / cellTes);
        int gy0 = (int) Math.floor(minY / cellTes);
        int gy1 = (int) Math.ceil(maxY / cellTes);
        for (int gx = gx0; gx <= gx1; gx++) {
            float x = gx * cellTes;
            if (x < minX - 1f || x > maxX + 1f) {
                continue;
            }
            for (float y = minY; y < maxY; y += step) {
                float y1 = Math.min(y + step, maxY);
                addStitchQuad(cell, recast, x - half, y, x + half, y, x - half, y1, x + half, y1);
            }
        }
        for (int gy = gy0; gy <= gy1; gy++) {
            float y = gy * cellTes;
            if (y < minY - 1f || y > maxY + 1f) {
                continue;
            }
            for (float x = minX; x < maxX; x += step) {
                float x1 = Math.min(x + step, maxX);
                addStitchQuad(cell, recast, x, y - half, x1, y - half, x, y + half, x1, y + half);
            }
        }
    }

    private static void addStitchQuad(EsmFile.LoadedCell cell, FloatBuf recast, float x00, float y00, float x10,
        float y10, float x01, float y01, float x11, float y11) {
        addStitchVert(cell, recast, x00, y00);
        addStitchVert(cell, recast, x00, y01);
        addStitchVert(cell, recast, x10, y10);
        addStitchVert(cell, recast, x10, y10);
        addStitchVert(cell, recast, x00, y01);
        addStitchVert(cell, recast, x11, y11);
    }

    private static void addStitchVert(EsmFile.LoadedCell cell, FloatBuf recast, float tesX, float tesY) {
        recast.add(tesX * SCALE);
        recast.add(tesHeight(cell, tesX, tesY) * SCALE);
        recast.add(tesY * SCALE);
    }

    public static float tesHeight(EsmFile.LoadedCell cell, float tesX, float tesY) {
        LandRecord land = landRecord(cell, tesX, tesY);
        if (land == null) {
            return 0f;
        }
        int size = LandRecord.SIZE;
        float step = LandRecord.CELL_SIZE / (float) (size - 1);
        float lx = tesX - land.gridX * (float) LandRecord.CELL_SIZE;
        float ly = tesY - land.gridY * (float) LandRecord.CELL_SIZE;
        float fx = lx / step;
        float fy = ly / step;
        int x0 = Math.max(0, Math.min(size - 2, (int) Math.floor(fx)));
        int y0 = Math.max(0, Math.min(size - 2, (int) Math.floor(fy)));
        float tx = Math.max(0f, Math.min(1f, fx - x0));
        float ty = Math.max(0f, Math.min(1f, fy - y0));
        float h00 = land.height(x0, y0);
        float h10 = land.height(x0 + 1, y0);
        float h01 = land.height(x0, y0 + 1);
        float h11 = land.height(x0 + 1, y0 + 1);
        return h00 * (1f - tx) * (1f - ty) + h10 * tx * (1f - ty) + h01 * (1f - tx) * ty + h11 * tx * ty;
    }

    public static boolean walkableLand(EsmFile.LoadedCell cell, float tesX, float tesY) {
        if (cell == null || cell.interior || landRecord(cell, tesX, tesY) == null) {
            return false;
        }
        return tesHeight(cell, tesX, tesY) > WaterMesh.HEIGHT;
    }

    private static LandRecord landRecord(EsmFile.LoadedCell cell, float tesX, float tesY) {
        int gx = LandRecord.cellGrid(tesX);
        int gy = LandRecord.cellGrid(tesY);
        LandRecord land = landAt(cell, gx, gy);
        if (land == null && tesX == gx * (float) LandRecord.CELL_SIZE) {
            land = landAt(cell, gx - 1, gy);
        }
        if (land == null && tesY == gy * (float) LandRecord.CELL_SIZE) {
            land = landAt(cell, gx, gy - 1);
        }
        return land;
    }

    private static LandRecord landAt(EsmFile.LoadedCell cell, int gx, int gy) {
        if (cell == null) {
            return null;
        }
        if (cell.land != null && cell.land.gridX == gx && cell.land.gridY == gy) {
            return cell.land;
        }
        for (LandRecord land : cell.lands) {
            if (land.gridX == gx && land.gridY == gy) {
                return land;
            }
        }
        return null;
    }

    private static boolean landOverlap(LandRecord land, float minX, float maxX, float minY, float maxY) {
        float ox = land.gridX * (float) LandRecord.CELL_SIZE;
        float oy = land.gridY * (float) LandRecord.CELL_SIZE;
        float x1 = ox + LandRecord.CELL_SIZE;
        float y1 = oy + LandRecord.CELL_SIZE;
        return ox <= maxX && x1 >= minX && oy <= maxY && y1 >= minY;
    }

    private static void addLandTes(LandRecord land, FloatBuf recast, float minX, float maxX, float minY,
        float maxY) {
        int size = LandRecord.SIZE;
        float step = LandRecord.CELL_SIZE / (float) (size - 1);
        float ox = land.gridX * (float) LandRecord.CELL_SIZE;
        float oy = land.gridY * (float) LandRecord.CELL_SIZE;
        for (int y = 0; y < size - 1; y++) {
            float vy = oy + y * step;
            if (vy + step < minY || vy > maxY) {
                continue;
            }
            for (int x = 0; x < size - 1; x++) {
                float vx = ox + x * step;
                if (vx + step < minX || vx > maxX) {
                    continue;
                }
                addLandTesVert(recast, land, ox, oy, step, x, y);
                addLandTesVert(recast, land, ox, oy, step, x, y + 1);
                addLandTesVert(recast, land, ox, oy, step, x + 1, y);
                addLandTesVert(recast, land, ox, oy, step, x + 1, y);
                addLandTesVert(recast, land, ox, oy, step, x, y + 1);
                addLandTesVert(recast, land, ox, oy, step, x + 1, y + 1);
            }
        }
    }

    private static void addLandTesVert(FloatBuf recast, LandRecord land, float ox, float oy, float step, int x,
        int y) {
        recast.add((ox + x * step) * SCALE);
        recast.add(land.height(x, y) * SCALE);
        recast.add((oy + y * step) * SCALE);
    }

    static RecastConfig recastConfig() {
        float height = walkableHeight();
        float radius = walkableRadius();
        float climb = walkableClimb();
        return new RecastConfig(true, TILE_SIZE, TILE_SIZE, BORDER, PartitionType.WATERSHED, CELL_SIZE, CELL_HEIGHT,
            46f, true, true, true, height, radius, climb, 64 * CELL_SIZE * CELL_SIZE, 400 * CELL_SIZE * CELL_SIZE,
            12f, 1.3f, 6, true, 6f, 1f, new AreaModification(63));
    }

    private static LandRecord centerLand(EsmFile.LoadedCell cell) {
        if (cell.land != null && cell.land.gridX == cell.gridX && cell.land.gridY == cell.gridY) {
            return cell.land;
        }
        for (LandRecord land : cell.lands) {
            if (land.gridX == cell.gridX && land.gridY == cell.gridY) {
                return land;
            }
        }
        return cell.land;
    }

    private static void addLand(LandRecord land, FloatBuf gl) {
        int size = LandRecord.SIZE;
        float step = LandRecord.CELL_SIZE / (float) (size - 1);
        float ox = land.gridX * (float) LandRecord.CELL_SIZE;
        float oy = land.gridY * (float) LandRecord.CELL_SIZE;
        for (int y = 0; y < size - 1; y++) {
            for (int x = 0; x < size - 1; x++) {
                addLandVert(gl, land, ox, oy, step, x, y);
                addLandVert(gl, land, ox, oy, step, x + 1, y);
                addLandVert(gl, land, ox, oy, step, x, y + 1);
                addLandVert(gl, land, ox, oy, step, x + 1, y);
                addLandVert(gl, land, ox, oy, step, x + 1, y + 1);
                addLandVert(gl, land, ox, oy, step, x, y + 1);
            }
        }
    }

    private static void addLandVert(FloatBuf gl, LandRecord land, float ox, float oy, float step, int x, int y) {
        gl.add(ox + x * step);
        gl.add(land.height(x, y));
        gl.add(-(oy + y * step));
    }

    public static final class Result {
        public int polys;
        public int tiles;
        public String source = "none";
        public final List<float[]> tris = new ArrayList<>();
    }
}
