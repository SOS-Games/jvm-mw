package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Retained adjusted RefNums on merged loads (Slice W1): the
 * {@code owner:index} key computed by {@code adjustRefNum} at merge
 * time (loadcell.cpp:19-37 @ f4bec41) is parsed back into an
 * {@link ItemRefNum} per ref identity and exposed via
 * {@link EsmFile#adjustedRefNumOf} / {@link EsmFile#adjustedRefNumsSnapshot}
 * for the integrator's live-index sweep. Fixture helpers mirror
 * {@code EfMergeLoadTest}; the load-bearing cases are inherited
 * (parent-defined) refs keeping owner 0 inside a plugin-defined
 * winner cell, plugin-defined refs carrying the plugin index,
 * parent-slot overrides resolving to the parent file, and
 * replaced/erased instances dropping out of the snapshot.
 */
class AdjustedRefNumRetentionTest {
    private static void recHeader(ByteArrayOutputStream out, String name, int size) {
        byte[] n = name.getBytes(StandardCharsets.US_ASCII);
        out.write(n, 0, 4);
        byte[] h = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN).putInt(size).array();
        out.write(h, 0, h.length);
    }

    private static void sub(ByteArrayOutputStream out, String name, byte[] data) {
        byte[] n = name.getBytes(StandardCharsets.US_ASCII);
        out.write(n, 0, 4);
        byte[] h = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(data.length).array();
        out.write(h, 0, h.length);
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

    private static byte[] str(String s) {
        return (s + "\0").getBytes(StandardCharsets.US_ASCII);
    }

    private static byte[] contentFile(byte[]... records) {
        byte[][] parts = new byte[records.length + 1][];
        parts[0] = record("TES3", new byte[0]);
        System.arraycopy(records, 0, parts, 1, records.length);
        return concat(parts);
    }

    private static void plainRef(ByteArrayOutputStream subs, int frmr, String refId, float x) {
        sub(subs, "FRMR", ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(0, frmr).array());
        sub(subs, "NAME", str(refId));
        ByteBuffer data = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN);
        data.putFloat(0, x);
        sub(subs, "DATA", data.array());
    }

    private static byte[] refBytes(int frmr, String refId, float x) {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        plainRef(subs, frmr, refId, x);
        return subs.toByteArray();
    }

    private static byte[] movedRefBytes(int frmrRaw, String targetCell, String refId, float x) {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "MVRF", ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(0, frmrRaw).array());
        sub(subs, "CNDT", str(targetCell));
        plainRef(subs, frmrRaw, refId, x);
        return subs.toByteArray();
    }

    private static byte[] cellRecord(String name, int flags, int gridX, int gridY, byte[]... refs) {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "NAME", str(name));
        sub(subs, "DATA", ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(0, flags).putInt(4, gridX).putInt(8, gridY).array());
        for (byte[] ref : refs) {
            subs.write(ref, 0, ref.length);
        }
        return record("CELL", subs.toByteArray());
    }

    private static byte[] deleSubBytes() {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "DELE", new byte[4]);
        return subs.toByteArray();
    }

    private static byte[] deleRecord(String rec, byte[]... nameLikeSubs) {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        for (byte[] part : nameLikeSubs) {
            subs.write(part, 0, part.length);
        }
        byte[] dele = deleSubBytes();
        subs.write(dele, 0, dele.length);
        return record(rec, subs.toByteArray());
    }

    private static byte[] nameSub(String subName, String value) {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, subName, str(value));
        return subs.toByteArray();
    }

    private static byte[] cellDataSubs(int flags, int gridX, int gridY) {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "DATA", ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(0, flags).putInt(4, gridX).putInt(8, gridY).array());
        return subs.toByteArray();
    }

    @Test
    void inheritedPluginDefinedAndReplacedRefsRetainOwners() {
        byte[] master = contentFile(cellRecord("Merge Cell", 1, 0, 0,
            refBytes(1, "master_ref_a", 0f), refBytes(2, "master_ref_b", 10f)));
        // High byte 1 = parent slot 1 (master): replaces master_ref_a.
        // Plain frmr 3 is a plugin addition owned by the plugin (file 1).
        byte[] plugin = contentFile(cellRecord("Merge Cell", 1, 0, 0,
            refBytes((1 << 24) | 1, "plugin_ref", 5f), refBytes(3, "plugin_new_ref", 7f)));
        EsmFile file = EsmFile.loadAll(List.of(new EsmReader(master), new EsmReader(plugin)));
        EsmFile.LoadedCell cell = file.loadInterior("Merge Cell");
        assertEquals(3, cell.refs.size());
        assertEquals("plugin_ref", cell.refs.get(0).refId);
        assertEquals(new ItemRefNum(1, 0), file.adjustedRefNumOf(cell.refs.get(0)));
        // Inherited ref: winner identity comes from the plugin file, but
        // the zero parent byte keeps the defining master as owner (0) —
        // a cell-wide fileIndex derivation would wrongly give owner 1.
        assertEquals("master_ref_b", cell.refs.get(1).refId);
        assertEquals(new ItemRefNum(2, 0), file.adjustedRefNumOf(cell.refs.get(1)));
        assertEquals("plugin_new_ref", cell.refs.get(2).refId);
        assertEquals(new ItemRefNum(3, 1), file.adjustedRefNumOf(cell.refs.get(2)));
        // Snapshot keys are exactly the winner ref identities: the
        // replaced master_ref_a instance is gone (3 distinct winner
        // identities contained, size 3, no room for a fourth key).
        Map<CellRef, ItemRefNum> snapshot = file.adjustedRefNumsSnapshot();
        assertEquals(3, snapshot.size());
        for (CellRef ref : cell.refs) {
            assertTrue(snapshot.containsKey(ref), "snapshot must key winner ref " + ref.refId);
        }
    }

    @Test
    void exteriorRefsRetainPerFileOwners() {
        byte[] master = contentFile(cellRecord("", 0, 0, 0, refBytes(1, "master_ext_ref", 0f)));
        byte[] plugin = contentFile(cellRecord("", 0, 0, 0,
            refBytes(1, "plugin_ext_ref", 0f), refBytes(2, "plugin_ext_ref_b", 4f)));
        EsmFile file = EsmFile.loadAll(List.of(new EsmReader(master), new EsmReader(plugin)));
        EsmFile.LoadedCell ext = file.loadExterior(0, 0, 0);
        assertEquals(3, ext.refs.size());
        // Same raw frmr 1 in both files: zero parent byte in each file,
        // so each instance keeps its own defining file as owner.
        assertEquals(new ItemRefNum(1, 0), file.adjustedRefNumOf(ext.refs.get(0)));
        assertEquals(new ItemRefNum(1, 1), file.adjustedRefNumOf(ext.refs.get(1)));
        assertEquals(new ItemRefNum(2, 1), file.adjustedRefNumOf(ext.refs.get(2)));
    }

    @Test
    void secondPluginParentSlotResolvesToMiddleFileOwner() {
        byte[] master = contentFile(cellRecord("Merge Cell", 1, 0, 0,
            refBytes(9, "master_ref", 0f)));
        byte[] middle = contentFile(cellRecord("Merge Cell", 1, 0, 0,
            refBytes(9, "middle_ref9", 3f), refBytes(5, "middle_ref", 4f)));
        // File index 2, parent slot 2 = the middle file: owner parses
        // back to 1 even though the instance is defined by file 2, and
        // it replaces the middle file's ref 9 (not the master's ref 9,
        // which keeps owner 0 under its own adjusted key).
        byte[] top = contentFile(cellRecord("Merge Cell", 1, 0, 0,
            refBytes((2 << 24) | 9, "top_override_ref", 8f)));
        EsmFile file = EsmFile.loadAll(List.of(new EsmReader(master), new EsmReader(middle),
            new EsmReader(top)));
        EsmFile.LoadedCell cell = file.loadInterior("Merge Cell");
        assertEquals(3, cell.refs.size());
        assertEquals("master_ref", cell.refs.get(0).refId);
        assertEquals(new ItemRefNum(9, 0), file.adjustedRefNumOf(cell.refs.get(0)));
        assertEquals("top_override_ref", cell.refs.get(1).refId);
        assertEquals(new ItemRefNum(9, 1), file.adjustedRefNumOf(cell.refs.get(1)));
        assertEquals("middle_ref", cell.refs.get(2).refId);
        assertEquals(new ItemRefNum(5, 1), file.adjustedRefNumOf(cell.refs.get(2)));
        assertEquals(3, file.adjustedRefNumsSnapshot().size());
    }

    @Test
    void movedRefRetainsAdjustedOwnerAndReplacementIsForgotten() {
        byte[] master = contentFile(
            cellRecord("Move Cell", 1, 0, 0, refBytes(1, "stay_ref", 0f)),
            cellRecord("", 0, 0, 0, movedRefBytes(7, "Move Cell", "leased_v1", 1f)));
        byte[] plugin = contentFile(
            cellRecord("", 0, 0, 0, movedRefBytes((1 << 24) | 7, "Move Cell", "leased_v2", 2f)));
        EsmFile file = EsmFile.loadAll(List.of(new EsmReader(master), new EsmReader(plugin)));
        EsmFile.LoadedCell target = file.loadInterior("Move Cell");
        assertEquals(2, target.refs.size());
        assertEquals(new ItemRefNum(1, 0), file.adjustedRefNumOf(target.refs.get(0)));
        assertEquals("leased_v2", target.refs.get(1).refId);
        assertEquals(new ItemRefNum(7, 0), file.adjustedRefNumOf(target.refs.get(1)));
        // Leased v1 instance was replaced by v2: only the two winner
        // identities remain in the snapshot.
        assertEquals(2, file.adjustedRefNumsSnapshot().size());
    }

    @Test
    void erasedCellDropsRetainedRefNumsIncludingLeased() {
        byte[] master = contentFile(
            cellRecord("Doomed Cell", 1, 0, 0,
                refBytes(1, "doomed_ref_a", 0f), refBytes(2, "doomed_ref_b", 1f)),
            cellRecord("", 0, 0, 0, movedRefBytes(7, "Doomed Cell", "doomed_lease", 2f)));
        byte[] plugin = contentFile(deleRecord("CELL", nameSub("NAME", "Doomed Cell"),
            cellDataSubs(1, 0, 0)));
        EsmFile file = EsmFile.loadAll(List.of(new EsmReader(master), new EsmReader(plugin)));
        assertThrows(IllegalStateException.class, () -> file.loadInterior("Doomed Cell"));
        assertTrue(file.adjustedRefNumsSnapshot().isEmpty(),
            "erased plain and leased refs must drop their retained RefNums");
    }

    @Test
    void erasedOriginStripsLeasedRefRetention() {
        byte[] master = contentFile(
            cellRecord("Safe Cell", 1, 0, 0),
            cellRecord("", 0, 0, 0, movedRefBytes(7, "Safe Cell", "leased_ref", 1f)));
        byte[] plugin = contentFile(deleRecord("CELL", nameSub("NAME", ""), cellDataSubs(0, 0, 0)));
        EsmFile file = EsmFile.loadAll(List.of(new EsmReader(master), new EsmReader(plugin)));
        assertEquals(0, file.loadInterior("Safe Cell").refs.size());
        assertTrue(file.adjustedRefNumsSnapshot().isEmpty(),
            "lease stripped with its erased origin cell must drop its retained RefNum");
    }

    @Test
    void singleFileLoadRetainsOwnerZeroAndSnapshotIsACopy() {
        byte[] master = contentFile(cellRecord("Merge Cell", 1, 0, 0,
            refBytes(4, "only_ref", 0f)));
        EsmFile file = EsmFile.load(new EsmReader(master));
        EsmFile.LoadedCell cell = file.loadInterior("Merge Cell");
        assertEquals(new ItemRefNum(4, 0), file.adjustedRefNumOf(cell.refs.get(0)));
        Map<CellRef, ItemRefNum> snapshot = file.adjustedRefNumsSnapshot();
        assertEquals(1, snapshot.size());
        assertThrows(UnsupportedOperationException.class, snapshot::clear);
        // The failed mutation must not disturb the loader's retention.
        assertEquals(new ItemRefNum(4, 0), file.adjustedRefNumOf(cell.refs.get(0)));
        assertEquals(1, file.adjustedRefNumsSnapshot().size());
    }

    @Test
    void refsOutsideMergedLoadsHaveNoRetainedRefNum() {
        EsmFile bare = new EsmFile();
        assertNull(bare.adjustedRefNumOf(new CellRef()));
        assertNull(bare.adjustedRefNumOf(null));
        assertTrue(bare.adjustedRefNumsSnapshot().isEmpty());
    }
}
