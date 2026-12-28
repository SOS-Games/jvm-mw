package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Adjusted owners on the single-file static readers (Slice D): the
 * static scans run on a throwaway {@link EsmFile}, so the BN retained
 * {@code owner:index} map dies with it and addressed resolution had
 * no owner for their refs. Each returned {@link EsmFile.LoadedCell}
 * now snapshots its refs' adjusted RefNums cell-locally
 * ({@link EsmFile.LoadedCell#adjustedRefNums}): owner 0 in the exact
 * {@code adjustRefNum} translation a one-file merged load computes
 * (loadcell.cpp:19-37 @ f4bec41), and the merged owners on merged
 * extractions and winners. Fixture helpers mirror
 * {@code AdjustedRefNumRetentionTest}.
 */
class StaticReaderAdjustedRefNumTest {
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

    @Test
    void staticInteriorRetainsSingleFileOwnersMatchingLoadPath() {
        byte[] master = contentFile(cellRecord("Merge Cell", 1, 0, 0,
            refBytes(1, "master_ref_a", 0f), refBytes(2, "master_ref_b", 10f),
            refBytes((1 << 24) | 9, "parent_byte_ref", 3f)));
        EsmFile.LoadedCell cell = EsmFile.loadInterior(new EsmReader(master), "Merge Cell");
        assertEquals(3, cell.refs.size());
        assertEquals(new ItemRefNum(1, 0), cell.adjustedRefNumOf(cell.refs.get(0)));
        assertEquals(new ItemRefNum(2, 0), cell.adjustedRefNumOf(cell.refs.get(1)));
        // One file, no parents: the top byte cannot name a parent
        // slot, so this is a (faulty) addition by the present file —
        // owner 0 with the index verbatim, top byte included, exactly
        // as upstream adjustRefNum leaves mIndex untouched in the
        // addition branch (loadcell.cpp:32-36) and as LuaHandleRegistry
        // .refNumOf computes it. A one-file merged load retains the
        // same key for this ref.
        assertEquals(new ItemRefNum((1 << 24) | 9, 0), cell.adjustedRefNumOf(cell.refs.get(2)));
        assertEquals(3, cell.adjustedRefNums.size());

        EsmFile merged = EsmFile.load(new EsmReader(master));
        EsmFile.LoadedCell mergedCell = merged.loadInterior("Merge Cell");
        for (int i = 0; i < cell.refs.size(); i++) {
            assertEquals(merged.adjustedRefNumOf(mergedCell.refs.get(i)),
                cell.adjustedRefNumOf(cell.refs.get(i)));
            assertEquals(merged.adjustedRefNumOf(mergedCell.refs.get(i)),
                mergedCell.adjustedRefNumOf(mergedCell.refs.get(i)));
        }
    }

    @Test
    void staticInteriorLeasedMovedRefRetainsOwner() {
        byte[] master = contentFile(
            cellRecord("Move Cell", 1, 0, 0, refBytes(1, "stay_ref", 0f)),
            cellRecord("", 0, 0, 0, movedRefBytes(7, "Move Cell", "leased_ref", 1f)));
        EsmFile.LoadedCell cell = EsmFile.loadInterior(new EsmReader(master), "Move Cell");
        assertEquals(2, cell.refs.size());
        assertEquals(new ItemRefNum(1, 0), cell.adjustedRefNumOf(cell.refs.get(0)));
        assertEquals("leased_ref", cell.refs.get(1).refId);
        assertEquals(new ItemRefNum(7, 0), cell.adjustedRefNumOf(cell.refs.get(1)));
        assertEquals(2, cell.adjustedRefNums.size());
    }

    @Test
    void staticExteriorRetainsOwners() {
        byte[] master = contentFile(cellRecord("", 0, 0, 0,
            refBytes(1, "ext_ref_a", 0f), refBytes(2, "ext_ref_b", 4f)));
        EsmFile.LoadedCell cell = EsmFile.loadExterior(new EsmReader(master), 0, 0, 0);
        assertEquals(2, cell.refs.size());
        assertEquals(new ItemRefNum(1, 0), cell.adjustedRefNumOf(cell.refs.get(0)));
        assertEquals(new ItemRefNum(2, 0), cell.adjustedRefNumOf(cell.refs.get(1)));
        assertEquals(2, cell.adjustedRefNums.size());
    }

    @Test
    void readAllExteriorCellsRetainsOwnersPerCell() {
        byte[] master = contentFile(
            cellRecord("", 0, 0, 0, refBytes(1, "a_ref", 0f)),
            cellRecord("", 0, 1, 0, refBytes(5, "b_ref", 0f), refBytes(6, "b_ref_b", 2f)));
        List<EsmFile.LoadedCell> cells = EsmFile.readAllExteriorCells(new EsmReader(master));
        assertEquals(2, cells.size());
        assertEquals(new ItemRefNum(1, 0), cells.get(0).adjustedRefNumOf(cells.get(0).refs.get(0)));
        assertEquals(1, cells.get(0).adjustedRefNums.size());
        assertEquals(new ItemRefNum(5, 0), cells.get(1).adjustedRefNumOf(cells.get(1).refs.get(0)));
        assertEquals(new ItemRefNum(6, 0), cells.get(1).adjustedRefNumOf(cells.get(1).refs.get(1)));
        assertEquals(2, cells.get(1).adjustedRefNums.size());
    }

    @Test
    void mergedExtractionAndWinnerCarryCellLocalOwners() {
        byte[] master = contentFile(cellRecord("Merge Cell", 1, 0, 0,
            refBytes(1, "master_ref_a", 0f), refBytes(2, "master_ref_b", 10f)));
        byte[] plugin = contentFile(cellRecord("Merge Cell", 1, 0, 0,
            refBytes((1 << 24) | 1, "plugin_ref", 5f), refBytes(3, "plugin_new_ref", 7f)));
        EsmFile file = EsmFile.loadAll(List.of(new EsmReader(master), new EsmReader(plugin)));
        EsmFile.LoadedCell cell = file.loadInterior("Merge Cell");
        assertEquals(new ItemRefNum(1, 0), cell.adjustedRefNumOf(cell.refs.get(0)));
        // Inherited ref: owner stays the defining master (0), matching
        // the merged retention — a cell-wide file index would give 1.
        assertEquals(new ItemRefNum(2, 0), cell.adjustedRefNumOf(cell.refs.get(1)));
        assertEquals(new ItemRefNum(3, 1), cell.adjustedRefNumOf(cell.refs.get(2)));
        for (CellRef ref : cell.refs) {
            assertEquals(file.adjustedRefNumOf(ref), cell.adjustedRefNumOf(ref));
        }
        EsmFile.LoadedCell winner = file.interiorCells.get("merge cell");
        assertTrue(winner != null);
        assertEquals(new ItemRefNum(2, 0), winner.adjustedRefNumOf(winner.refs.get(1)));
        assertEquals(file.adjustedRefNumOf(winner.refs.get(2)),
            winner.adjustedRefNumOf(winner.refs.get(2)));
    }

    @Test
    void cellSnapshotIsIdentityKeyedUnmodifiableAndScoped() {
        byte[] master = contentFile(cellRecord("Merge Cell", 1, 0, 0,
            refBytes(4, "only_ref", 0f)));
        EsmFile.LoadedCell cell = EsmFile.loadInterior(new EsmReader(master), "Merge Cell");
        assertThrows(UnsupportedOperationException.class, cell.adjustedRefNums::clear);
        // Identity, not equality: a distinct ref with the same FRMR
        // carries no row until a loader retains it.
        CellRef lookalike = new CellRef();
        lookalike.frmr = 4;
        lookalike.refId = "only_ref";
        assertNull(cell.adjustedRefNumOf(lookalike));
        assertNull(cell.adjustedRefNumOf(null));
        // Refs appended after hand-out are outside the scoped snapshot.
        CellRef appended = new CellRef();
        appended.frmr = 8;
        cell.refs.add(appended);
        assertNull(cell.adjustedRefNumOf(appended));
        assertEquals(1, cell.adjustedRefNums.size());
        // Bare cells read empty, never throw.
        EsmFile.LoadedCell bare = new EsmFile.LoadedCell();
        assertTrue(bare.adjustedRefNums.isEmpty());
        assertNull(bare.adjustedRefNumOf(new CellRef()));
    }
}
