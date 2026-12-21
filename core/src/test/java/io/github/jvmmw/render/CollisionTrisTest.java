package io.github.jvmmw.render;

import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.collision.BoundingBox;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Slice 2 (Area B) of batch-next18: recast enable-side append for
 * live-placed refs.
 *
 * <p>Gap: CollisionTris snapshots placed colliders once at load
 * (AssetPrep.snapshot, render/AssetPrep.java:228-241) and offers only
 * clear-then-bake entry points (clear :20-22, bakeSnaps :41-44 and
 * the retained-tile variant :47-50 in render/CollisionTris.java) --
 * there is no append API, so a stage-1.5 live enable (drainLivePlace)
 * cooks Bullet but its tris never reach the recast store until the
 * next cell load. Upstream anchors @ f4bec41: apps/openmw/mwworld/
 * worldimp.cpp:718-729 (World::enable calls addObjectToScene at
 * :729); apps/openmw/mwworld/scene.cpp:1041-1047 (addObjectToScene
 * calls both addObject overloads -- render at :1046, physics and
 * navigator at :1047); scene.cpp:193-202 (navigator addObject: door
 * shapes :193-196 deferred, ground shapes :200-202).
 *
 * <p>Parent-owned wiring (this file mirrors it, never claims it
 * exists): CollisionTris extracts the per-snap chunk-build loop of
 * bakeInto (:64-92) into a private addChunk(tris, world, tileKey)
 * used by both bakeInto and the new public synchronized
 * appendSnap(Snap) -- null/empty guards mirroring :69 (snap/tris/
 * world null or tris.length &lt; 9 -&gt; no-op), no clear, GL world
 * stored as-is (gatherTesRecast converts GL-&gt;TES only at read
 * time, NavmeshBaker.java:249-251). CellSceneBuilder.drainLivePlace
 * calls node.updateWorld(parent.world) first, then appendSnap once
 * per new pending with the AssetPrep.java:237-238 snapshot shape,
 * then enqueues one NavmeshCache.rebakeTileLive per overlapped
 * tile; the stash-enable path gains no append call. appendSnap
 * has since landed (next18); the R1-R9 rows below do not compile
 * until the parent lands the next20 owner tagging described in
 * the next20 paragraph below. The bakeRecastTile rows compile
 * against today's NavmeshBaker.java:159-222.
 *
 * <p>Slice 2 of batch-next20: recast-disable removal via
 * owner-tagged chunks. Upstream anchors @ f4bec41:
 * apps/openmw/mwworld/worldimp.cpp:758-785 (World::disable) -&gt;
 * apps/openmw/mwworld/scene.cpp:1056-1079 (removeObjectFromScene)
 * -&gt; navigator/tilecache removeObject (identity erase +
 * changed-tile, tilecachedrecastmeshmanager.cpp:240-255 per
 * research); enable re-add is worldimp.cpp:718-729, already the
 * next18 append anchor above.
 *
 * <p>Parent-owned wiring (this file mirrors it, never claims it
 * exists): CollisionTris.Snap gains final Object owner with a
 * 4-arg (tris, world, tileKey, owner) ctor, the 3-arg delegating
 * owner = null so the next18 rows above compile unchanged;
 * Chunk gains final Object owner (null, set in addChunk from
 * snap.owner); new public synchronized
 * List&lt;BoundingBox&gt; removeSnapsByOwner(Object) after appendSnap
 * -- null owner -&gt; empty, otherwise removeIf(chunk.owner ==
 * owner) identity collecting new BoundingBox(chunk.aabb) copies.
 * The owner token is the CellRef instance by identity. Both
 * populations are tagged: the load bake (AssetPrep.snapshot
 * passes CollisionMesh.Pending.ref, itself threaded from
 * CellSceneBuilder.place) and the live drain (drainLivePlace
 * passes its ref); legacy bake(List&lt;Pending&gt;) chunks stay
 * owner-null and are never owner-removable. CellSceneBuilder
 * setRefEnabled (disable-success branch only, exterior +
 * navBakeDone gate), the recastRemoved re-append guard on the
 * stash-enable path, commitKeptTiles transfer,
 * NavmeshCache dirty-requeue, and every rebake enqueue stay
 * parent-owned GL-manual; the R1-R9 rows below pin only the
 * CollisionTris seam (removeSnapsByOwner bookkeeping against
 * the existing appendObjectTris/bakeSnaps/copyRetainedFrom read
 * paths).
 *
 * <p>Limitation: this suite calls only appendSnap read
 * back through the existing appendObjectTris (:126-134), the
 * existing bakeSnaps clear/retain entry points, and the existing
 * NavmeshBaker.bakeRecastTile(float[], int, int) over synthetic TES
 * soup (recast4j is pure Java). Matrix4 here is libGDX math only
 * (precedent LandMeshCoarseTest.java:139). No GL, no Bullet
 * natives, no CellSceneBuilder or NavmeshCache instance, no
 * executor/latch: drainLivePlace glue, the !live Bullet cook,
 * rebakeTileLive latch ordering and tile-range enqueue stay
 * GL-manual. Disable-side removal is pinned only at the
 * CollisionTris seam by the next20 R1-R9 rows (setRefEnabled /
 * drain / rebake-enqueue glue stays GL-manual); interior
 * (tesSpace=false) rebakes stay deferred as before.
 */
class CollisionTrisTest {
    private static final float EPS = 1e-4f;

    /** One right triangle: (0,0,0) (10,0,0) (0,0,10). Raw AABB x[0,10] z[0,10]. */
    private static float[] tri() {
        return new float[] {0f, 0f, 0f, 10f, 0f, 0f, 0f, 0f, 10f};
    }

    private static float[] query(CollisionTris collision, float minX, float maxX, float minZ, float maxZ) {
        FloatBuf buf = new FloatBuf();
        collision.appendObjectTris(minX, maxX, minZ, maxZ, buf);
        return buf.toArray();
    }

    /** Box covering both the origin triangle and its (100,20,300) translate. */
    private static float[] wide(CollisionTris collision) {
        return query(collision, -1000f, 1000f, -1000f, 1000f);
    }

    @Test
    void identityAppendOverlapsAndDisjointBoxExcluded() {
        CollisionTris collision = new CollisionTris();
        collision.appendSnap(new CollisionTris.Snap(tri(), new Matrix4(), 11L));

        // Identity world (new Matrix4()): verts pass through the
        // transform at CollisionTris.java:78 unchanged. Raw AABB
        // x[0,10] z[0,10]; +-1 pad (:87-88) -> x[-1,11] z[-1,11].
        // appendObjectTris skips iff max.x<minX || min.x>maxX ||
        // max.z<minZ || min.z>maxZ (:128-129).
        assertArrayEquals(tri(), query(collision, -5f, 5f, -5f, 5f), EPS);
        // Disjoint far box: padded max.x=11 < 20 -> excluded.
        assertEquals(0, query(collision, 20f, 30f, 20f, 30f).length);
        // Upper pad edge: minX=11 -> 11<11 false, included (without
        // the +1 pad max.x=10 < 11 would exclude); minX=12 -> 11<12
        // true, excluded.
        assertArrayEquals(tri(), query(collision, 11f, 20f, -5f, 5f), EPS);
        assertEquals(0, query(collision, 12f, 20f, -5f, 5f).length);
        // Lower pad edge: maxX=-1 -> -1>-1 false, included (without
        // the -1 pad min.x=0 > -1 would exclude); maxX=-2 -> -1>-2
        // true, excluded.
        assertArrayEquals(tri(), query(collision, -10f, -1f, -5f, 5f), EPS);
        assertEquals(0, query(collision, -10f, -2f, -5f, 5f).length);
        // Z pad edge, same arithmetic on z: minZ=11 included, 12 excluded.
        assertArrayEquals(tri(), query(collision, -5f, 5f, 11f, 20f), EPS);
        assertEquals(0, query(collision, -5f, 5f, 12f, 20f).length);
    }

    @Test
    void translatedAppendStoresGlVertsVerbatim() {
        CollisionTris collision = new CollisionTris();
        float[] src = tri();
        Matrix4 world = new Matrix4().setToTranslation(100f, 20f, 300f);
        collision.appendSnap(new CollisionTris.Snap(src, world, 22L));

        // setToTranslation(100,20,300) adds (100,20,300) per vert:
        // (0,0,0)->(100,20,300), (10,0,0)->(110,20,300),
        // (0,0,10)->(100,20,310). GL storage verbatim: +300 z stays
        // +300; the GL->TES z negation lives only in gatherTesRecast
        // (NavmeshBaker.java:249-251), never in the store.
        float[] expected = {100f, 20f, 300f, 110f, 20f, 300f, 100f, 20f, 310f};
        assertArrayEquals(expected, query(collision, 90f, 120f, 290f, 320f), EPS);
        // The TES-negated box (z in [-320,-290]) sees nothing.
        assertEquals(0, query(collision, 90f, 120f, -320f, -290f).length);
        // The chunk is a copy made at append time (bakeInto dst
        // copy, CollisionTris.java:74-83): mutating the source
        // matrix afterwards changes nothing.
        world.setToTranslation(999f, 999f, 999f);
        assertArrayEquals(expected, query(collision, 90f, 120f, 290f, 320f), EPS);
        // ...and the caller's source array is never written.
        assertArrayEquals(tri(), src, EPS);
    }

    @Test
    void appendsAccumulateAndBakeSnapsStillClears() {
        CollisionTris collision = new CollisionTris();
        collision.appendSnap(new CollisionTris.Snap(tri(), new Matrix4(), 1L));
        collision.appendSnap(new CollisionTris.Snap(tri(),
            new Matrix4().setToTranslation(100f, 20f, 300f), 2L));

        // No clear between appends: appendObjectTris walks chunks
        // in insertion order (CollisionTris.java:127), so the wide
        // box returns A (identity, 9 floats) then B ((100,20,300)
        // translate, 9 floats) = 18 floats.
        float[] both = {0f, 0f, 0f, 10f, 0f, 0f, 0f, 0f, 10f,
            100f, 20f, 300f, 110f, 20f, 300f, 100f, 20f, 310f};
        assertArrayEquals(both, wide(collision), EPS);

        // Contrast: bakeSnaps still clears first (:41-44), so only
        // the baked snap survives. Translation (0,0,500):
        // (0,0,0)->(0,0,500), (10,0,0)->(10,0,500), (0,0,10)->(0,0,510).
        collision.bakeSnaps(List.of(new CollisionTris.Snap(tri(),
            new Matrix4().setToTranslation(0f, 0f, 500f), 3L)));
        float[] onlyC = {0f, 0f, 500f, 10f, 0f, 500f, 0f, 0f, 510f};
        assertArrayEquals(onlyC, wide(collision), EPS);

        // Baking an empty list clears everything...
        collision.bakeSnaps(List.of());
        assertEquals(0, wide(collision).length);
        // ...and appendSnap still works afterwards.
        collision.appendSnap(new CollisionTris.Snap(tri(), new Matrix4(), 1L));
        assertArrayEquals(tri(), wide(collision), EPS);
    }

    @Test
    void appendGuardsAppendNothingAndThrowNothing() {
        CollisionTris collision = new CollisionTris();
        Matrix4 identity = new Matrix4();

        // Guards mirror bakeInto (CollisionTris.java:69):
        // snap/tris/world null or tris.length < 9 -> no-op.
        collision.appendSnap(null);
        collision.appendSnap(new CollisionTris.Snap(null, identity, 1L));
        collision.appendSnap(new CollisionTris.Snap(tri(), null, 1L));
        // 8 floats = 2 verts + 2 spare < 9 -> rejected; 0 floats likewise.
        collision.appendSnap(new CollisionTris.Snap(
            new float[] {0f, 0f, 0f, 10f, 0f, 0f, 0f, 0f}, identity, 1L));
        collision.appendSnap(new CollisionTris.Snap(new float[0], identity, 1L));
        assertEquals(0, wide(collision).length);

        // Boundary: exactly 9 floats (one triangle) is accepted.
        collision.appendSnap(new CollisionTris.Snap(tri(), identity, 1L));
        assertArrayEquals(tri(), wide(collision), EPS);

        // Invalid appends after a valid one disturb nothing.
        collision.appendSnap(null);
        collision.appendSnap(new CollisionTris.Snap(null, null, 9L));
        collision.appendSnap(new CollisionTris.Snap(new float[6], identity, 9L));
        assertArrayEquals(tri(), wide(collision), EPS);
    }

    @Test
    void tileKeySurvivesRetainFilterIffRetained() {
        // Key shape from AssetPrep.java:237-238 (and
        // CollisionTris.java:116): ((long) gridX << 32) ^ (gridY &
        // 0xffffffffL). gridX=-2, gridY=-9:
        // (-2<<32) = 0xFFFFFFFE_00000000;
        // (-9 & 0xffffffff) = 0x00000000_FFFFFFF7;
        // xor = 0xFFFFFFFE_FFFFFFF7.
        long key = ((long) -2 << 32) ^ (-9 & 0xffffffffL);
        // gridX=3, gridY=4: (3<<32) ^ 4 = 0x00000003_00000004.
        long otherKey = ((long) 3 << 32) ^ (4 & 0xffffffffL);

        // Retained: the retained-tile variant (:47-50) removes
        // chunks whose key is not in the retain set, so an appended
        // chunk with a retained key survives an empty re-bake.
        CollisionTris kept = new CollisionTris();
        kept.appendSnap(new CollisionTris.Snap(tri(), new Matrix4(), key));
        kept.bakeSnaps(List.of(), Set.of(key));
        assertArrayEquals(tri(), wide(kept), EPS);

        // Not retained (a different key): dropped.
        CollisionTris dropped = new CollisionTris();
        dropped.appendSnap(new CollisionTris.Snap(tri(), new Matrix4(), key));
        dropped.bakeSnaps(List.of(), Set.of(otherKey));
        assertEquals(0, wide(dropped).length);

        // Empty retain set: dropped.
        CollisionTris emptyRetained = new CollisionTris();
        emptyRetained.appendSnap(new CollisionTris.Snap(tri(), new Matrix4(), key));
        emptyRetained.bakeSnaps(List.of(), Set.<Long>of());
        assertEquals(0, wide(emptyRetained).length);

        // Null retain set: :48 removes every chunk -> dropped.
        CollisionTris nullRetained = new CollisionTris();
        nullRetained.appendSnap(new CollisionTris.Snap(tri(), new Matrix4(), key));
        nullRetained.bakeSnaps(List.of(), null);
        assertEquals(0, wide(nullRetained).length);

        // Mixed keys: each chunk rides its own snap key, so
        // retaining only keyK keeps A (identity) and drops B
        // ((100,20,300) translate) -- 9 floats, A verts only.
        CollisionTris mixed = new CollisionTris();
        mixed.appendSnap(new CollisionTris.Snap(tri(), new Matrix4(), key));
        mixed.appendSnap(new CollisionTris.Snap(tri(),
            new Matrix4().setToTranslation(100f, 20f, 300f), otherKey));
        mixed.bakeSnaps(List.of(), Set.of(key));
        assertArrayEquals(tri(), wide(mixed), EPS);
    }

    @Test
    void bakeRecastTileGuardsReturnNull() {
        // Guard at NavmeshBaker.java:160-162: packed null or
        // length < 9 -> null. (float[]) cast picks the soup
        // overload over bakeRecastTile(CollisionTris, ...).
        assertNull(NavmeshBaker.bakeRecastTile((float[]) null, 0, 0));
        assertNull(NavmeshBaker.bakeRecastTile(new float[6], 0, 0));
    }

    /**
     * Flat TES soup for recast tile (0,0): a 4x4 grid over the tile
     * extent TILE_SIZE*CELL_SIZE = 128*0.2 = 25.6 recast units
     * (NavmeshBaker.java:34, :175-176), step 25.6/4 = 6.4, each quad
     * two triangles in the addLandTes winding (:385-390) at height
     * 0. Size: 4*4 quads * 2 tris * 9 floats = 288 floats.
     */
    private static float[] flatGridSoup() {
        float[] soup = new float[288];
        int o = 0;
        for (int gy = 0; gy < 4; gy++) {
            for (int gx = 0; gx < 4; gx++) {
                float x0 = gx * 6.4f;
                float x1 = x0 + 6.4f;
                float y0 = gy * 6.4f;
                float y1 = y0 + 6.4f;
                // Tri (x0,y0) (x0,y1) (x1,y0), height 0.
                soup[o++] = x0; soup[o++] = 0f; soup[o++] = y0;
                soup[o++] = x0; soup[o++] = 0f; soup[o++] = y1;
                soup[o++] = x1; soup[o++] = 0f; soup[o++] = y0;
                // Tri (x1,y0) (x0,y1) (x1,y1), height 0.
                soup[o++] = x1; soup[o++] = 0f; soup[o++] = y0;
                soup[o++] = x0; soup[o++] = 0f; soup[o++] = y1;
                soup[o++] = x1; soup[o++] = 0f; soup[o++] = y1;
            }
        }
        return soup;
    }

    @Test
    void bakeRecastTileFlatSoupSanity() {
        float[] soup = flatGridSoup();
        assertEquals(288, soup.length);

        // The rebake body runs headless (recast4j pure Java,
        // NavmeshBaker.java:167-178) on synthetic flat soup.
        NavmeshCache.Tile tile = NavmeshBaker.bakeRecastTile(soup, 0, 0);
        assertNotNull(tile);
        // Hand-derived from the bake body: origin passthrough
        // (:193-194), tesSpace=true for the sqlite-space bake
        // (:197), input soup retained verbatim (:198).
        assertEquals(0, tile.x);
        assertEquals(0, tile.y);
        assertTrue(tile.tesSpace);
        assertSame(soup, tile.inputSoup);
        // Flat 25.6-wide soup survives erosion: border
        // 16*0.2 = 3.2 (BORDER :35, config :406) plus walkable
        // radius max(29.28,28.48)*sqrt(2)/34 = 29.28*1.41421/34
        // ~= 1.218 (HALF_X/HALF_Y :29-30, SCALE=1/34 :28) leaves
        // ~25.6 - 2*(3.2+1.218) ~= 16.8 units of interior, so the
        // npolys>0 gate (:185) passes and polys is copied (:199).
        assertTrue(tile.polys > 0);
        assertFalse(tile.tris.isEmpty());
        // Output tris (:212-214): per vertex (x, planY, height + LIFT),
        // height from detail.verts[vi*3+1]. Flat input stays flat:
        // every output height component is the same quantized value
        // (observed 19.6 = 0.4 detail height * (1/SCALE=34) + LIFT 6;
        // the exact quantization is recast-internal, so pin the
        // constancy, not the constant). Parent fix: the writer's
        // hand-derived 6.0 assumed unquantized heights.
        float h = tile.tris.get(0)[2];
        for (float[] t : tile.tris) {
            assertEquals(9, t.length);
            assertEquals(h, t[2], 0.01f);
            assertEquals(h, t[5], 0.01f);
            assertEquals(h, t[8], 0.01f);
        }
    }

    /** Assert one returned chunk-AABB copy against hand-padded min/max. */
    private static void assertBox(BoundingBox box, float minX, float minY, float minZ,
            float maxX, float maxY, float maxZ) {
        assertNotNull(box);
        assertEquals(minX, box.min.x, EPS);
        assertEquals(minY, box.min.y, EPS);
        assertEquals(minZ, box.min.z, EPS);
        assertEquals(maxX, box.max.x, EPS);
        assertEquals(maxY, box.max.y, EPS);
        assertEquals(maxZ, box.max.z, EPS);
    }

    // ---- batch-next20 slice 2: removeSnapsByOwner rows R1-R9 ----
    // Hand arithmetic shared below: tri() verts (0,0,0) (10,0,0)
    // (0,0,10) have raw AABB min(0,0,0) max(10,0,10); addChunk pads
    // +-1 (:106-107) -> min(-1,-1,-1) max(11,1,11). The (100,20,300)
    // translate gives verts (100,20,300) (110,20,300) (100,20,310),
    // raw min(100,20,300) max(110,20,310), padded min(99,19,299)
    // max(111,21,311). The (0,0,500) translate pads to
    // min(-1,-1,499) max(11,1,511).

    @Test
    void removeSnapsByOwnerR1BasicRemovesOnlyTaggedChunk() {
        Object tokA = new Object();
        Object tokB = new Object();
        CollisionTris collision = new CollisionTris();
        collision.appendSnap(new CollisionTris.Snap(tri(), new Matrix4(), 1L, tokA));
        collision.appendSnap(new CollisionTris.Snap(tri(),
            new Matrix4().setToTranslation(100f, 20f, 300f), 2L, tokB));

        List<BoundingBox> removed = collision.removeSnapsByOwner(tokA);
        assertEquals(1, removed.size());
        // A identity: min(-1,-1,-1) max(11,1,11) per header math.
        assertBox(removed.get(0), -1f, -1f, -1f, 11f, 1f, 11f);
        // Wide read-back is B only: 9 floats, (100,20,300) translate.
        float[] onlyB = {100f, 20f, 300f, 110f, 20f, 300f, 100f, 20f, 310f};
        assertArrayEquals(onlyB, wide(collision), EPS);
    }

    @Test
    void removeSnapsByOwnerR2UntaggedImmuneAndNullOwnerEmpty() {
        Object tokA = new Object();
        CollisionTris collision = new CollisionTris();
        // C untagged via the 3-arg ctor (owner null per spec),
        // (0,0,500) translate; A tagged identity.
        collision.appendSnap(new CollisionTris.Snap(tri(),
            new Matrix4().setToTranslation(0f, 0f, 500f), 3L));
        collision.appendSnap(new CollisionTris.Snap(tri(), new Matrix4(), 1L, tokA));

        List<BoundingBox> removed = collision.removeSnapsByOwner(tokA);
        assertEquals(1, removed.size());
        assertBox(removed.get(0), -1f, -1f, -1f, 11f, 1f, 11f);
        float[] onlyC = {0f, 0f, 500f, 10f, 0f, 500f, 0f, 0f, 510f};
        assertArrayEquals(onlyC, wide(collision), EPS);

        // Null owner -> empty, store unchanged (C still there).
        assertEquals(0, collision.removeSnapsByOwner(null).size());
        assertArrayEquals(onlyC, wide(collision), EPS);
    }

    @Test
    void removeSnapsByOwnerR3UnknownOwnerRemovesNothing() {
        Object tokA = new Object();
        CollisionTris collision = new CollisionTris();
        collision.appendSnap(new CollisionTris.Snap(tri(), new Matrix4(), 1L, tokA));

        assertEquals(0, collision.removeSnapsByOwner(new Object()).size());
        assertArrayEquals(tri(), wide(collision), EPS);
    }

    @Test
    void removeSnapsByOwnerR4IdempotentSecondRemoveEmpty() {
        Object tokA = new Object();
        Object tokB = new Object();
        CollisionTris collision = new CollisionTris();
        collision.appendSnap(new CollisionTris.Snap(tri(), new Matrix4(), 1L, tokA));
        collision.appendSnap(new CollisionTris.Snap(tri(),
            new Matrix4().setToTranslation(100f, 20f, 300f), 2L, tokB));
        float[] onlyB = {100f, 20f, 300f, 110f, 20f, 300f, 100f, 20f, 310f};

        assertEquals(1, collision.removeSnapsByOwner(tokA).size());
        assertArrayEquals(onlyB, wide(collision), EPS);
        // Second remove of the same owner: nothing left to take.
        assertEquals(0, collision.removeSnapsByOwner(tokA).size());
        assertArrayEquals(onlyB, wide(collision), EPS);
    }

    @Test
    void removeSnapsByOwnerR5MultiChunkOwnerInsertionOrder() {
        Object tok = new Object();
        CollisionTris collision = new CollisionTris();
        collision.appendSnap(new CollisionTris.Snap(tri(), new Matrix4(), 1L, tok));
        collision.appendSnap(new CollisionTris.Snap(tri(),
            new Matrix4().setToTranslation(100f, 20f, 300f), 2L, tok));

        List<BoundingBox> removed = collision.removeSnapsByOwner(tok);
        assertEquals(2, removed.size());
        // Insertion order: identity box first, translated box second
        // (min(99,19,299) max(111,21,311) per header math).
        assertBox(removed.get(0), -1f, -1f, -1f, 11f, 1f, 11f);
        assertBox(removed.get(1), 99f, 19f, 299f, 111f, 21f, 311f);
        assertEquals(0, wide(collision).length);
    }

    @Test
    void removeSnapsByOwnerR6RetainInterplayBothOrders() {
        Object tokA = new Object();
        Object tokB = new Object();

        // Order 1: retain-bake first. bakeSnaps(List.of(), {k1})
        // (:47-50) drops B (key 2 not retained), keeps A; removing
        // tokA then takes A: 1 box, wide empty.
        CollisionTris first = new CollisionTris();
        first.appendSnap(new CollisionTris.Snap(tri(), new Matrix4(), 1L, tokA));
        first.appendSnap(new CollisionTris.Snap(tri(),
            new Matrix4().setToTranslation(100f, 20f, 300f), 2L, tokB));
        first.bakeSnaps(List.of(), Set.of(1L));
        assertArrayEquals(tri(), wide(first), EPS);
        List<BoundingBox> removedFirst = first.removeSnapsByOwner(tokA);
        assertEquals(1, removedFirst.size());
        assertBox(removedFirst.get(0), -1f, -1f, -1f, 11f, 1f, 11f);
        assertEquals(0, wide(first).length);

        // Order 2: remove first, then retain-bake. Removing tokA
        // takes A leaving B; the retain-bake {k1} then drops B
        // (key 2) and adds nothing, so A is not resurrected.
        CollisionTris second = new CollisionTris();
        second.appendSnap(new CollisionTris.Snap(tri(), new Matrix4(), 1L, tokA));
        second.appendSnap(new CollisionTris.Snap(tri(),
            new Matrix4().setToTranslation(100f, 20f, 300f), 2L, tokB));
        assertEquals(1, second.removeSnapsByOwner(tokA).size());
        float[] onlyB = {100f, 20f, 300f, 110f, 20f, 300f, 100f, 20f, 310f};
        assertArrayEquals(onlyB, wide(second), EPS);
        second.bakeSnaps(List.of(), Set.of(1L));
        assertEquals(0, wide(second).length);
    }

    @Test
    void removeSnapsByOwnerR7CopyRetainedFromIndependence() {
        Object tokA = new Object();
        Object tokB = new Object();
        CollisionTris src = new CollisionTris();
        src.appendSnap(new CollisionTris.Snap(tri(), new Matrix4(), 1L, tokA));
        src.appendSnap(new CollisionTris.Snap(tri(),
            new Matrix4().setToTranslation(100f, 20f, 300f), 2L, tokB));
        float[] both = {0f, 0f, 0f, 10f, 0f, 0f, 0f, 0f, 10f,
            100f, 20f, 300f, 110f, 20f, 300f, 100f, 20f, 310f};
        assertArrayEquals(both, wide(src), EPS);

        // copyRetainedFrom ({k1}) shares the A Chunk instance into
        // dst (:53-62); removal is list-level in dst only and never
        // mutates the shared chunk, so src keeps both chunks.
        CollisionTris dst = new CollisionTris();
        dst.copyRetainedFrom(src, Set.of(1L));
        assertArrayEquals(tri(), wide(dst), EPS);
        List<BoundingBox> removed = dst.removeSnapsByOwner(tokA);
        assertEquals(1, removed.size());
        assertBox(removed.get(0), -1f, -1f, -1f, 11f, 1f, 11f);
        assertEquals(0, wide(dst).length);
        assertArrayEquals(both, wide(src), EPS);
    }

    @Test
    void removeSnapsByOwnerR8ReappendAfterRemoveNoDuplicate() {
        Object tok = new Object();
        CollisionTris collision = new CollisionTris();
        collision.appendSnap(new CollisionTris.Snap(tri(), new Matrix4(), 1L, tok));
        assertEquals(1, collision.removeSnapsByOwner(tok).size());
        assertEquals(0, wide(collision).length);

        // Stash-enable simulation: append the same snap again.
        // Wide must be A exactly once: 9 floats, not 18.
        collision.appendSnap(new CollisionTris.Snap(tri(), new Matrix4(), 1L, tok));
        assertEquals(9, wide(collision).length);
        assertArrayEquals(tri(), wide(collision), EPS);
    }

    @Test
    void removeSnapsByOwnerR9ClearInterplayAndRejectedAppend() {
        Object tok = new Object();
        CollisionTris collision = new CollisionTris();
        collision.appendSnap(new CollisionTris.Snap(tri(), new Matrix4(), 1L, tok));

        // bakeSnaps(List.of()) clears first (:41-44): wide 0, and
        // the later owner-remove finds nothing.
        collision.bakeSnaps(List.of());
        assertEquals(0, wide(collision).length);
        assertEquals(0, collision.removeSnapsByOwner(tok).size());

        // Guard row: rejected 8-float append with tok (addChunk
        // guard tris.length < 9, CollisionTris.java:86) appends
        // no chunk, so remove(tok) stays empty.
        collision.appendSnap(new CollisionTris.Snap(
            new float[] {0f, 0f, 0f, 10f, 0f, 0f, 0f, 0f}, new Matrix4(), 1L, tok));
        assertEquals(0, wide(collision).length);
        assertEquals(0, collision.removeSnapsByOwner(tok).size());
    }
}

