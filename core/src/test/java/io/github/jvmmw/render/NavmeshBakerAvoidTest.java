package io.github.jvmmw.render;

import io.github.jvmmw.esm.EsmFile;

import com.badlogic.gdx.math.Matrix4;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.recast4j.recast.ConvexVolume;
import org.recast4j.recast.geom.SimpleInputGeomProvider;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Blocked-area stamping of AvoidNode triangles in NavmeshBaker.
 * Upstream registers avoid shapes as separate AreaType_null objects
 * (navigatorimpl.cpp:54-63, areatype.hpp:10 @ f4bec41) whose
 * triangles carry per-triangle area bytes into the tile mesh
 * (recastmeshbuilder.cpp:67-72 @ f4bec41) and stamp null spans at
 * rasterize time (makenavmesh.cpp:200-222 @ f4bec41). recast4j 1.5.7
 * has no per-triangle area channel (TriMesh/InputGeomProvider carry
 * verts+faces only; RecastVoxelization assigns the single walkable
 * areaMod to every soup triangle), so the baker stamps each avoid
 * triangle as a blocked convex volume — the channel RecastBuilder
 * applies via markConvexPolyArea after erosion, with the footprint
 * pre-expanded by the walkable radius to match upstream's
 * erode-after-rasterize order. Region building skips null cells, so
 * stamped footprints bake no polys. No avoid triangles = no volumes
 * = byte-identical bake (fail-open pins below).
 */
class NavmeshBakerAvoidTest {
    private static final float EPS = 1e-4f;

    private static SimpleInputGeomProvider geom() {
        return new SimpleInputGeomProvider(
            new float[] {0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f}, new int[] {0, 1, 2});
    }

    /** Recast-space right triangle at heights 2/3/4. */
    private static float[] tri() {
        return new float[] {0f, 2f, 0f, 10f, 3f, 0f, 0f, 4f, 10f};
    }

    private static double areaXZ(List<float[]> tris) {
        double a = 0;
        for (float[] tri : tris) {
            double x0 = tri[0], y0 = tri[1], x1 = tri[3], y1 = tri[4], x2 = tri[6], y2 = tri[7];
            a += Math.abs((x1 - x0) * (y2 - y0) - (x2 - x0) * (y1 - y0)) * 0.5;
        }
        return a;
    }

    private static boolean covers(List<float[]> tris, double px, double py) {
        for (float[] tri : tris) {
            double x0 = tri[0], y0 = tri[1], x1 = tri[3], y1 = tri[4], x2 = tri[6], y2 = tri[7];
            double d = (y1 - y2) * (x0 - x2) + (x2 - x1) * (y0 - y2);
            if (Math.abs(d) < 1e-12) {
                continue;
            }
            double a = ((y1 - y2) * (px - x2) + (x2 - x1) * (py - y2)) / d;
            double b = ((y2 - y0) * (px - x2) + (x0 - x2) * (py - y2)) / d;
            if (a >= -1e-6 && b >= -1e-6 && 1 - a - b >= -1e-6) {
                return true;
            }
        }
        return false;
    }

    @Test
    void stampGuardsAddNothing() {
        SimpleInputGeomProvider g = geom();
        assertEquals(0, NavmeshBaker.stampAvoidConvexVolumes(g, null));
        assertEquals(0, NavmeshBaker.stampAvoidConvexVolumes(g, new float[0]));
        assertEquals(0, NavmeshBaker.stampAvoidConvexVolumes(g, new float[8]));
        assertEquals(0, NavmeshBaker.stampAvoidConvexVolumes(null, tri()));
        assertTrue(g.convexVolumes().isEmpty());
    }

    @Test
    void stampOneVolumePerTriangleWithBlockedAreaAndPaddedBand() {
        SimpleInputGeomProvider g = geom();
        // Two triangles (18 floats) plus a trailing partial (5 floats, ignored).
        float[] two = new float[23];
        System.arraycopy(tri(), 0, two, 0, 9);
        System.arraycopy(tri(), 0, two, 9, 9);
        assertEquals(2, NavmeshBaker.stampAvoidConvexVolumes(g, two));
        assertEquals(2, g.convexVolumes().size());
        assertEquals(0, NavmeshBaker.AVOID_AREA);
        for (ConvexVolume vol : g.convexVolumes()) {
            assertEquals(9, vol.verts.length);
            // Y band = tri heights [2,4] padded one cell (0.2) each side.
            assertEquals(1.8f, vol.hmin, EPS);
            assertEquals(4.2f, vol.hmax, EPS);
            // AreaModification(0) fully overrides walkable area 63 to null.
            assertEquals(0, vol.areaMod.getMaskedValue());
            assertEquals(0, vol.areaMod.apply(63));
        }
    }

    @Test
    void offsetRightTriangleExactCorners() {
        float[] expanded = NavmeshBaker.offsetAvoidTriangle(tri(), 2f);
        assertEquals(9, expanded.length);
        // Offset lines x=-2, z=-2, x+z=10+2*sqrt(2); corners in winding order.
        float hyp = 10f + 2f + 2f * (float) Math.sqrt(2.0);
        assertEquals(-2f, expanded[0], 1e-3f);
        assertEquals(2f, expanded[1], EPS);
        assertEquals(-2f, expanded[2], 1e-3f);
        assertEquals(hyp, expanded[3], 1e-3f);
        assertEquals(3f, expanded[4], EPS);
        assertEquals(-2f, expanded[5], 1e-3f);
        assertEquals(-2f, expanded[6], 1e-3f);
        assertEquals(4f, expanded[7], EPS);
        assertEquals(hyp, expanded[8], 1e-3f);
    }

    @Test
    void offsetZeroExpandReturnsCopyAndDegeneratesBecomeStrips() {
        float[] src = tri();
        float[] copy = NavmeshBaker.offsetAvoidTriangle(src, 0f);
        assertArrayEquals(src, copy, EPS);
        assertFalse(copy == src);

        // Vertical wall: XZ collapses to segment x=5, z in [0,10].
        float[] wall = {5f, 0f, 0f, 5f, 10f, 0f, 5f, 5f, 10f};
        float[] strip = NavmeshBaker.offsetAvoidTriangle(wall, 2f);
        assertEquals(12, strip.length);
        float minX = Float.MAX_VALUE, maxX = -Float.MAX_VALUE;
        float minZ = Float.MAX_VALUE, maxZ = -Float.MAX_VALUE;
        for (int i = 0; i < strip.length; i += 3) {
            minX = Math.min(minX, strip[i]);
            maxX = Math.max(maxX, strip[i]);
            minZ = Math.min(minZ, strip[i + 2]);
            maxZ = Math.max(maxZ, strip[i + 2]);
        }
        assertEquals(3f, minX, EPS);
        assertEquals(7f, maxX, EPS);
        assertEquals(0f, minZ, EPS);
        assertEquals(10f, maxZ, EPS);

        // Point XZ: square of half-side expand around (5,5).
        float[] point = {5f, 0f, 5f, 5f, 1f, 5f, 5f, 2f, 5f};
        float[] square = NavmeshBaker.offsetAvoidTriangle(point, 2f);
        assertEquals(12, square.length);
        minX = Float.MAX_VALUE;
        maxX = -Float.MAX_VALUE;
        minZ = Float.MAX_VALUE;
        maxZ = -Float.MAX_VALUE;
        for (int i = 0; i < square.length; i += 3) {
            minX = Math.min(minX, square[i]);
            maxX = Math.max(maxX, square[i]);
            minZ = Math.min(minZ, square[i + 2]);
            maxZ = Math.max(maxZ, square[i + 2]);
        }
        assertEquals(3f, minX, EPS);
        assertEquals(7f, maxX, EPS);
        assertEquals(3f, minZ, EPS);
        assertEquals(7f, maxZ, EPS);
    }

    /** Flat TES soup for recast tile (0,0), mirroring CollisionTrisTest. */
    private static float[] flatGridSoup() {
        float[] soup = new float[288];
        int o = 0;
        for (int gy = 0; gy < 4; gy++) {
            for (int gx = 0; gx < 4; gx++) {
                float x0 = gx * 6.4f;
                float x1 = x0 + 6.4f;
                float y0 = gy * 6.4f;
                float y1 = y0 + 6.4f;
                soup[o++] = x0; soup[o++] = 0f; soup[o++] = y0;
                soup[o++] = x0; soup[o++] = 0f; soup[o++] = y1;
                soup[o++] = x1; soup[o++] = 0f; soup[o++] = y0;
                soup[o++] = x1; soup[o++] = 0f; soup[o++] = y0;
                soup[o++] = x0; soup[o++] = 0f; soup[o++] = y1;
                soup[o++] = x1; soup[o++] = 0f; soup[o++] = y1;
            }
        }
        return soup;
    }

    /** Avoid rect recast x/z in [9.6,16] at height 0 (two triangles). */
    private static float[] centerAvoid() {
        return new float[] {
            9.6f, 0f, 9.6f, 16f, 0f, 9.6f, 9.6f, 0f, 16f,
            16f, 0f, 9.6f, 16f, 0f, 16f, 9.6f, 0f, 16f};
    }

    @Test
    void bakeRecastTileStampBlocksCenterButNotCorner() {
        // Output tris are TES units (recast verts * 1/SCALE): tile spans
        // [0,870.4]; avoid rect -> TES [326.4,544]; center sample (435,435),
        // corner sample (200,200) outside the expanded footprint.
        float[] soup = flatGridSoup();
        NavmeshCache.Tile control = NavmeshBaker.bakeRecastTile(soup, 0, 0);
        NavmeshCache.Tile stamped = NavmeshBaker.bakeRecastTile(soup, centerAvoid(), 0, 0);
        assertNotNull(control);
        assertNotNull(stamped);
        assertTrue(control.polys > 0);
        assertTrue(stamped.polys > 0);
        assertTrue(covers(control.tris, 435, 435));
        assertFalse(covers(stamped.tris, 435, 435));
        assertTrue(covers(control.tris, 200, 200));
        assertTrue(covers(stamped.tris, 200, 200));
        assertTrue(areaXZ(stamped.tris) < areaXZ(control.tris));
    }

    @Test
    void bakeRecastTileEmptyAvoidIsByteIdenticalToLegacyOverload() {
        float[] soup = flatGridSoup();
        NavmeshCache.Tile legacy = NavmeshBaker.bakeRecastTile(soup, 0, 0);
        NavmeshCache.Tile empty = NavmeshBaker.bakeRecastTile(soup, new float[0], 0, 0);
        NavmeshCache.Tile nulled = NavmeshBaker.bakeRecastTile(soup, null, 0, 0);
        assertNotNull(legacy);
        assertNotNull(empty);
        assertNotNull(nulled);
        for (NavmeshCache.Tile other : new NavmeshCache.Tile[] {empty, nulled}) {
            assertEquals(legacy.polys, other.polys);
            assertEquals(legacy.tris.size(), other.tris.size());
            assertEquals(areaXZ(legacy.tris), areaXZ(other.tris), 0.01);
            assertArrayEquals(legacy.tris.get(0), other.tris.get(0), EPS);
        }
        // Guards unchanged on the stamped overload.
        assertNull(NavmeshBaker.bakeRecastTile(null, centerAvoid(), 0, 0));
        assertNull(NavmeshBaker.bakeRecastTile(new float[6], centerAvoid(), 0, 0));
    }

    @Test
    void gatherTesAvoidRecastConvertsAndFiltersByTileBox() {
        assertEquals(0, NavmeshBaker.gatherTesAvoidRecast(null, 0, 0).length);
        CollisionTris groundOnly = new CollisionTris();
        groundOnly.appendSnap(new CollisionTris.Snap(
            new float[] {10f, 0f, 10f, 110f, 0f, 10f, 10f, 0f, 110f}, new Matrix4(), 1L));
        assertEquals(0, NavmeshBaker.gatherTesAvoidRecast(groundOnly, 0, 0).length);

        // GL (10,0,10)(110,0,10)(10,0,110) -> recast (x, h, -z) * SCALE.
        CollisionTris collision = new CollisionTris();
        collision.appendSnap(new CollisionTris.Snap(
            new float[] {10f, 0f, 10f, 110f, 0f, 10f, 10f, 0f, 110f},
            new Matrix4(), 1L, null, true));
        float s = NavmeshBaker.SCALE;
        float[] expected = {10f * s, 0f, -10f * s, 110f * s, 0f, -10f * s, 10f * s, 0f, -110f * s};
        assertArrayEquals(expected, NavmeshBaker.gatherTesAvoidRecast(collision, 0, 0), EPS * 34f);

        // GL z in [400,600] misses tile (0,0)'s GL z box [-979,109] -> empty.
        CollisionTris far = new CollisionTris();
        far.appendSnap(new CollisionTris.Snap(
            new float[] {400f, 0f, 400f, 600f, 0f, 400f, 400f, 0f, 600f},
            new Matrix4(), 1L, null, true));
        assertEquals(0, NavmeshBaker.gatherTesAvoidRecast(far, 0, 0).length);
    }

    @Test
    void bakeRuntimeInteriorStampsAvoidSnap() {
        // Up-facing ground quad 1000x1000 GL (normal +Y); avoid quad
        // GL x/z in [400,600] at height 0. Runtime output tris are
        // (glX, -glZ, h): avoid center samples at (500,-500).
        float[] ground = {0f, 0f, 0f, 0f, 0f, 1000f, 1000f, 0f, 0f,
            1000f, 0f, 0f, 0f, 0f, 1000f, 1000f, 0f, 1000f};
        float[] avoidGl = {400f, 0f, 400f, 400f, 0f, 600f, 600f, 0f, 400f,
            600f, 0f, 400f, 400f, 0f, 600f, 600f, 0f, 600f};
        EsmFile.LoadedCell cell = new EsmFile.LoadedCell();
        cell.interior = true;

        CollisionTris plain = new CollisionTris();
        plain.appendSnap(new CollisionTris.Snap(ground, new Matrix4(), 1L));
        List<NavmeshCache.Tile> controlTiles = NavmeshBaker.bakeRuntime(plain, cell);
        CollisionTris withAvoid = new CollisionTris();
        withAvoid.appendSnap(new CollisionTris.Snap(ground, new Matrix4(), 1L));
        withAvoid.appendSnap(new CollisionTris.Snap(avoidGl, new Matrix4(), 1L, null, true));
        List<NavmeshCache.Tile> stampedTiles = NavmeshBaker.bakeRuntime(withAvoid, cell);

        assertFalse(controlTiles.isEmpty());
        assertEquals(controlTiles.size(), stampedTiles.size());
        List<float[]> control = new ArrayList<>();
        List<float[]> stamped = new ArrayList<>();
        for (NavmeshCache.Tile t : controlTiles) {
            control.addAll(t.tris);
        }
        for (NavmeshCache.Tile t : stampedTiles) {
            stamped.addAll(t.tris);
        }
        assertFalse(control.isEmpty());
        assertFalse(stamped.isEmpty());
        assertTrue(covers(control, 500, -500));
        assertFalse(covers(stamped, 500, -500));
        assertTrue(covers(control, 200, -200));
        assertTrue(covers(stamped, 200, -200));
        assertTrue(areaXZ(stamped) < areaXZ(control));
    }
}
