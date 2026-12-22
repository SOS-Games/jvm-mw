package io.github.jvmmw.save;

import io.github.jvmmw.esm.CellRef;
import io.github.jvmmw.esm.CellRefLock;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * PlacedLockByCellSection round-trips over in-memory streams
 * (batch next13 slice 2: placed-lock persistence, multi-cell scope,
 * save v8 additive tail after the v7 enabled-by-cell tail).
 *
 * <p>Upstream anchors @ f4bec41: components/esm3/cellref.cpp:231-245
 * (save FLTV/KNAM/TNAM/UNAM), :80-132 + :156-164 (load, incl. the
 * ZeroLock decode), :13 (ZeroLock = Integer.MAX_VALUE), :266-270
 * (blank defaults). The section mirrors save/PlacedLockSection.java
 * shape (record, collect, count-prefixed IO, five lock-slice fields)
 * with a cellKey string per record, written cellKey first, then the
 * v2 field order (takeKey, lockLevelForSave, locked, key, trap,
 * referenceBlocked); the multi-cell rationale mirrors
 * PlacedEnabledByCellSection (per-cell retention keyed by
 * cellKey+takeKey, because {@link CellRef#takeKey()} (esm/
 * CellRef.java:77-79, {@code frmr:refId:pos}) carries no cell name).
 * The v2 current-cell section stays written and read for
 * back-compat; on a v8 read the by-cell section is the superset for
 * visited cells.
 *
 * <p>Limitations (contract slice 2): the JvmMwApp accumulator
 * ({@code placedLocksByCellRecords} merge), the apply-before-begin
 * hooks at loadCell/loadExterior/walk, the {@code applySnapshot}
 * seeding (v2 apply still wins post-begin), and the exterior
 * descriptorMatches fix have no headless seam (precedent
 * PlacedEnabledByCellTest.java:44-47) and stay GL-manual close-out.
 * Section + SaveFormat behaviour is fully pinned here. Known cloned
 * limitations: within-session cell revisit without save/load still
 * resets locks (accumulator seeded only in applySnapshot, same hole
 * as v7 enabled today); unplaced refs are neither collected nor
 * refreshed; stale retained records survive for refs that vanish
 * from placement; MAX_COUNT 1M cap. Cases hand-computed from the
 * count+fields wire shape; arithmetic shown per case.
 */
class PlacedLockByCellTest {

    private static CellRef ref(int frmr, String refId) {
        CellRef ref = new CellRef();
        ref.frmr = frmr;
        ref.refId = refId;
        return ref;
    }

    private static byte[] writeBytes(
            List<PlacedLockByCellSection.PlacedLockByCell> locks) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(baos);
        PlacedLockByCellSection.write(out, locks);
        out.flush();
        return baos.toByteArray();
    }

    private static List<PlacedLockByCellSection.PlacedLockByCell> readBytes(byte[] bytes)
            throws IOException {
        return PlacedLockByCellSection.read(
                new DataInputStream(new ByteArrayInputStream(bytes)));
    }

    // Empty section: just the int count. 0 records -> 4 bytes on the wire.
    @Test
    void emptyListRoundTrips() throws IOException {
        byte[] bytes = writeBytes(List.of());
        assertEquals(4, bytes.length);
        assertEquals(List.of(), readBytes(bytes));
        assertEquals(List.of(), PlacedLockByCellSection.collect("I:cell_a", List.of()));
        assertEquals(List.of(), PlacedLockByCellSection.collect("I:cell_a", null));
    }

    // One record round-trips field for field; non-ASCII cellKey,
    // takeKey, and key prove the UTF-8 string codec (int byte
    // length + bytes). CellKey "I:clé_cell" is 10 chars but 11
    // UTF-8 bytes (é = 2 bytes); takeKey "7:clé_door:1.0:2.0:3.0"
    // is 22 chars but 23 UTF-8 bytes; key "iron_kéy" is 8 chars
    // but 9 UTF-8 bytes; trap "fire_trap" is 9 ASCII bytes.
    // Wire: count int (4) + cellKey (4+11) + takeKey (4+23)
    // + lockLevelForSave int (4) + locked boolean (1)
    // + key (4+9) + trap (4+9) + referenceBlocked int (4) = 81.
    @Test
    void roundTripPreservesAllFields() throws IOException {
        PlacedLockByCellSection.PlacedLockByCell lock =
                new PlacedLockByCellSection.PlacedLockByCell(
                        "I:clé_cell", "7:clé_door:1.0:2.0:3.0", 25, true,
                        "iron_kéy", "fire_trap", 3);
        byte[] bytes = writeBytes(List.of(lock));
        assertEquals(4 + (4 + 11) + (4 + 23) + 4 + 1 + (4 + 9) + (4 + 9) + 4,
                bytes.length);
        assertEquals(81, bytes.length);
        List<PlacedLockByCellSection.PlacedLockByCell> restored = readBytes(bytes);
        assertEquals(List.of(lock), restored);
        PlacedLockByCellSection.PlacedLockByCell back = restored.get(0);
        assertEquals("I:clé_cell", back.cellKey());
        assertEquals("7:clé_door:1.0:2.0:3.0", back.takeKey());
        assertEquals(25, back.lockLevelForSave());
        assertTrue(back.locked());
        assertEquals("iron_kéy", back.key());
        assertEquals("fire_trap", back.trap());
        assertEquals(3, back.referenceBlocked());
    }

    // ZERO_LOCK (cellref.cpp:13, :235-238): locked at level 0
    // encodes as Integer.MAX_VALUE (2^31 - 1) via
    // CellRefLock.lockLevelForSave; the saved encoding round-trips
    // unchanged, and lockLevelAfterLoad decodes it back to 0 with
    // locked still set.
    @Test
    void zeroLockEncodeDecode() throws IOException {
        CellRef ref = ref(3, "door_zero");
        ref.locked = true;
        ref.lockLevel = 0;
        List<PlacedLockByCellSection.PlacedLockByCell> locks =
                PlacedLockByCellSection.collect("I:cell_a", List.of(ref));
        assertEquals(1, locks.size());
        assertEquals(Integer.MAX_VALUE, locks.get(0).lockLevelForSave());
        assertEquals(CellRefLock.ZERO_LOCK, locks.get(0).lockLevelForSave());

        PlacedLockByCellSection.PlacedLockByCell back =
                readBytes(writeBytes(locks)).get(0);
        assertEquals(CellRefLock.ZERO_LOCK, back.lockLevelForSave());
        assertEquals(0, CellRefLock.lockLevelAfterLoad(back.lockLevelForSave()));
        assertTrue(back.locked());
    }

    // collect keeps changed refs only (PlacedLockSection.isChanged:
    // lock slice differs from blank 0/false/""/""/-1), tags each
    // with cellKey, and encodes lockLevelForSave
    // (CellRefLock.java:79-85): locked 7 -> 7; unlocked -30 -> -30
    // (pass-through); unlocked 0 with key -> 0. Blank ref and null
    // element drop out. Inputs arrive scrambled; output sorts by
    // takeKey ("11:..." < "12:..." < "13:...").
    @Test
    void collectFiltersUnchangedAndNullRefs() {
        CellRef locked7 = ref(11, "door_a");
        locked7.locked = true;
        locked7.lockLevel = 7;
        locked7.key = "iron_key";

        CellRef unlockedNeg = ref(12, "door_b");
        unlockedNeg.lockLevel = -30;

        CellRef keyed = ref(13, "door_c");
        keyed.key = "iron_key";

        List<PlacedLockByCellSection.PlacedLockByCell> locks =
                PlacedLockByCellSection.collect("I:cell_a",
                        Arrays.asList(keyed, ref(10, "plain_box"), null,
                                unlockedNeg, locked7));
        assertEquals(3, locks.size());
        for (PlacedLockByCellSection.PlacedLockByCell lock : locks) {
            assertEquals("I:cell_a", lock.cellKey());
        }
        assertTrue(locks.get(0).takeKey().startsWith("11:"));
        assertEquals(7, locks.get(0).lockLevelForSave());
        assertTrue(locks.get(0).locked());
        assertEquals("iron_key", locks.get(0).key());
        assertEquals("", locks.get(0).trap());
        assertEquals(-1, locks.get(0).referenceBlocked());
        assertTrue(locks.get(1).takeKey().startsWith("12:"));
        assertEquals(-30, locks.get(1).lockLevelForSave());
        assertFalse(locks.get(1).locked());
        assertTrue(locks.get(2).takeKey().startsWith("13:"));
        assertEquals(0, locks.get(2).lockLevelForSave());
        assertFalse(locks.get(2).locked());
        assertEquals("iron_key", locks.get(2).key());
        assertEquals(-1, locks.get(2).referenceBlocked());
    }

    // Sort within a cell is lexicographic String.compareTo on
    // takeKey, not numeric: "10:..." < "9:..." because '1' < '9'
    // at the first character. Inputs arrive 9 then 10; output
    // must be 10 then 9.
    @Test
    void collectSortsByTakeKeyLexicographically() {
        CellRef nine = ref(9, "door_nine");
        nine.locked = true;
        CellRef ten = ref(10, "door_ten");
        ten.locked = true;
        List<PlacedLockByCellSection.PlacedLockByCell> locks =
                PlacedLockByCellSection.collect("I:cell_a", List.of(nine, ten));
        assertEquals(2, locks.size());
        assertTrue(locks.get(0).takeKey().startsWith("10:"));
        assertTrue(locks.get(1).takeKey().startsWith("9:"));
    }

    // Same takeKey in two cells: collect tags each record with
    // its own cellKey, so the records differ even though the
    // takeKeys are identical; their lock fields stay separate.
    // A blank (unchanged) same-takeKey ref in cell B collects
    // nothing for B.
    @Test
    void collectTagsRecordsWithCellKey() {
        CellRef inA = ref(7, "shared_door");
        inA.locked = true;
        inA.lockLevel = 11;
        inA.key = "a_key";
        CellRef inB = ref(7, "shared_door");
        inB.locked = true;
        inB.lockLevel = 22;
        inB.key = "b_key";
        assertEquals(inA.takeKey(), inB.takeKey());

        List<PlacedLockByCellSection.PlacedLockByCell> byA =
                PlacedLockByCellSection.collect("I:cell_a", List.of(inA));
        List<PlacedLockByCellSection.PlacedLockByCell> byB =
                PlacedLockByCellSection.collect("I:cell_b", List.of(inB));
        assertEquals(1, byA.size());
        assertEquals(1, byB.size());
        assertEquals("I:cell_a", byA.get(0).cellKey());
        assertEquals("I:cell_b", byB.get(0).cellKey());
        assertEquals(inA.takeKey(), byA.get(0).takeKey());
        assertEquals(inA.takeKey(), byB.get(0).takeKey());
        assertEquals(11, byA.get(0).lockLevelForSave());
        assertEquals("a_key", byA.get(0).key());
        assertEquals(22, byB.get(0).lockLevelForSave());
        assertEquals("b_key", byB.get(0).key());
        assertFalse(byA.get(0).equals(byB.get(0)));

        CellRef blankInB = ref(7, "shared_door");
        assertEquals(List.of(),
                PlacedLockByCellSection.collect("I:cell_b", List.of(blankInB)));
    }

    // Record compact ctor: null cellKey/takeKey/key/trap normalize
    // to "" so write never NPEs and reads back empty.
    @Test
    void placedLockByCellNormalizesNulls() throws IOException {
        PlacedLockByCellSection.PlacedLockByCell lock =
                new PlacedLockByCellSection.PlacedLockByCell(
                        null, null, 5, true, null, null, -1);
        assertEquals("", lock.cellKey());
        assertEquals("", lock.takeKey());
        assertEquals("", lock.key());
        assertEquals("", lock.trap());
        assertEquals(List.of(lock), readBytes(writeBytes(List.of(lock))));
    }

    // Corrupt inputs: count -1 and count 1_000_001 (MAX_COUNT + 1)
    // are implausible; a negative length at each string field in
    // wire order (cellKey, takeKey, key, trap) is implausible;
    // truncated records surface as IOException (EOF). Null args to
    // write/read fail fast.
    @Test
    void readRejectsImplausibleCountsAndLengths() throws IOException {
        assertThrows(SaveFormat.CorruptSaveException.class, () -> readBytes(rawInt(-1)));
        assertThrows(SaveFormat.CorruptSaveException.class,
                () -> readBytes(rawInt(1_000_001)));

        // (1) cellKey length negative.
        assertThrows(SaveFormat.CorruptSaveException.class,
                () -> readBytes(rawCountAndLength(1, -5)));

        // (2) takeKey length negative, after a valid cellKey.
        ByteArrayOutputStream badTake = new ByteArrayOutputStream();
        DataOutputStream badTakeOut = new DataOutputStream(badTake);
        badTakeOut.writeInt(1);
        writeRawString(badTakeOut, "I:cell_a");
        badTakeOut.writeInt(-5);
        badTakeOut.flush();
        assertThrows(SaveFormat.CorruptSaveException.class,
                () -> readBytes(badTake.toByteArray()));

        // (3) key length negative, after valid cellKey/takeKey,
        // lockLevelForSave int, and locked boolean.
        ByteArrayOutputStream badKey = new ByteArrayOutputStream();
        DataOutputStream badKeyOut = new DataOutputStream(badKey);
        badKeyOut.writeInt(1);
        writeRecordPrefix(badKeyOut);
        badKeyOut.writeInt(-5);
        badKeyOut.flush();
        assertThrows(SaveFormat.CorruptSaveException.class,
                () -> readBytes(badKey.toByteArray()));

        // (4) trap length negative, after a valid key string.
        ByteArrayOutputStream badTrap = new ByteArrayOutputStream();
        DataOutputStream badTrapOut = new DataOutputStream(badTrap);
        badTrapOut.writeInt(1);
        writeRecordPrefix(badTrapOut);
        writeRawString(badTrapOut, "iron_key");
        badTrapOut.writeInt(-5);
        badTrapOut.flush();
        assertThrows(SaveFormat.CorruptSaveException.class,
                () -> readBytes(badTrap.toByteArray()));

        // Truncated: count says 1 record but no record bytes follow.
        assertThrows(IOException.class, () -> readBytes(rawInt(1)));

        // Truncated: complete cellKey string, but no takeKey bytes.
        ByteArrayOutputStream cutCell = new ByteArrayOutputStream();
        DataOutputStream cutCellOut = new DataOutputStream(cutCell);
        cutCellOut.writeInt(1);
        writeRawString(cutCellOut, "I:cell_a");
        cutCellOut.flush();
        assertThrows(IOException.class, () -> readBytes(cutCell.toByteArray()));

        // Truncated: through locked boolean, but no key length.
        ByteArrayOutputStream cutKey = new ByteArrayOutputStream();
        DataOutputStream cutKeyOut = new DataOutputStream(cutKey);
        cutKeyOut.writeInt(1);
        writeRecordPrefix(cutKeyOut);
        cutKeyOut.flush();
        assertThrows(IOException.class, () -> readBytes(cutKey.toByteArray()));

        // Truncated: cellKey length promises 8 bytes, only 2 follow.
        ByteArrayOutputStream cutBytes = new ByteArrayOutputStream();
        DataOutputStream cutBytesOut = new DataOutputStream(cutBytes);
        cutBytesOut.writeInt(1);
        cutBytesOut.writeInt(8);
        cutBytesOut.write(new byte[] {'I', ':'});
        cutBytesOut.flush();
        assertThrows(IOException.class, () -> readBytes(cutBytes.toByteArray()));

        assertThrows(NullPointerException.class,
                () -> PlacedLockByCellSection.write(null, List.of()));
        assertThrows(NullPointerException.class,
                () -> PlacedLockByCellSection.write(
                        new DataOutputStream(new ByteArrayOutputStream()), null));
        assertThrows(NullPointerException.class,
                () -> PlacedLockByCellSection.read(null));
    }

    private static void assertLock(CellRef ref, int lockLevel, boolean locked,
            String key, String trap, int referenceBlocked) {
        assertEquals(lockLevel, ref.lockLevel);
        assertEquals(locked, ref.locked);
        assertEquals(key, ref.key);
        assertEquals(trap, ref.trap);
        assertEquals(referenceBlocked, ref.referenceBlocked);
    }

    // Cross-cell isolation (the core pin for this slice): a record
    // for cell A must not touch any of the five lock fields of the
    // same-takeKey ref in cell B (sentinels survive), while the
    // matching record for A flips ref A field for field
    // (lockLevel decoded via lockLevelAfterLoad). The record for
    // B then flips ref B, proving cellKey gated the first apply.
    @Test
    void applyDoesNotTouchSameTakeKeyRefInOtherCell() {
        CellRef refA = ref(7, "shared_door");
        CellRef refB = ref(7, "shared_door");
        assertEquals(refA.takeKey(), refB.takeKey());
        refB.lockLevel = 77;
        refB.locked = true;
        refB.key = "b_key";
        refB.trap = "b_trap";
        refB.referenceBlocked = 7;
        assertLock(refB, 77, true, "b_key", "b_trap", 7);

        List<PlacedLockByCellSection.PlacedLockByCell> recordsA = List.of(
                new PlacedLockByCellSection.PlacedLockByCell(
                        "I:cell_a", refA.takeKey(), 25, true, "a_key", "a_trap", 3));
        PlacedLockByCellSection.apply("I:cell_a", List.of(refA), recordsA);
        assertLock(refA, 25, true, "a_key", "a_trap", 3);

        PlacedLockByCellSection.apply("I:cell_b", List.of(refB), recordsA);
        assertLock(refB, 77, true, "b_key", "b_trap", 7);

        PlacedLockByCellSection.apply("I:cell_b", List.of(refB), List.of(
                new PlacedLockByCellSection.PlacedLockByCell(
                        "I:cell_b", refB.takeKey(), 44, true, "b2_key", "b2_trap", 9)));
        assertLock(refB, 44, true, "b2_key", "b2_trap", 9);
    }

    // apply writes only listed refs in the matching cell: the
    // listed target flips all five fields, an unlisted ref keeps
    // its sentinels, a listed ref whose record equals its current
    // fields stays, a record for a missing ref and a null record
    // element match nothing, and empty/null record lists, a wrong
    // cellKey, and a null refs list are no-ops.
    @Test
    void applyWritesOnlyListedRefs() {
        CellRef target = ref(21, "target_box");
        CellRef other = ref(22, "other_box");
        other.lockLevel = 66;
        other.locked = true;
        other.key = "other_key";
        other.trap = "other_trap";
        other.referenceBlocked = 6;
        CellRef alreadySet = ref(23, "already_set_box");
        alreadySet.lockLevel = 55;
        alreadySet.locked = true;
        alreadySet.key = "keep_key";
        alreadySet.trap = "keep_trap";
        alreadySet.referenceBlocked = 5;

        List<PlacedLockByCellSection.PlacedLockByCell> records = Arrays.asList(
                new PlacedLockByCellSection.PlacedLockByCell(
                        "I:cell_a", target.takeKey(), 17, true, "t_key", "t_trap", 4),
                new PlacedLockByCellSection.PlacedLockByCell(
                        "I:cell_a", alreadySet.takeKey(), 55, true,
                        "keep_key", "keep_trap", 5),
                new PlacedLockByCellSection.PlacedLockByCell(
                        "I:cell_a", "99:missing:0.0:0.0:0.0", 1, true,
                        "m_key", "m_trap", 0),
                null);
        PlacedLockByCellSection.apply(
                "I:cell_a", Arrays.asList(target, null, other, alreadySet), records);
        assertLock(target, 17, true, "t_key", "t_trap", 4);
        assertLock(other, 66, true, "other_key", "other_trap", 6);
        assertLock(alreadySet, 55, true, "keep_key", "keep_trap", 5);

        CellRef fresh = ref(24, "fresh_box");
        PlacedLockByCellSection.apply("I:cell_a", List.of(fresh), List.of());
        assertLock(fresh, 0, false, "", "", -1);
        PlacedLockByCellSection.apply("I:cell_a", List.of(fresh), null);
        assertLock(fresh, 0, false, "", "", -1);
        PlacedLockByCellSection.apply("I:cell_b", List.of(fresh), records);
        assertLock(fresh, 0, false, "", "", -1);
        PlacedLockByCellSection.apply("I:cell_a", null, records);
    }

    // End to end: collect a locked-at-level-0 ref (ZeroLock
    // encoding) in cell A, write/read the records, then apply to
    // fresh blank refs with the same takeKey: the cell A ref
    // restores all five fields (level decoded back to 0), the
    // cell B ref stays blank.
    @Test
    void collectWriteReadApplyRestoresLockInCellOnly() throws IOException {
        CellRef source = ref(31, "integrated_door");
        source.locked = true;
        source.lockLevel = 0;
        source.key = "iron_key";
        source.trap = "fire_trap";
        source.referenceBlocked = 3;
        List<PlacedLockByCellSection.PlacedLockByCell> collected =
                PlacedLockByCellSection.collect("I:cell_a", List.of(source));
        assertEquals(1, collected.size());
        assertEquals(CellRefLock.ZERO_LOCK, collected.get(0).lockLevelForSave());

        List<PlacedLockByCellSection.PlacedLockByCell> restored =
                readBytes(writeBytes(collected));
        assertEquals(collected, restored);
        CellRef restoredA = ref(31, "integrated_door");
        CellRef restoredB = ref(31, "integrated_door");
        assertLock(restoredA, 0, false, "", "", -1);
        assertLock(restoredB, 0, false, "", "", -1);
        PlacedLockByCellSection.apply("I:cell_a", List.of(restoredA), restored);
        assertLock(restoredA, 0, true, "iron_key", "fire_trap", 3);
        PlacedLockByCellSection.apply("I:cell_b", List.of(restoredB), restored);
        assertLock(restoredB, 0, false, "", "", -1);
    }

    private static SaveFormat.Header header(String description, int level) {
        return SaveFormat.Header.builder()
                .description(description)
                .playerName("Test Hero")
                .playerLevel(level)
                .playerCellName("Balmora")
                .contentFiles(List.of("Morrowind.esm"))
                .build();
    }

    private static SaveSnapshot snapshot(
            List<PlacedLockSection.PlacedLock> placedLocks,
            List<PlacedEnabledSection.PlacedEnabled> enabled,
            List<PlacedEnabledByCellSection.PlacedEnabledByCell> enabledByCell,
            List<PlacedLockByCellSection.PlacedLockByCell> locksByCell) {
        return SaveSnapshot.builder(header("PlacedLockByCell", 3))
                .factionRanks(Map.of("fighters guild", 2))
                .placedLocks(placedLocks)
                .placedEnabled(enabled)
                .placedEnabledByCell(enabledByCell)
                .placedLocksByCell(locksByCell)
                .build();
    }

    private static List<PlacedLockSection.PlacedLock> v2Records() {
        return List.of(new PlacedLockSection.PlacedLock(
                "3:hall_door:1.0:2.0:3.0", 9, true, "brass_key", "", -1));
    }

    private static List<PlacedEnabledSection.PlacedEnabled> v6cRecords() {
        return List.of(new PlacedEnabledSection.PlacedEnabled("3:hall_door:1.0:2.0:3.0"));
    }

    private static List<PlacedEnabledByCellSection.PlacedEnabledByCell> v7Records() {
        return List.of(new PlacedEnabledByCellSection.PlacedEnabledByCell(
                "I:cell_a", "3:hall_door:1.0:2.0:3.0"));
    }

    // One by-cell record, all ASCII for hand-counted wire size:
    // cellKey "I:cell_a" (8 bytes), takeKey
    // "5:shack_door:10.0:20.0:30.0" (27 bytes), key "iron_key"
    // (8 bytes), trap "fire_trap" (9 bytes).
    private static List<PlacedLockByCellSection.PlacedLockByCell> byCellRecords() {
        return List.of(new PlacedLockByCellSection.PlacedLockByCell(
                "I:cell_a", "5:shack_door:10.0:20.0:30.0", 12, true,
                "iron_key", "fire_trap", 2));
    }

    // v8 tail after v7: by-cell locks survive
    // serialize/deserialize byte-stably (version byte 8 at index
    // 7, after the 4-byte magic), alongside the v2 locks and both
    // enabled tails in the same body.
    @Test
    void v8ByCellSurvivesRoundTrip() throws IOException {
        List<PlacedLockByCellSection.PlacedLockByCell> records = byCellRecords();
        byte[] bytes = SaveFormat.serialize(
                snapshot(v2Records(), v6cRecords(), v7Records(), records));
        assertEquals(13, bytes[7]);
        SaveSnapshot restored = SaveFormat.deserialize(bytes);
        assertEquals(records, restored.placedLocksByCell());
        assertEquals(v2Records(), restored.placedLocks());
        assertEquals(v6cRecords(), restored.placedEnabled());
        assertEquals(v7Records(), restored.placedEnabledByCell());
        assertEquals(Map.of("fighters guild", 2), restored.factionRanks());
        assertTrue(Arrays.equals(bytes, SaveFormat.serialize(restored)));
    }

    // Drop the v8 tail to stamp a v7 body: v8 tail is count int
    // (4) + record (cellKey 4+8, takeKey 4+27, lockLevelForSave
    // int 4, locked boolean 1, key 4+8, trap 4+9,
    // referenceBlocked int 4 = 77). Total drop 4+77 = 81 bytes,
    // plus the empty v9 crime tail (16) and v10 script counts (8):
    // 105. The v2/v6c/v7 tails stay intact; placedLocksByCell reads
    // empty below the v8 gate.
    @Test
    void v7BodyDefaultsToEmptyByCellLocks() throws IOException {
        byte[] v8 = SaveFormat.serialize(
                snapshot(v2Records(), v6cRecords(), v7Records(), byCellRecords()));
        assertEquals(13, v8[7]);
        int drop = 4 + (4 + 8) + (4 + 27) + 4 + 1 + (4 + 8) + (4 + 9) + 4 + 16 + 8;
        assertEquals(105, drop);
        byte[] v7 = Arrays.copyOf(v8, v8.length - drop);
        v7[7] = 7;
        SaveSnapshot restored = SaveFormat.deserialize(v7);
        assertEquals(List.of(), restored.placedLocksByCell());
        assertEquals(v2Records(), restored.placedLocks());
        assertEquals(v6cRecords(), restored.placedEnabled());
        assertEquals(v7Records(), restored.placedEnabledByCell());
        assertEquals(Map.of("fighters guild", 2), restored.factionRanks());
    }

    @Test
    void emptyByCellLocksSurviveV7Stamp() throws IOException {
        byte[] v8 = SaveFormat.serialize(snapshot(List.of(), List.of(), List.of(), List.of()));
        assertEquals(13, v8[7]);
        byte[] v7 = Arrays.copyOf(v8, v8.length - 20);
        v7[7] = 7;
        SaveSnapshot restored = SaveFormat.deserialize(v7);
        assertEquals(List.of(), restored.placedLocksByCell());
        assertEquals(List.of(), restored.placedLocks());
        assertEquals(List.of(), restored.placedEnabledByCell());
    }

    private static byte[] rawInt(int value) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(baos);
        out.writeInt(value);
        out.flush();
        return baos.toByteArray();
    }

    private static byte[] rawCountAndLength(int count, int length) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(baos);
        out.writeInt(count);
        out.writeInt(length);
        out.flush();
        return baos.toByteArray();
    }

    private static void writeRawString(DataOutputStream out, String value)
            throws IOException {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        out.writeInt(bytes.length);
        out.write(bytes);
    }

    // Valid record prefix in wire order: cellKey string, takeKey
    // string, lockLevelForSave int, locked boolean. Callers append
    // the next field (key/trap length) themselves.
    private static void writeRecordPrefix(DataOutputStream out) throws IOException {
        writeRawString(out, "I:cell_a");
        writeRawString(out, "7:door:0.0:0.0:0.0");
        out.writeInt(25);
        out.writeBoolean(true);
    }

    // ---- refreshRetainedLocks (batch-next15 slice 1) ----

    private static void makeUnlocked(CellRef ref) {
        ref.lockLevel = -30;
        ref.locked = false;
    }

    @Test
    void refreshDropsBlankKeepsUnplacedStaleAndOtherCell() {
        CellRef k1 = ref(1, "door"); // blank live: drops its record
        CellRef k2 = ref(2, "door"); // not placed live: stale-survives
        PlacedLockByCellSection.PlacedLockByCell old = new PlacedLockByCellSection.PlacedLockByCell(
            "I:cell_a", k1.takeKey(), 25, true, "iron_key", "fire_trap", 0);
        PlacedLockByCellSection.PlacedLockByCell keep = new PlacedLockByCellSection.PlacedLockByCell(
            "I:cell_a", k2.takeKey(), 7, true, "", "", 0);
        PlacedLockByCellSection.PlacedLockByCell other = new PlacedLockByCellSection.PlacedLockByCell(
            "I:cell_b", "3:x:0.0:0.0:0.0", 1, true, "", "", 0);
        Map<String, Map<String, PlacedLockByCellSection.PlacedLockByCell>> retained = Map.of(
            "I:cell_a", Map.of(k1.takeKey(), old, k2.takeKey(), keep),
            "I:cell_b", Map.of("3:x:0.0:0.0:0.0", other));
        Map<String, Map<String, PlacedLockByCellSection.PlacedLockByCell>> refreshed =
            PlacedLockByCellSection.refreshRetainedLocks(
                retained, Map.of("I:cell_a", List.of(k1)));
        assertEquals(Map.of(k2.takeKey(), keep), refreshed.get("I:cell_a"));
        assertEquals(Map.of("3:x:0.0:0.0:0.0", other), refreshed.get("I:cell_b"));
    }

    @Test
    void refreshReplacesRecordForUnlockedRef() {
        CellRef k1 = ref(1, "door");
        makeUnlocked(k1);
        PlacedLockByCellSection.PlacedLockByCell old = new PlacedLockByCellSection.PlacedLockByCell(
            "I:cell_a", k1.takeKey(), 25, true, "iron_key", "fire_trap", 0);
        Map<String, Map<String, PlacedLockByCellSection.PlacedLockByCell>> refreshed =
            PlacedLockByCellSection.refreshRetainedLocks(
                Map.of("I:cell_a", Map.of(k1.takeKey(), old)),
                Map.of("I:cell_a", List.of(k1)));
        PlacedLockByCellSection.PlacedLockByCell replaced = refreshed.get("I:cell_a").get(k1.takeKey());
        assertEquals(-30, replaced.lockLevelForSave());
        assertFalse(replaced.locked());
        assertEquals("", replaced.key());
        assertEquals("", replaced.trap());
    }

    @Test
    void refreshBlankLiveWithEmptyRetainedCreatesNoEntry() {
        Map<String, Map<String, PlacedLockByCellSection.PlacedLockByCell>> refreshed =
            PlacedLockByCellSection.refreshRetainedLocks(
                Map.of(), Map.of("I:cell_a", List.of(ref(1, "door"))));
        assertTrue(refreshed.isEmpty());
    }

    @Test
    void refreshNullToleranceAndPurity() {
        assertEquals(Map.of(), PlacedLockByCellSection.refreshRetainedLocks(null, null));
        PlacedLockByCellSection.PlacedLockByCell rec =
            new PlacedLockByCellSection.PlacedLockByCell("I:cell_a", "1:d:0.0:0.0:0.0", 3, true, "", "", 0);
        Map<String, Map<String, PlacedLockByCellSection.PlacedLockByCell>> retained =
            new java.util.HashMap<>(Map.of("I:cell_a", new java.util.HashMap<>(Map.of(rec.takeKey(), rec))));
        Map<String, Map<String, PlacedLockByCellSection.PlacedLockByCell>> identical =
            PlacedLockByCellSection.refreshRetainedLocks(retained, null);
        assertEquals(retained, identical);
        identical.get("I:cell_a").clear();
        assertEquals(Map.of(rec.takeKey(), rec), retained.get("I:cell_a"));
        // Null element in a live group is skipped, record survives.
        Map<String, Map<String, PlacedLockByCellSection.PlacedLockByCell>> withNull =
            PlacedLockByCellSection.refreshRetainedLocks(retained,
                Map.of("I:cell_a", java.util.Arrays.asList((CellRef) null)));
        assertEquals(Map.of(rec.takeKey(), rec), withNull.get("I:cell_a"));
    }

    @Test
    void refreshZeroLockEncodesMaxValueAndIdempotence() {
        CellRef zero = ref(1, "door");
        zero.locked = true;
        zero.lockLevel = 0;
        Map<String, Map<String, PlacedLockByCellSection.PlacedLockByCell>> first =
            PlacedLockByCellSection.refreshRetainedLocks(
                Map.of(), Map.of("I:cell_a", List.of(zero)));
        assertEquals(Integer.MAX_VALUE,
            first.get("I:cell_a").get(zero.takeKey()).lockLevelForSave());
        assertEquals(first, PlacedLockByCellSection.refreshRetainedLocks(
            first, Map.of("I:cell_a", List.of(zero))));
    }
}

