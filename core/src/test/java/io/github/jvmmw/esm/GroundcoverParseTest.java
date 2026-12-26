package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Slice 1 groundcover parse rows T1-T8 (batch_next25_contract.md, Slice 1)
 * from hand-built plugin bytes. No game data needed.
 * GroundcoverStore APIs used here are the contract-defined parent-wiring
 * names: isGroundcoverModel / groundcoverMesh /
 * load(List-of-Path, float) / meshByStatId / groundcoverByGrid, plus
 * EsmFile.LoadedCell.groundcoverByGrid. Synthetic bytes are written to
 * @TempDir files because load takes explicit Paths.
 *
 * OpenMW anchors @ f4bec41:
 * apps/openmw/mwworld/groundcoverstore.cpp:27-33 (grass/ prefix),
 * apps/openmw/mwworld/groundcoverstore.cpp:46-47 (exterior only),
 * apps/openmw/mwrender/groundcover.cpp:262-288 (DensityCalculator),
 * apps/openmw/mwrender/groundcover.cpp:375,393-422 (density, dedupe/DELE,
 * registry lookup), components/esm3/cellref.cpp:86 (XSCL clamp).
 */
class GroundcoverParseTest {
    private static final String GRASS_ID = "Rem_WG_Grass_01";
    private static final String GRASS_MODEL = "grass\\rem_wg_grass_01.nif";
    private static final String FURN_ID = "Furn_Rug_01";

    @TempDir
    Path tempDir;
    private int fileCounter;

    private static void recHeader(ByteArrayOutputStream out, String name, int size) {
        byte[] n = name.getBytes(StandardCharsets.US_ASCII);
        out.write(n, 0, 4);
        ByteBuffer b = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(size);
        b.putInt(0);
        b.putInt(0);
        byte[] h = b.array();
        out.write(h, 0, h.length);
    }

    private static void sub(ByteArrayOutputStream out, String name, byte[] data) {
        byte[] n = name.getBytes(StandardCharsets.US_ASCII);
        out.write(n, 0, 4);
        ByteBuffer b = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(data.length);
        out.write(b.array(), 0, 4);
        out.write(data, 0, data.length);
    }

    private static byte[] record(String name, byte[] subs) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        recHeader(out, name, subs.length);
        out.write(subs, 0, subs.length);
        return out.toByteArray();
    }

    private static byte[] concat(byte[]... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] part : parts) {
            out.write(part, 0, part.length);
        }
        return out.toByteArray();
    }

    private static byte[] cstring(String s) {
        return (s + "\0").getBytes(StandardCharsets.US_ASCII);
    }

    private static byte[] cellData(int flags, int gx, int gy) {
        return ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(flags).putInt(gx).putInt(gy).array();
    }

    private static byte[] floats(float... values) {
        ByteBuffer b = ByteBuffer.allocate(4 * values.length).order(ByteOrder.LITTLE_ENDIAN);
        for (float v : values) {
            b.putFloat(v);
        }
        return b.array();
    }

    private static byte[] statRecord(String id, String model) {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "NAME", cstring(id));
        sub(subs, "MODL", cstring(model));
        return record("STAT", subs.toByteArray());
    }

    private static byte[] refsSubsConcat(byte[]... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] part : parts) {
            out.write(part, 0, part.length);
        }
        return out.toByteArray();
    }

    private static byte[] placedRef(int frmr, String refId, float x, float y, float z) {
        return placedRef(frmr, refId, x, y, z, null);
    }

    private static byte[] placedRef(int frmr, String refId, float x, float y, float z, Float xscl) {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "FRMR", ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(frmr).array());
        sub(subs, "NAME", cstring(refId));
        if (xscl != null) {
            sub(subs, "XSCL", floats(xscl));
        }
        sub(subs, "DATA", floats(x, y, z, 0f, 0f, 0f));
        return subs.toByteArray();
    }

    private static byte[] deletedRef(int frmr, String refId) {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "FRMR", ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(frmr).array());
        sub(subs, "NAME", cstring(refId));
        sub(subs, "DELE", new byte[4]);
        return subs.toByteArray();
    }

    private static byte[] exteriorCellRecord(int gx, int gy, byte[] refsSubs) {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "NAME", new byte[1]);
        sub(subs, "DATA", cellData(0, gx, gy));
        subs.write(refsSubs, 0, refsSubs.length);
        return record("CELL", subs.toByteArray());
    }

    private static byte[] interiorCellRecord(String name, int gx, int gy, byte[] refsSubs) {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "NAME", cstring(name));
        // flags 1 = CELL_INTERIOR (EsmFile.java:29).
        sub(subs, "DATA", cellData(1, gx, gy));
        subs.write(refsSubs, 0, refsSubs.length);
        return record("CELL", subs.toByteArray());
    }

    private List<Path> writeFiles(byte[]... contents) throws Exception {
        List<Path> paths = new ArrayList<>();
        for (byte[] content : contents) {
            Path path = tempDir.resolve("gc" + fileCounter++ + ".esp");
            Files.write(path, content);
            paths.add(path);
        }
        return paths;
    }

    private GroundcoverStore storeFor(float density, byte[]... contents) throws Exception {
        return GroundcoverStore.load(writeFiles(contents), density);
    }

    // Mirrors the private EsmFile.gridKey formula (EsmFile.java:471).
    private static long gridKey(int x, int y) {
        return ((long) x << 32) ^ (y & 0xffffffffL);
    }

    private static List<CellRef> refsAt(GroundcoverStore store, int gx, int gy) {
        List<CellRef> refs = store.groundcoverByGrid.get(gridKey(gx, gy));
        return refs == null ? List.of() : refs;
    }

    private static List<Integer> frmrs(List<CellRef> refs) {
        List<Integer> out = new ArrayList<>();
        for (CellRef ref : refs) {
            out.add(ref.frmr);
        }
        return out;
    }

    private static CellRef byFrmr(List<CellRef> refs, int frmr) {
        CellRef found = null;
        for (CellRef ref : refs) {
            if (ref.frmr == frmr) {
                found = ref;
            }
        }
        assertNotNull(found, "frmr " + frmr);
        return found;
    }

    private static void assertPos(CellRef ref, float x, float y, float z) {
        assertEquals(x, ref.pos[0], 1e-6);
        assertEquals(y, ref.pos[1], 1e-6);
        assertEquals(z, ref.pos[2], 1e-6);
    }

    @Test
    void t1GrassStatRegistersByLowercaseIdToMeshesPath() throws Exception {
        // Expected: STAT NAME 'Rem_WG_Grass_01', MODL 'grass\rem_wg_grass_01.nif'
        // (backslash) -> meshByStatId['rem_wg_grass_01'] =
        // 'meshes/grass/rem_wg_grass_01.nif'. Uppercase model also admits
        // after normalize (lowercase + backslash-to-slash first).
        // OpenMW apps/openmw/mwworld/groundcoverstore.cpp:27-33 @ f4bec41.
        assertTrue(GroundcoverStore.isGroundcoverModel(GRASS_MODEL));
        assertTrue(GroundcoverStore.isGroundcoverModel("GRASS/Rem_WG_Grass_01.NIF"));
        assertEquals("meshes/grass/rem_wg_grass_01.nif",
            GroundcoverStore.groundcoverMesh(GRASS_MODEL));

        byte[] data = concat(
            record("TES3", new byte[0]),
            statRecord(GRASS_ID, GRASS_MODEL));
        // Input shape the registry builder consumes: EsmFile.load stores
        // STAT ids lowercase (EsmFile.java:932) with MODL as authored (:692).
        EsmFile file = EsmFile.load(new EsmReader(data));
        assertNotNull(file.objects.get("rem_wg_grass_01"));
        assertEquals(GRASS_MODEL, file.objects.get("rem_wg_grass_01").model);

        GroundcoverStore store = storeFor(1.0f, data);
        assertEquals("meshes/grass/rem_wg_grass_01.nif",
            store.meshByStatId.get("rem_wg_grass_01"));
        assertFalse(store.meshByStatId.containsKey(GRASS_ID));
    }

    @Test
    void t2MeshesPrefixedGrassModelIsNotGroundcover() throws Exception {
        // Expected: MODL 'meshes/grass/x.nif' -> NOT groundcover. The grass/
        // prefix check runs on the authored model before any meshes/
        // prefixing, so an already-prefixed path fails it.
        // OpenMW apps/openmw/mwworld/groundcoverstore.cpp:27-33 @ f4bec41.
        assertFalse(GroundcoverStore.isGroundcoverModel("meshes/grass/x.nif"));

        byte[] data = concat(
            record("TES3", new byte[0]),
            statRecord("Grass_X", "meshes/grass/x.nif"));
        GroundcoverStore store = storeFor(1.0f, data);
        assertTrue(store.meshByStatId.isEmpty());
    }

    @Test
    void t3NonGrassStatModelIsExcluded() throws Exception {
        // Expected: MODL 'furn_rug_01.nif' -> excluded from the registry.
        // OpenMW apps/openmw/mwworld/groundcoverstore.cpp:27-33 @ f4bec41.
        assertFalse(GroundcoverStore.isGroundcoverModel("furn_rug_01.nif"));

        byte[] data = concat(
            record("TES3", new byte[0]),
            statRecord(FURN_ID, "furn_rug_01.nif"));
        GroundcoverStore store = storeFor(1.0f, data);
        assertTrue(store.meshByStatId.isEmpty());
    }

    @Test
    void t4ExteriorCellKeepsThreeGrassInstancesAndErasesDeletedRef() throws Exception {
        // Expected at density 1.0, cell (0,0): frmrs [1,2,3] kept.
        // frmr 2 XSCL=3.0f -> clamped 2.0f; frmr 1 scale 1.0f (no XSCL).
        // frmr 5 (non-grass STAT) absent; frmr 4 erased by its DELE ref.
        // OpenMW apps/openmw/mwrender/groundcover.cpp:402-422 @ f4bec41;
        // XSCL clamp components/esm3/cellref.cpp:86 @ f4bec41
        // (EsmFile.java:2303 clamps to [0.5, 2]).
        byte[] data = concat(
            record("TES3", new byte[0]),
            statRecord(GRASS_ID, GRASS_MODEL),
            statRecord(FURN_ID, "furn_rug_01.nif"),
            exteriorCellRecord(0, 0, refsSubsConcat(
                placedRef(1, GRASS_ID, 100f, 200f, 300f),
                placedRef(2, GRASS_ID, 110f, 200f, 300f, 3.0f),
                placedRef(3, GRASS_ID, 120f, 200f, 300f),
                placedRef(4, GRASS_ID, 130f, 200f, 300f),
                placedRef(5, FURN_ID, 140f, 200f, 300f),
                deletedRef(4, GRASS_ID))));

        GroundcoverStore store = storeFor(1.0f, data);
        List<CellRef> refs = refsAt(store, 0, 0);
        assertEquals(List.of(1, 2, 3), frmrs(refs));
        assertPos(byFrmr(refs, 1), 100f, 200f, 300f);
        assertPos(byFrmr(refs, 2), 110f, 200f, 300f);
        assertPos(byFrmr(refs, 3), 120f, 200f, 300f);
        assertEquals(1.0f, byFrmr(refs, 1).scale, 1e-6);
        assertEquals(2.0f, byFrmr(refs, 2).scale, 1e-6);
        assertEquals(GRASS_ID, byFrmr(refs, 1).refId);
    }

    @Test
    void t5LaterFileMovesSameFrmrOnceAndDeleteErases() throws Exception {
        // Expected at density 1.0, cell (0,0): frmrs [1,3].
        // File 2 frmr 1 moved to (99,20,30) and appears once with the new
        // pos; file 2 DELE on frmr 2 removes it; frmr 3 unchanged.
        // OpenMW apps/openmw/mwrender/groundcover.cpp:394-415 @ f4bec41.
        byte[] file1 = concat(
            record("TES3", new byte[0]),
            statRecord(GRASS_ID, GRASS_MODEL),
            exteriorCellRecord(0, 0, refsSubsConcat(
                placedRef(1, GRASS_ID, 10f, 20f, 30f),
                placedRef(2, GRASS_ID, 40f, 50f, 60f),
                placedRef(3, GRASS_ID, 70f, 80f, 90f))));
        byte[] file2 = concat(
            record("TES3", new byte[0]),
            exteriorCellRecord(0, 0, refsSubsConcat(
                placedRef(1, GRASS_ID, 99f, 20f, 30f),
                deletedRef(2, GRASS_ID))));

        GroundcoverStore store = storeFor(1.0f, file1, file2);
        List<CellRef> refs = refsAt(store, 0, 0);
        assertEquals(List.of(1, 3), frmrs(refs));
        assertPos(byFrmr(refs, 1), 99f, 20f, 30f);
        assertPos(byFrmr(refs, 3), 70f, 80f, 90f);
    }

    @Test
    void t6DensityHalfKeepsIndices1And3Density1KeepsAllDensity0KeepsNone() throws Exception {
        // Expected, cell (0,0) frmrs 1..4 (pos x = 10*frmr):
        // density 0.5 -> frmrs [2,4] (0-based indices 1,3).
        //   Accumulator trace: frmr1 0.5<1 drop; frmr2 1.0 keep, acc 0;
        //   frmr3 0.5 drop; frmr4 1.0 keep, acc 0.
        // density 1.0 -> frmrs [1,2,3,4]; density 0 -> [].
        // OpenMW apps/openmw/mwrender/groundcover.cpp:262-288,375 @ f4bec41.
        byte[] data = concat(
            record("TES3", new byte[0]),
            statRecord(GRASS_ID, GRASS_MODEL),
            exteriorCellRecord(0, 0, refsSubsConcat(
                placedRef(1, GRASS_ID, 10f, 0f, 0f),
                placedRef(2, GRASS_ID, 20f, 0f, 0f),
                placedRef(3, GRASS_ID, 30f, 0f, 0f),
                placedRef(4, GRASS_ID, 40f, 0f, 0f))));
        List<Path> files = writeFiles(data);

        GroundcoverStore half = GroundcoverStore.load(files, 0.5f);
        assertEquals(List.of(2, 4), frmrs(refsAt(half, 0, 0)));
        assertPos(byFrmr(refsAt(half, 0, 0), 4), 40f, 0f, 0f);

        GroundcoverStore full = GroundcoverStore.load(files, 1.0f);
        assertEquals(List.of(1, 2, 3, 4), frmrs(refsAt(full, 0, 0)));

        GroundcoverStore none = GroundcoverStore.load(files, 0.0f);
        assertEquals(List.of(), frmrs(refsAt(none, 0, 0)));
    }

    @Test
    void t6DensityAccumulatorResetsPerCell() throws Exception {
        // Expected at density 0.5: cell (0,0) frmrs [2], cell (1,0) frmrs [2].
        // Cell (0,0) trace: drop frmr1 (0.5), keep frmr2 (1.0, acc 0),
        // drop frmr3 (0.5). Reset leaves acc 0 for cell (1,0): drop frmr1
        // (0.5), keep frmr2 (1.0, pos x=120). Without reset cell (1,0)
        // frmr1 would be kept instead (carried 0.5 + 0.5 = 1.0).
        // OpenMW apps/openmw/mwrender/groundcover.cpp:393 @ f4bec41.
        byte[] data = concat(
            record("TES3", new byte[0]),
            statRecord(GRASS_ID, GRASS_MODEL),
            exteriorCellRecord(0, 0, refsSubsConcat(
                placedRef(1, GRASS_ID, 10f, 0f, 0f),
                placedRef(2, GRASS_ID, 20f, 0f, 0f),
                placedRef(3, GRASS_ID, 30f, 0f, 0f))),
            exteriorCellRecord(1, 0, refsSubsConcat(
                placedRef(1, GRASS_ID, 110f, 0f, 0f),
                placedRef(2, GRASS_ID, 120f, 0f, 0f))));

        GroundcoverStore store = storeFor(0.5f, data);
        assertEquals(List.of(2), frmrs(refsAt(store, 0, 0)));
        assertEquals(List.of(2), frmrs(refsAt(store, 1, 0)));
        assertPos(byFrmr(refsAt(store, 1, 0), 2), 120f, 0f, 0f);
    }

    @Test
    void t7InteriorCellGrassRefsExcluded() throws Exception {
        // Expected: interior CELL (flags=1) with grass refs -> no
        // groundcover instances for (0,0); exterior only.
        // OpenMW apps/openmw/mwworld/groundcoverstore.cpp:46-47 @ f4bec41.
        byte[] data = concat(
            record("TES3", new byte[0]),
            statRecord(GRASS_ID, GRASS_MODEL),
            interiorCellRecord("gc interior", 0, 0, refsSubsConcat(
                placedRef(1, GRASS_ID, 10f, 20f, 30f),
                placedRef(2, GRASS_ID, 40f, 50f, 60f))));

        GroundcoverStore store = storeFor(1.0f, data);
        assertEquals(List.of(), frmrs(refsAt(store, 0, 0)));
    }

    @Test
    void t8GroundcoverInstancesStayOutOfLoadedCellRefsAndMask() throws Exception {
        // Expected: loadExterior refs stay frmrs [1,2] (grass + furniture,
        // the ordinary main-load refs) and refActiveMask length stays 2
        // after the caller assigns store.groundcoverByGrid (1 grass ref).
        // Groundcover instances live only in groundcoverByGrid, never in
        // refs, so collision/nav/pickup consumers see no change headlessly.
        byte[] data = concat(
            record("TES3", new byte[0]),
            statRecord(GRASS_ID, GRASS_MODEL),
            statRecord(FURN_ID, "furn_rug_01.nif"),
            exteriorCellRecord(0, 0, refsSubsConcat(
                placedRef(1, GRASS_ID, 10f, 20f, 30f),
                placedRef(2, FURN_ID, 40f, 50f, 60f))));

        EsmFile.LoadedCell cell = EsmFile.loadExterior(new EsmReader(data), 0, 0);
        assertTrue(cell.groundcoverByGrid.isEmpty());
        assertEquals(List.of(1, 2), frmrs(cell.refs));
        assertEquals(2, cell.refActiveMask().length);

        GroundcoverStore store = storeFor(1.0f, data);
        cell.groundcoverByGrid = store.groundcoverByGrid;

        assertEquals(List.of(1, 2), frmrs(cell.refs));
        assertEquals(2, cell.refActiveMask().length);
        assertTrue(cell.refActiveMask()[0]);
        assertTrue(cell.refActiveMask()[1]);
        assertEquals(List.of(1), frmrs(refsAt(store, 0, 0)));
    }

    @Test
    void t9GenerationStampMismatchClearsInPlaceAndRestamps() throws Exception {
        // Batch AA W2: a store built under generation A must not keep
        // serving its registry/placements once the merged content is
        // rebuilt as generation B (load-order change). Hand-computed:
        // storeFor(1.0, data) holds registry size 1 ('rem_wg_grass_01')
        // and frmrs [1] at (0,0). Same-stamp invalidate keeps both;
        // B-stamp invalidate clears both maps in place (same Map
        // objects, now empty), restamps, and a repeat at B is a no-op.
        byte[] data = concat(
            record("TES3", new byte[0]),
            statRecord(GRASS_ID, GRASS_MODEL),
            exteriorCellRecord(0, 0, refsSubsConcat(
                placedRef(1, GRASS_ID, 10f, 20f, 30f))));
        EsmFile genA = EsmFile.load(new EsmReader(data));
        EsmFile genB = EsmFile.load(new EsmReader(data));

        GroundcoverStore store = storeFor(1.0f, data);
        Map<String, String> registryRef = store.meshByStatId;
        Map<Long, List<CellRef>> placementsRef = store.groundcoverByGrid;
        store.bindContent(genA);

        assertFalse(store.isStaleFor(genA));
        assertFalse(store.invalidateFor(genA));
        assertEquals(1, registryRef.size());
        assertEquals(List.of(1), frmrs(refsAt(store, 0, 0)));

        assertTrue(store.isStaleFor(genB));
        assertTrue(store.invalidateFor(genB));
        assertTrue(registryRef.isEmpty());
        assertTrue(placementsRef.isEmpty());
        assertEquals(0, store.instanceCount());
        assertEquals(genB, store.contentStamp());

        assertFalse(store.isStaleFor(genB));
        assertFalse(store.invalidateFor(genB));
    }

    @Test
    void t10UnstampedStoreStaysFailOpen() throws Exception {
        // Never bound (legacy/test builds): no generation reads stale,
        // invalidate never clears, content intact.
        byte[] data = concat(
            record("TES3", new byte[0]),
            statRecord(GRASS_ID, GRASS_MODEL),
            exteriorCellRecord(0, 0, refsSubsConcat(
                placedRef(1, GRASS_ID, 10f, 20f, 30f))));
        EsmFile genB = EsmFile.load(new EsmReader(data));

        GroundcoverStore store = storeFor(1.0f, data);
        assertEquals(null, store.contentStamp());
        assertFalse(store.isStaleFor(genB));
        assertFalse(store.invalidateFor(genB));
        assertEquals("meshes/grass/rem_wg_grass_01.nif",
            store.meshByStatId.get("rem_wg_grass_01"));
        assertEquals(List.of(1), frmrs(refsAt(store, 0, 0)));

        // Binding then clearing the stamp returns to fail-open.
        store.bindContent(genB);
        store.bindContent(null);
        assertFalse(store.isStaleFor(genB));
        assertFalse(store.invalidateFor(genB));
        assertEquals(1, store.instanceCount());
    }

    @Test
    void t11NullCurrentGenerationReadsCurrent() throws Exception {
        // Stamped store vs null current: fail-open, nothing cleared.
        byte[] data = concat(
            record("TES3", new byte[0]),
            statRecord(GRASS_ID, GRASS_MODEL),
            exteriorCellRecord(0, 0, refsSubsConcat(
                placedRef(1, GRASS_ID, 10f, 20f, 30f))));
        EsmFile genA = EsmFile.load(new EsmReader(data));

        GroundcoverStore store = storeFor(1.0f, data);
        store.bindContent(genA);
        assertFalse(store.isStaleFor(null));
        assertFalse(store.invalidateFor(null));
        assertEquals(1, store.meshByStatId.size());
        assertEquals(List.of(1), frmrs(refsAt(store, 0, 0)));
    }
}
