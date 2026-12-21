package io.github.jvmmw.render;

import io.github.jvmmw.esm.CellRef;
import io.github.jvmmw.esm.EsmObject;
import io.github.jvmmw.esm.LandRecord;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Slice 2 pure collect (batch_next25_contract.md Slice 2): authored refs ->
 * grouped entries, no GL, no height sampling. Pins the production API the
 * parent must implement in {@code render/GroundcoverPlacer.java} (does not
 * exist yet):
 *
 * <pre>
 * public final class GroundcoverPlacer {
 *     public static final class Entry {
 *         public final float[] pos; public final float[] rot; public final float scale;
 *         public Entry(CellRef ref) { ... copy verbatim ... }
 *     }
 *     public static Map&lt;String,String&gt; index(List&lt;EsmObject&gt; objects);
 *     public static Map&lt;String,List&lt;Entry&gt;&gt; collect(Map&lt;String,String&gt; meshByStatId,
 *         Map&lt;Long,List&lt;CellRef&gt;&gt; refsByGrid, float size, float centerX, float centerY,
 *         float density);
 *     public static boolean isInChunkBorders(float[] pos, float centerX, float centerY,
 *         float size);
 * }
 * </pre>
 *
 * Density owner note (split note, binding): {@code collect} carries the one
 * DensityCalculator port. If the parent instead thins in Slice 1's store,
 * the Slice 3 caller must pass {@code density = 1.0f} on already-thinned
 * lists -- never thin twice. Rows here deliberately avoid the
 * density x duplicate-ref interaction (upstream re-checks density when a
 * thinned refnum is sighted again, groundcover.cpp:404).
 *
 * Upstream anchors @ f4bec41: mwrender/groundcover.cpp:373-430 (collect),
 * :262-288 (DensityCalculator), :309-324 (chunk borders), :40-46 (matrix,
 * not used here); mwrender/groundcover.hpp:37-47 (entry);
 * mwworld/groundcoverstore.cpp:27-50 (grass/ filter, exterior only).
 * gridKey replicates EsmFile.java:471-473 (private there; production must
 * widen it or replicate the formula).
 */
class GroundcoverPlacerTest {
    // ESM::Land::REAL_SIZE (groundcover.cpp:316); same value as LandRecord.CELL_SIZE.
    private static final float REAL = 8192f;
    private static final String MESH_A = "meshes/grass/a.nif";
    private static final String MESH_B = "meshes/grass/b.nif";

    private static EsmObject stat(String id, String rec, String model) {
        EsmObject o = new EsmObject();
        o.id = id;
        o.rec = rec;
        o.model = model;
        return o;
    }

    private static CellRef ref(int frmr, String refId, float x, float y, float z) {
        CellRef r = new CellRef();
        r.frmr = frmr;
        r.refId = refId;
        r.pos[0] = x;
        r.pos[1] = y;
        r.pos[2] = z;
        r.rot[0] = 0.1f;
        r.rot[1] = -0.2f;
        r.rot[2] = 0.3f;
        return r;
    }

    private static long key(int x, int y) {
        // EsmFile.java:471-473.
        return ((long) x << 32) ^ (y & 0xffffffffL);
    }

    private static Map<String, String> registryAB() {
        return GroundcoverPlacer.index(List.of(
            stat("grass_a", "STAT", "grass/a.nif"),
            stat("grass_b", "STAT", "grass/b.nif")));
    }

    private static int total(Map<String, List<GroundcoverPlacer.Entry>> byModel) {
        int n = 0;
        for (List<GroundcoverPlacer.Entry> entries : byModel.values()) {
            n += entries.size();
        }
        return n;
    }

    private static void assertBits(float expected, float actual, String what) {
        assertEquals(Float.floatToRawIntBits(expected), Float.floatToRawIntBits(actual), what);
    }

    private static void assertEntry(GroundcoverPlacer.Entry e, CellRef src) {
        for (int c = 0; c < 3; c++) {
            assertBits(src.pos[c], e.pos[c], "pos[" + c + "]");
            assertBits(src.rot[c], e.rot[c], "rot[" + c + "]");
        }
        assertBits(src.scale, e.scale, "scale");
    }

    private static List<Float> markers(List<GroundcoverPlacer.Entry> entries) {
        List<Float> out = new ArrayList<>();
        for (GroundcoverPlacer.Entry e : entries) {
            out.add(e.pos[0]);
        }
        return out;
    }

    // ---- index: groundcoverstore.cpp:27-50 ----

    @Test
    void indexAdmitsGrassStatBackslashAndCase() {
        // Normalize (lowercase, backslash->slash) then grass/ prefix, then
        // meshes/ prefixing: grass\Rem_WG_Grass_01.nif -> meshes/grass/rem_wg_grass_01.nif.
        Map<String, String> idx = GroundcoverPlacer.index(List.of(
            stat("Rem_WG_Grass_01", "STAT", "grass\\Rem_WG_Grass_01.nif")));
        assertEquals(Map.of("rem_wg_grass_01", "meshes/grass/rem_wg_grass_01.nif"), idx);
    }

    @Test
    void indexExcludesMeshesPrefixedModel() {
        // Prefix check runs BEFORE correctMeshPath (groundcoverstore.cpp:30-33):
        // meshes/grass/x.nif does not start with grass/ and is NOT groundcover.
        Map<String, String> idx = GroundcoverPlacer.index(List.of(
            stat("grass_x", "STAT", "meshes/grass/x.nif")));
        assertTrue(idx.isEmpty(), "meshes/-prefixed model must be excluded: " + idx);
    }

    @Test
    void indexExcludesNonGrassNonStatAndEmptyModel() {
        Map<String, String> idx = GroundcoverPlacer.index(List.of(
            stat("furn_rug_01", "STAT", "furn_rug_01.nif"),
            stat("grass_y", "FURN", "grass/y.nif"),
            stat("grass_empty", "STAT", "")));
        assertTrue(idx.isEmpty(), "non-grass STAT, non-STAT rec and empty model excluded: " + idx);
        assertTrue(GroundcoverPlacer.index(List.of()).isEmpty());
    }

    @Test
    void indexLaterStatWithSameIdOverwrites() {
        // Map assignment order (groundcoverstore.cpp:33,41): last STAT wins.
        Map<String, String> idx = GroundcoverPlacer.index(List.of(
            stat("Grass_A", "STAT", "grass/old.nif"),
            stat("GRASS_A", "STAT", "grass/new.nif")));
        assertEquals(Map.of("grass_a", "meshes/grass/new.nif"), idx);
    }

    // ---- R1 counts: verbatim authored transform, no height sampling ----

    @Test
    void r1HundredRefsBitIdenticalNoHeightSnap() {
        LandRecord land = LandRecord.flat(0, 0); // 65x65, heights all DEFAULT_HEIGHT (-2048)
        assertEquals(65 * 65, land.heights.length);
        List<CellRef> refs = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            CellRef r = ref(i + 1, "GRASS_A", i * 10f, i * 20f, 123.25f + i);
            if (i == 42) {
                r.scale = 2.0f;
            }
            refs.add(r);
        }
        Map<Long, List<CellRef>> byGrid = Map.of(key(0, 0), refs);
        Map<String, List<GroundcoverPlacer.Entry>> out =
            GroundcoverPlacer.collect(registryAB(), byGrid, 1f, 0.5f, 0.5f, 1.0f);
        assertEquals(1, out.size());
        List<GroundcoverPlacer.Entry> entries = out.get(MESH_A);
        assertNotNull(entries);
        assertEquals(100, entries.size());
        for (int i = 0; i < 100; i++) {
            assertEntry(entries.get(i), refs.get(i));
            // Authored z, never land.height (all -2048 here): a snapping
            // variant must fail this row.
            assertBits(123.25f + i, entries.get(i).pos[2], "z of ref " + i);
        }
        assertBits(2.0f, entries.get(42).scale, "scale copied verbatim");
        // Verbatim COPY: mutating the source ref afterwards must not leak in.
        refs.get(0).pos[0] = -999f;
        assertBits(0f, entries.get(0).pos[0], "entry pos is a copy, not an alias");
    }

    @Test
    void r5HeightfieldIrrelevance() {
        // collect has no LandRecord parameter at all (upstream groundcover.cpp
        // has no getHeightAt call); flat vs spiked land cannot change output.
        LandRecord flat = LandRecord.flat(0, 0);
        LandRecord spiked = LandRecord.flat(0, 0);
        // Ref xz (4096,4096) in cell (0,0) is vertex (32,32) of the 65x65 grid.
        spiked.heights[32 + 32 * LandRecord.SIZE] = 9999f;
        assertEquals(-2048f, flat.heights[32 + 32 * LandRecord.SIZE], 0f);
        CellRef src = ref(1, "grass_a", 4096f, 4096f, 42f);
        Map<Long, List<CellRef>> byGrid = Map.of(key(0, 0), List.of(src));
        List<GroundcoverPlacer.Entry> a =
            GroundcoverPlacer.collect(registryAB(), byGrid, 1f, 0.5f, 0.5f, 1.0f).get(MESH_A);
        List<GroundcoverPlacer.Entry> b =
            GroundcoverPlacer.collect(registryAB(), byGrid, 1f, 0.5f, 0.5f, 1.0f).get(MESH_A);
        assertEquals(1, a.size());
        assertEntry(a.get(0), src);
        assertEntry(b.get(0), src);
        assertBits(42f, a.get(0).pos[2], "authored z under flat land");
        assertBits(42f, b.get(0).pos[2], "authored z under spiked land");
    }

    // ---- R2 density stride: DensityCalculator groundcover.cpp:262-288 ----

    private static List<CellRef> numberedRefs(int fromFrmr, int count, float xStep) {
        List<CellRef> refs = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            int frmr = fromFrmr + i;
            refs.add(ref(frmr, "grass_a", frmr * xStep, 0f, 0f));
        }
        return refs;
    }

    @Test
    void r2DensityHalfKeepsEverySecondRef() {
        // Accumulator trace at 0.5 (:275-281): .5 skip, 1.0 keep (acc 0), ...
        // -> calls 2,4,6,8,10 kept (1-based), i.e. frmrs 2,4,6,8,10.
        Map<Long, List<CellRef>> byGrid = Map.of(key(0, 0), numberedRefs(1, 10, 100f));
        List<GroundcoverPlacer.Entry> entries =
            GroundcoverPlacer.collect(registryAB(), byGrid, 1f, 0.5f, 0.5f, 0.5f).get(MESH_A);
        assertEquals(List.of(200f, 400f, 600f, 800f, 1000f), markers(entries));
    }

    @Test
    void r2DensityQuarterKeepsEveryFourthRef() {
        // At 0.25: .25,.50,.75 skip; 1.00 keep -> calls 4 and 8 of 8 kept.
        Map<Long, List<CellRef>> byGrid = Map.of(key(0, 0), numberedRefs(1, 8, 100f));
        List<GroundcoverPlacer.Entry> entries =
            GroundcoverPlacer.collect(registryAB(), byGrid, 1f, 0.5f, 0.5f, 0.25f).get(MESH_A);
        assertEquals(List.of(400f, 800f), markers(entries));
    }

    @Test
    void r2DensityZeroOrNegativeKeepsNone() {
        // Early return groundcover.cpp:375-376 (mDensity <= 0).
        Map<Long, List<CellRef>> byGrid = Map.of(key(0, 0), numberedRefs(1, 10, 100f));
        assertEquals(0, total(GroundcoverPlacer.collect(registryAB(), byGrid, 1f, 0.5f, 0.5f, 0f)));
        assertEquals(0, total(GroundcoverPlacer.collect(registryAB(), byGrid, 1f, 0.5f, 0.5f, -0.5f)));
    }

    @Test
    void r2DensityAtLeastOneKeepsAll() {
        // mDensity >= 1 always enabled (:272-273), including above 1.
        Map<Long, List<CellRef>> byGrid = Map.of(key(0, 0), numberedRefs(1, 10, 100f));
        assertEquals(10, total(GroundcoverPlacer.collect(registryAB(), byGrid, 1f, 0.5f, 0.5f, 1.0f)));
        assertEquals(10, total(GroundcoverPlacer.collect(registryAB(), byGrid, 1f, 0.5f, 0.5f, 2.5f)));
    }

    @Test
    void r2DensityAccumulatorResetsPerCell() {
        // Reset per cell (:393). Cell (0,0) frmrs 1,2,3 at 0.5 keeps only 2
        // (acc ends at .5). With reset, cell (1,0) frmrs 11,12,13 keeps only
        // 12; without reset the carried .5 would keep 11 instead.
        // collect center (1, 0.5) size 2 iterates x in {0,1}, y in {-1,0}.
        Map<Long, List<CellRef>> byGrid = new LinkedHashMap<>();
        byGrid.put(key(0, 0), numberedRefs(1, 3, 100f));   // markers 100,200,300
        byGrid.put(key(1, 0), numberedRefs(11, 3, 100f));  // markers 1100,1200,1300
        List<GroundcoverPlacer.Entry> entries =
            GroundcoverPlacer.collect(registryAB(), byGrid, 2f, 1f, 0.5f, 0.5f).get(MESH_A);
        assertEquals(List.of(200f, 1200f), markers(entries));
    }

    // ---- R3 exclusion ----

    @Test
    void r3NonGrassAndUnknownRefsExcluded() {
        // Registry miss -> skip (:420-422), even when the STAT exists but its
        // model is not grass/, and when the id is entirely unknown.
        Map<String, String> registry = GroundcoverPlacer.index(List.of(
            stat("grass_a", "STAT", "grass/a.nif"),
            stat("furn_rug_01", "STAT", "furn_rug_01.nif")));
        List<CellRef> refs = List.of(
            ref(1, "grass_a", 100f, 0f, 0f),
            ref(2, "furn_rug_01", 200f, 0f, 0f),
            ref(3, "no_such_stat", 300f, 0f, 0f));
        Map<String, List<GroundcoverPlacer.Entry>> out =
            GroundcoverPlacer.collect(registry, Map.of(key(0, 0), refs), 1f, 0.5f, 0.5f, 1.0f);
        assertEquals(1, total(out));
        assertEquals(List.of(100f), markers(out.get(MESH_A)));
    }

    @Test
    void r3DeletedRefAbsentAndErasesEarlierDuplicate() {
        // DELE: deleted=true -> refs.erase(refnum) (:409-412).
        CellRef gone = ref(6, "grass_a", 600f, 0f, 0f);
        gone.deleted = true;
        CellRef kept = ref(5, "grass_a", 500f, 0f, 0f);
        CellRef eraseKept = ref(5, "grass_a", 999f, 0f, 0f);
        eraseKept.deleted = true;
        CellRef other = ref(7, "grass_a", 700f, 0f, 0f);
        Map<String, List<GroundcoverPlacer.Entry>> out = GroundcoverPlacer.collect(
            registryAB(), Map.of(key(0, 0), List.of(gone, kept, eraseKept, other)),
            1f, 0.5f, 0.5f, 1.0f);
        assertEquals(List.of(700f), markers(out.get(MESH_A)));
    }

    @Test
    void r3DuplicateFrmrLaterFileWins() {
        // refs[refnum] = ref overwrite (:414): second sighting replaces first.
        List<CellRef> refs = List.of(
            ref(7, "grass_a", 100f, 0f, 10f),
            ref(7, "grass_a", 200f, 0f, 20f));
        List<GroundcoverPlacer.Entry> entries = GroundcoverPlacer
            .collect(registryAB(), Map.of(key(0, 0), refs), 1f, 0.5f, 0.5f, 1.0f).get(MESH_A);
        assertEquals(1, entries.size());
        assertBits(200f, entries.get(0).pos[0], "later duplicate wins (x)");
        assertBits(20f, entries.get(0).pos[2], "later duplicate wins (z)");
    }

    @Test
    void r3DuplicateFrmrLaterModelWinsGrouping() {
        // Overwrite happens before grouping (:418-427): the survivor groups
        // under the LATER ref's model only.
        List<CellRef> refs = List.of(
            ref(8, "grass_a", 100f, 0f, 0f),
            ref(8, "grass_b", 200f, 0f, 0f));
        Map<String, List<GroundcoverPlacer.Entry>> out =
            GroundcoverPlacer.collect(registryAB(), Map.of(key(0, 0), refs), 1f, 0.5f, 0.5f, 1.0f);
        assertEquals(1, out.size());
        assertFalse(out.containsKey(MESH_A), "superseded model must have no group");
        assertEquals(List.of(200f), markers(out.get(MESH_B)));
    }

    @Test
    void r3RefsOutsideRequestedExteriorRangeExcluded() {
        // Interior-CELL filtering itself lives in Slice 1's store
        // (groundcoverstore.cpp:44-50 exterior only; Slice 1 T7). At this
        // layer the pin is range iteration (:384-386): only cell (0,0) is
        // visited for center (0.5,0.5) size 1, so refs keyed to any other
        // cell -- interior or exterior -- contribute nothing.
        Map<Long, List<CellRef>> byGrid = new LinkedHashMap<>();
        byGrid.put(key(0, 0), List.of(ref(1, "grass_a", 100f, 0f, 0f)));
        byGrid.put(key(5, 5), List.of(ref(2, "grass_a", 200f, 0f, 0f)));
        byGrid.put(key(-3, 2), List.of(ref(3, "grass_a", 300f, 0f, 0f)));
        List<GroundcoverPlacer.Entry> entries =
            GroundcoverPlacer.collect(registryAB(), byGrid, 1f, 0.5f, 0.5f, 1.0f).get(MESH_A);
        assertEquals(List.of(100f), markers(entries));
    }

    // ---- isInChunkBorders: groundcover.cpp:309-324 ----

    private static float[] posAtCell(float cellX, float cellY) {
        return new float[] {cellX * REAL, cellY * REAL, 0f};
    }

    @Test
    void bordersWholeCellChunkAlwaysPasses() {
        // size >= 1 on both axes -> true (:312-313), even far outside.
        assertTrue(GroundcoverPlacer.isInChunkBorders(posAtCell(0.99f, 0.01f), 0.5f, 0.5f, 1f));
        assertTrue(GroundcoverPlacer.isInChunkBorders(posAtCell(-0.5f, 5f), 0.5f, 0.5f, 1f));
        assertTrue(GroundcoverPlacer.isInChunkBorders(posAtCell(100f, -50f), 0f, 0f, 2f));
    }

    @Test
    void bordersFractionalChunkClipsStraddlers() {
        // Center (0.5,0.5) size 0.5: min (0.25,0.25), max (0.75,0.75).
        // Min side clips cellPos < min (:317-318); max side clips
        // cellPos >= max (:319-320). Boundaries: min kept, max clipped.
        assertTrue(GroundcoverPlacer.isInChunkBorders(posAtCell(0.5f, 0.5f), 0.5f, 0.5f, 0.5f));
        assertTrue(GroundcoverPlacer.isInChunkBorders(posAtCell(0.3f, 0.5f), 0.5f, 0.5f, 0.5f));
        assertFalse(GroundcoverPlacer.isInChunkBorders(posAtCell(0.2f, 0.5f), 0.5f, 0.5f, 0.5f));
        assertFalse(GroundcoverPlacer.isInChunkBorders(posAtCell(0.8f, 0.5f), 0.5f, 0.5f, 0.5f));
        assertFalse(GroundcoverPlacer.isInChunkBorders(posAtCell(0.5f, 0.2f), 0.5f, 0.5f, 0.5f));
        assertFalse(GroundcoverPlacer.isInChunkBorders(posAtCell(0.5f, 0.8f), 0.5f, 0.5f, 0.5f));
        // Exact boundaries (2048 = 0.25 cell, 6144 = 0.75 cell; exact in float).
        assertTrue(GroundcoverPlacer.isInChunkBorders(
            new float[] {2048f, 4096f, 0f}, 0.5f, 0.5f, 0.5f), "min boundary kept");
        assertFalse(GroundcoverPlacer.isInChunkBorders(
            new float[] {6144f, 4096f, 0f}, 0.5f, 0.5f, 0.5f), "max boundary clipped");
        assertTrue(GroundcoverPlacer.isInChunkBorders(
            new float[] {4096f, 2048f, 0f}, 0.5f, 0.5f, 0.5f), "min y boundary kept");
        assertFalse(GroundcoverPlacer.isInChunkBorders(
            new float[] {4096f, 6144f, 0f}, 0.5f, 0.5f, 0.5f), "max y boundary clipped");
    }

    @Test
    void r3BorderStraddlersClippedThroughCollect() {
        // Fractional size 0.5 at center (0.5,0.5): startCell floor(0.25)=0,
        // loop cellX < 0.5 visits only cell (0,0); border fn then clips.
        List<CellRef> refs = List.of(
            ref(1, "grass_a", 0.2f * REAL, 4096f, 0f),  // cellPos x .2 < min .25: clipped
            ref(2, "grass_a", 0.3f * REAL, 4096f, 0f),  // inside: kept
            ref(3, "grass_a", 0.8f * REAL, 4096f, 0f),  // cellPos x .8 >= max .75: clipped
            ref(4, "grass_a", 4096f, 0.9f * REAL, 0f)); // cellPos y .9 >= max .75: clipped
        List<GroundcoverPlacer.Entry> entries = GroundcoverPlacer
            .collect(registryAB(), Map.of(key(0, 0), refs), 0.5f, 0.5f, 0.5f, 1.0f).get(MESH_A);
        assertEquals(1, entries.size());
        assertEntry(entries.get(0), refs.get(1));
    }

    // ---- grouping, ordering, determinism ----

    @Test
    void groupingByModel() {
        // Survivors grouped by registry model (:418-427); refId lookup is
        // case-insensitive (mixed-case refIds below).
        List<CellRef> refs = List.of(
            ref(1, "GRASS_A", 100f, 0f, 0f),
            ref(2, "grass_b", 200f, 0f, 0f),
            ref(3, "Grass_A", 300f, 0f, 0f),
            ref(4, "GRASS_B", 400f, 0f, 0f));
        Map<String, List<GroundcoverPlacer.Entry>> out =
            GroundcoverPlacer.collect(registryAB(), Map.of(key(0, 0), refs), 1f, 0.5f, 0.5f, 1.0f);
        assertEquals(2, out.size());
        assertEquals(List.of(100f, 300f), markers(out.get(MESH_A)));
        assertEquals(List.of(200f, 400f), markers(out.get(MESH_B)));
    }

    @Test
    void survivorsOrderedByFrmrWithinCell() {
        // Upstream per-cell map is std::map<RefNum,CellRef> (:394), so
        // survivors append in refnum (frmr) order, not input list order.
        List<CellRef> refs = List.of(
            ref(30, "grass_a", 3000f, 0f, 0f),
            ref(10, "grass_a", 1000f, 0f, 0f),
            ref(20, "grass_a", 2000f, 0f, 0f));
        List<GroundcoverPlacer.Entry> entries = GroundcoverPlacer
            .collect(registryAB(), Map.of(key(0, 0), refs), 1f, 0.5f, 0.5f, 1.0f).get(MESH_A);
        assertEquals(List.of(1000f, 2000f, 3000f), markers(entries));
    }

    @Test
    void cellsIteratedXOuterThenYInner() {
        // Loop order (:384-386): cellX outer, cellY inner. Center (0,0)
        // size 2 starts at (-1,-1): order (-1,-1),(-1,0),(0,-1),(0,0).
        // Markers encode the cell; frmr order must NOT reorder across cells.
        Map<Long, List<CellRef>> byGrid = new LinkedHashMap<>();
        byGrid.put(key(0, 0), List.of(ref(1, "grass_a", 4000f, 0f, 0f)));
        byGrid.put(key(0, -1), List.of(ref(2, "grass_a", 3000f, 0f, 0f)));
        byGrid.put(key(-1, 0), List.of(ref(3, "grass_a", 2000f, 0f, 0f)));
        byGrid.put(key(-1, -1), List.of(ref(4, "grass_a", 1000f, 0f, 0f)));
        byGrid.put(key(1, 0), List.of(ref(5, "grass_a", 5000f, 0f, 0f))); // outside range
        List<GroundcoverPlacer.Entry> entries =
            GroundcoverPlacer.collect(registryAB(), byGrid, 2f, 0f, 0f, 1.0f).get(MESH_A);
        assertEquals(List.of(1000f, 2000f, 3000f, 4000f), markers(entries));
    }

    @Test
    void negativeCenterFloorsToStartCell() {
        // startCell = floor(center - size/2) (:382-383): (-0.5,-0.5) size 1
        // -> floor(-1.0) = -1, visits only cell (-1,-1).
        Map<Long, List<CellRef>> byGrid = new LinkedHashMap<>();
        byGrid.put(key(-1, -1), List.of(ref(1, "grass_a", 100f, 0f, 0f)));
        byGrid.put(key(0, 0), List.of(ref(2, "grass_a", 200f, 0f, 0f)));
        List<GroundcoverPlacer.Entry> entries =
            GroundcoverPlacer.collect(registryAB(), byGrid, 1f, -0.5f, -0.5f, 1.0f).get(MESH_A);
        assertEquals(List.of(100f), markers(entries));
    }

    @Test
    void deterministicSameInputSameOutputAndNoRandom() {
        Map<Long, List<CellRef>> byGrid = new LinkedHashMap<>();
        byGrid.put(key(0, 0), List.of(
            ref(3, "grass_b", 300f, 0f, 1f),
            ref(1, "grass_a", 100f, 0f, 2f),
            ref(2, "grass_a", 200f, 0f, 3f)));
        byGrid.put(key(1, 0), List.of(ref(9, "grass_b", 900f, 0f, 4f)));
        Map<String, List<GroundcoverPlacer.Entry>> first =
            GroundcoverPlacer.collect(registryAB(), byGrid, 2f, 1f, 0.5f, 1.0f);
        Map<String, List<GroundcoverPlacer.Entry>> second =
            GroundcoverPlacer.collect(registryAB(), byGrid, 2f, 1f, 0.5f, 1.0f);
        assertEquals(first.keySet(), second.keySet());
        assertEquals(2, first.size());
        for (String model : first.keySet()) {
            List<GroundcoverPlacer.Entry> a = first.get(model);
            List<GroundcoverPlacer.Entry> b = second.get(model);
            assertEquals(a.size(), b.size(), model);
            for (int i = 0; i < a.size(); i++) {
                for (int c = 0; c < 3; c++) {
                    assertBits(a.get(i).pos[c], b.get(i).pos[c], model + " pos[" + c + "] #" + i);
                    assertBits(a.get(i).rot[c], b.get(i).rot[c], model + " rot[" + c + "] #" + i);
                }
                assertBits(a.get(i).scale, b.get(i).scale, model + " scale #" + i);
            }
        }
        // Content pin: A = frmrs 1,2 of cell (0,0); B = frmr 3, then cell (1,0) frmr 9.
        assertEquals(List.of(100f, 200f), markers(first.get(MESH_A)));
        assertEquals(List.of(300f, 900f), markers(first.get(MESH_B)));
    }

    @Test
    void emptyInputsYieldEmptyNotNull() {
        Map<String, List<GroundcoverPlacer.Entry>> out = GroundcoverPlacer.collect(
            registryAB(), Map.of(), 1f, 0.5f, 0.5f, 1.0f);
        assertNotNull(out);
        assertTrue(out.isEmpty());
        Map<Long, List<CellRef>> byGrid = Map.of(key(0, 0), List.of(ref(1, "grass_a", 0f, 0f, 0f)));
        assertTrue(GroundcoverPlacer.collect(Map.of(), byGrid, 1f, 0.5f, 0.5f, 1.0f).isEmpty());
    }
}
