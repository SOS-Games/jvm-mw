package io.github.jvmmw.save;

import io.github.jvmmw.esm.CellRef;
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
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * PlacedEnabledByCellSection round-trips over in-memory streams
 * (batch next12 slice 3: enabled persistence, multi-cell scope,
 * save v7 additive tail after v6c).
 *
 * <p>Upstream anchors @ f4bec41: components/esm3/refdata.cpp:118
 * (load mEnabled), :149 (save), :227-243 (enable/disable flip the
 * flag). Upstream persists the enabled flag per placed ref across
 * all cells, keyed by CellStore+RefNum (mwworld/cellstore.cpp:
 * 286-290 for disabled-on-load); the Java analogue is
 * cellKey+takeKey, because {@link CellRef#takeKey()} (esm/
 * CellRef.java:77-79, {@code frmr:refId:pos}) carries no cell
 * name. Record presence means disabled; no boolean is stored.
 * The section mirrors save/PlacedEnabledSection.java shape
 * (record, collect, count+strings IO, apply) with a cellKey
 * string per record, written cellKey then takeKey.
 *
 * <p>Limitations (contract slice 3): flag-only. Disabled-on-load
 * scene/physics removal (mwworld/cellstore.cpp:286-290 @ f4bec41,
 * mwworld/worldimp.cpp:718-785, mwrender/scene.cpp:1056-1079) is
 * deferred whole (no headless seam); disabled refs still render
 * and collide as today (documented DIFFERS). The v6c
 * PlacedEnabledSection stays written and read for back-compat;
 * on a v7 read the by-cell section is the superset. Per-ref
 * exterior cellKey derivation from position, the retained
 * accumulator, and the apply-before-begin hooks are app-side
 * (JvmMwApp) and are not pinned here. Script resolution stays
 * enabled-agnostic either way. Cases hand-computed from the
 * count+strings wire shape; arithmetic shown per case.
 */
class PlacedEnabledByCellTest {

    private static CellRef ref(int frmr, String refId) {
        CellRef ref = new CellRef();
        ref.frmr = frmr;
        ref.refId = refId;
        return ref;
    }

    @Test
    void takeKeyKeysOnStartPoseNotLivePos() {
        // Batch next26 Slice 2: scripted Move mutates live pos; takeKey must
        // stay on the ESM start pose so save identity survives platform moves.
        // Fresh-load refs have start == pos (EsmFile DATA snapshot), so keys
        // for unmoved refs are byte-identical to the pre-change format.
        CellRef ref = ref(9, "platform_ref");
        ref.startPos[0] = 100f;
        ref.startPos[1] = 200f;
        ref.startPos[2] = 30f;
        ref.pos[0] = 100f;
        ref.pos[1] = 200f;
        ref.pos[2] = 30f;
        String fresh = ref.takeKey();
        assertEquals("9:platform_ref:100.0:200.0:30.0", fresh);
        ref.pos[0] = 555f;
        ref.pos[2] = -40f;
        assertEquals(fresh, ref.takeKey());
    }

    private static byte[] writeBytes(
            List<PlacedEnabledByCellSection.PlacedEnabledByCell> enabled)
            throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(baos);
        PlacedEnabledByCellSection.write(out, enabled);
        out.flush();
        return baos.toByteArray();
    }

    private static List<PlacedEnabledByCellSection.PlacedEnabledByCell> readBytes(byte[] bytes)
            throws IOException {
        return PlacedEnabledByCellSection.read(
                new DataInputStream(new ByteArrayInputStream(bytes)));
    }

    // Empty section: just the int count. 0 records -> 4 bytes on the wire.
    @Test
    void emptyListRoundTrips() throws IOException {
        byte[] bytes = writeBytes(List.of());
        assertEquals(4, bytes.length);
        assertEquals(List.of(), readBytes(bytes));
        assertEquals(List.of(), PlacedEnabledByCellSection.collect("I:cell_a", List.of()));
        assertEquals(List.of(), PlacedEnabledByCellSection.collect("I:cell_a", null));
    }

    // One record round-trips; non-ASCII cellKey and takeKey prove
    // the UTF-8 string codec (int byte length + bytes). CellKey
    // "I:clé_cell" is 10 chars but 11 UTF-8 bytes (é = 2 bytes);
    // takeKey "7:clé_door:1.0:2.0:3.0" is 22 chars but 23 UTF-8
    // bytes. Wire: count int (4) + cellKey length int (4) + 11
    // bytes + takeKey length int (4) + 23 bytes = 46 bytes.
    @Test
    void roundTripPreservesCellKeyAndTakeKey() throws IOException {
        PlacedEnabledByCellSection.PlacedEnabledByCell enabled =
                new PlacedEnabledByCellSection.PlacedEnabledByCell(
                        "I:clé_cell", "7:clé_door:1.0:2.0:3.0");
        byte[] bytes = writeBytes(List.of(enabled));
        assertEquals(4 + 4 + "I:clé_cell".getBytes(StandardCharsets.UTF_8).length
                        + 4 + "7:clé_door:1.0:2.0:3.0".getBytes(StandardCharsets.UTF_8).length,
                bytes.length);
        List<PlacedEnabledByCellSection.PlacedEnabledByCell> restored = readBytes(bytes);
        assertEquals(List.of(enabled), restored);
        assertEquals("I:clé_cell", restored.get(0).cellKey());
        assertEquals("7:clé_door:1.0:2.0:3.0", restored.get(0).takeKey());
    }

    // collect keeps disabled refs only (presence = disabled) and
    // sorts by takeKey within the cell; the enabled ref and the
    // null element drop out. Inputs arrive 12 before 11; output
    // must be 11 then 12, each tagged with the given cellKey.
    @Test
    void collectFiltersEnabledAndNullRefs() {
        CellRef plain = ref(10, "plain_box");
        CellRef offA = ref(11, "door_a");
        offA.enabled = false;
        CellRef offB = ref(12, "door_b");
        offB.enabled = false;

        List<PlacedEnabledByCellSection.PlacedEnabledByCell> collected =
                PlacedEnabledByCellSection.collect(
                        "I:cell_a", Arrays.asList(plain, null, offB, offA));
        assertEquals(2, collected.size());
        assertEquals("I:cell_a", collected.get(0).cellKey());
        assertEquals(offA.takeKey(), collected.get(0).takeKey());
        assertEquals("I:cell_a", collected.get(1).cellKey());
        assertEquals(offB.takeKey(), collected.get(1).takeKey());
    }

    // Sort within a cell is lexicographic String.compareTo on
    // takeKey, not numeric: "10:..." < "9:..." because '1' < '9'
    // at the first character. Inputs arrive 9 then 10; output
    // must be 10 then 9.
    @Test
    void collectSortsByTakeKeyLexicographically() {
        CellRef nine = ref(9, "door_nine");
        nine.enabled = false;
        CellRef ten = ref(10, "door_ten");
        ten.enabled = false;
        List<PlacedEnabledByCellSection.PlacedEnabledByCell> collected =
                PlacedEnabledByCellSection.collect("I:cell_a", List.of(nine, ten));
        assertEquals(2, collected.size());
        assertTrue(collected.get(0).takeKey().startsWith("10:"));
        assertTrue(collected.get(1).takeKey().startsWith("9:"));
    }

    // Same takeKey in two cells: collect tags each record with
    // its own cellKey, so the two records differ even though the
    // takeKeys are identical. An enabled same-takeKey ref in
    // cell B collects nothing for B.
    @Test
    void collectTagsRecordsWithCellKey() {
        CellRef inA = ref(7, "shared_door");
        inA.enabled = false;
        CellRef inB = ref(7, "shared_door");
        inB.enabled = false;
        assertEquals(inA.takeKey(), inB.takeKey());

        List<PlacedEnabledByCellSection.PlacedEnabledByCell> byA =
                PlacedEnabledByCellSection.collect("I:cell_a", List.of(inA));
        List<PlacedEnabledByCellSection.PlacedEnabledByCell> byB =
                PlacedEnabledByCellSection.collect("I:cell_b", List.of(inB));
        assertEquals(1, byA.size());
        assertEquals(1, byB.size());
        assertEquals("I:cell_a", byA.get(0).cellKey());
        assertEquals("I:cell_b", byB.get(0).cellKey());
        assertEquals(inA.takeKey(), byA.get(0).takeKey());
        assertEquals(inA.takeKey(), byB.get(0).takeKey());
        assertFalse(byA.get(0).equals(byB.get(0)));

        CellRef enabledInB = ref(7, "shared_door");
        assertEquals(List.of(),
                PlacedEnabledByCellSection.collect("I:cell_b", List.of(enabledInB)));
    }

    // Record compact ctor: null cellKey/takeKey normalize to ""
    // so write never NPEs and reads back empty.
    @Test
    void placedEnabledByCellNormalizesNull() throws IOException {
        PlacedEnabledByCellSection.PlacedEnabledByCell enabled =
                new PlacedEnabledByCellSection.PlacedEnabledByCell(null, null);
        assertEquals("", enabled.cellKey());
        assertEquals("", enabled.takeKey());
        assertEquals(List.of(enabled), readBytes(writeBytes(List.of(enabled))));
    }

    // Corrupt inputs: count -1 and count 1_000_001 (MAX_COUNT + 1)
    // are implausible; negative cellKey and takeKey string lengths
    // are implausible; truncated records surface as IOException
    // (EOF). Null args fail fast.
    @Test
    void readRejectsImplausibleCountsAndLengths() throws IOException {
        assertThrows(SaveFormat.CorruptSaveException.class, () -> readBytes(rawInt(-1)));
        assertThrows(SaveFormat.CorruptSaveException.class, () -> readBytes(rawInt(1_000_001)));

        assertThrows(SaveFormat.CorruptSaveException.class,
                () -> readBytes(rawCountAndLength(1, -5)));

        // Count 1, valid cellKey string, then a negative takeKey length.
        ByteArrayOutputStream badTake = new ByteArrayOutputStream();
        DataOutputStream badTakeOut = new DataOutputStream(badTake);
        badTakeOut.writeInt(1);
        writeRawString(badTakeOut, "I:cell_a");
        badTakeOut.writeInt(-5);
        badTakeOut.flush();
        assertThrows(SaveFormat.CorruptSaveException.class,
                () -> readBytes(badTake.toByteArray()));

        // Count says 1 record but no record bytes follow.
        assertThrows(IOException.class, () -> readBytes(rawInt(1)));

        // Count 1 and a complete cellKey string, but no takeKey bytes.
        ByteArrayOutputStream cut = new ByteArrayOutputStream();
        DataOutputStream cutOut = new DataOutputStream(cut);
        cutOut.writeInt(1);
        writeRawString(cutOut, "I:cell_a");
        cutOut.flush();
        assertThrows(IOException.class, () -> readBytes(cut.toByteArray()));

        assertThrows(NullPointerException.class,
                () -> PlacedEnabledByCellSection.write(null, List.of()));
        assertThrows(NullPointerException.class,
                () -> PlacedEnabledByCellSection.write(
                        new DataOutputStream(new ByteArrayOutputStream()), null));
        assertThrows(NullPointerException.class,
                () -> PlacedEnabledByCellSection.read(null));
    }

    // Cross-cell isolation (the core pin for this slice): a
    // record for cell A must not flip the same-takeKey ref in
    // cell B. The matching record for B flips it, proving the
    // cellKey is what gated the first apply.
    @Test
    void applyDoesNotFlipSameTakeKeyRefInOtherCell() {
        CellRef refA = ref(7, "shared_door");
        CellRef refB = ref(7, "shared_door");
        assertEquals(refA.takeKey(), refB.takeKey());

        List<PlacedEnabledByCellSection.PlacedEnabledByCell> records = List.of(
                new PlacedEnabledByCellSection.PlacedEnabledByCell(
                        "I:cell_a", refA.takeKey()));
        PlacedEnabledByCellSection.apply("I:cell_a", List.of(refA), records);
        assertFalse(refA.enabled);

        PlacedEnabledByCellSection.apply("I:cell_b", List.of(refB), records);
        assertTrue(refB.enabled);

        PlacedEnabledByCellSection.apply("I:cell_b", List.of(refB), List.of(
                new PlacedEnabledByCellSection.PlacedEnabledByCell(
                        "I:cell_b", refB.takeKey())));
        assertFalse(refB.enabled);
    }

    // apply flips only listed refs in the matching cell: listed
    // enabled refs go disabled, unlisted refs stay enabled, an
    // already-disabled listed ref stays disabled, a record for a
    // missing ref and a null record element match nothing, and
    // empty/null record lists and a null refs list are no-ops.
    @Test
    void applyFlipsOnlyListedRefs() {
        CellRef target = ref(21, "target_box");
        CellRef other = ref(22, "other_box");
        CellRef alreadyOff = ref(23, "already_off");
        alreadyOff.enabled = false;

        List<PlacedEnabledByCellSection.PlacedEnabledByCell> records = Arrays.asList(
                new PlacedEnabledByCellSection.PlacedEnabledByCell(
                        "I:cell_a", target.takeKey()),
                new PlacedEnabledByCellSection.PlacedEnabledByCell(
                        "I:cell_a", alreadyOff.takeKey()),
                new PlacedEnabledByCellSection.PlacedEnabledByCell(
                        "I:cell_a", "99:missing:0.0:0.0:0.0"),
                null);
        PlacedEnabledByCellSection.apply(
                "I:cell_a", Arrays.asList(target, null, other, alreadyOff), records);
        assertFalse(target.enabled);
        assertTrue(other.enabled);
        assertFalse(alreadyOff.enabled);

        CellRef fresh = ref(24, "fresh_box");
        PlacedEnabledByCellSection.apply("I:cell_a", List.of(fresh), List.of());
        assertTrue(fresh.enabled);
        PlacedEnabledByCellSection.apply("I:cell_a", List.of(fresh), null);
        assertTrue(fresh.enabled);
        PlacedEnabledByCellSection.apply("I:cell_a", null, records);
    }

    // End to end: collect a disabled ref in cell A, write/read
    // the records, then apply to fresh enabled refs with the
    // same takeKey: the cell A ref flips, the cell B ref does not.
    @Test
    void collectWriteReadApplyRestoresDisabledInCellOnly() throws IOException {
        CellRef source = ref(31, "integrated_door");
        source.enabled = false;
        List<PlacedEnabledByCellSection.PlacedEnabledByCell> collected =
                PlacedEnabledByCellSection.collect("I:cell_a", List.of(source));
        assertEquals(1, collected.size());

        List<PlacedEnabledByCellSection.PlacedEnabledByCell> restored =
                readBytes(writeBytes(collected));
        CellRef restoredA = ref(31, "integrated_door");
        CellRef restoredB = ref(31, "integrated_door");
        assertTrue(restoredA.enabled);
        assertTrue(restoredB.enabled);
        PlacedEnabledByCellSection.apply("I:cell_a", List.of(restoredA), restored);
        assertFalse(restoredA.enabled);
        PlacedEnabledByCellSection.apply("I:cell_b", List.of(restoredB), restored);
        assertTrue(restoredB.enabled);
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
            List<PlacedEnabledSection.PlacedEnabled> enabled,
            List<PlacedEnabledByCellSection.PlacedEnabledByCell> enabledByCell) {
        return SaveSnapshot.builder(header("PlacedEnabledByCell", 3))
                .factionRanks(Map.of("fighters guild", 2))
                .placedEnabled(enabled)
                .placedEnabledByCell(enabledByCell)
                .build();
    }

    // Two by-cell records, already sorted by cellKey then takeKey
    // ("E:-2,-9" < "I:clé_cell"), plus one v6c record so both
    // enabled tails are pinned in the same body.
    private static List<PlacedEnabledByCellSection.PlacedEnabledByCell> byCellRecords() {
        return List.of(
                new PlacedEnabledByCellSection.PlacedEnabledByCell(
                        "E:-2,-9", "5:shack_door:10.0:20.0:30.0"),
                new PlacedEnabledByCellSection.PlacedEnabledByCell(
                        "I:clé_cell", "7:clé_door:1.0:2.0:3.0"));
    }

    private static List<PlacedEnabledSection.PlacedEnabled> v6cRecords() {
        return List.of(new PlacedEnabledSection.PlacedEnabled("3:hall_door:1.0:2.0:3.0"));
    }

    // v7 tail after v6c: both enabled sections survive
    // serialize/deserialize byte-stably (version byte 7 at index
    // 7, after the 4-byte magic).
    @Test
    void v7ByCellSurvivesRoundTrip() throws IOException {
        List<PlacedEnabledByCellSection.PlacedEnabledByCell> records = byCellRecords();
        byte[] bytes = SaveFormat.serialize(snapshot(v6cRecords(), records));
        assertEquals(17, bytes[7]);
        SaveSnapshot restored = SaveFormat.deserialize(bytes);
        assertEquals(records, restored.placedEnabledByCell());
        assertEquals(v6cRecords(), restored.placedEnabled());
        assertEquals(Map.of("fighters guild", 2), restored.factionRanks());
        assertTrue(Arrays.equals(bytes, SaveFormat.serialize(restored)));
    }

    // Drop the v7 tail to stamp a v6 body: v7 tail is count int
    // (4) + record 1 ("E:-2,-9" 7 bytes, "5:shack_door:10.0:20.0:
    // 30.0" 27 bytes: 4+7+4+27 = 42) + record 2 ("I:clé_cell" 11
    // UTF-8 bytes, "7:clé_door:1.0:2.0:3.0" 23 UTF-8 bytes:
    // 4+11+4+23 = 42). Total drop 4+42+42 = 88 bytes. The v6c
    // tail stays intact; placedEnabledByCell reads empty below
    // the v7 gate.
    @Test
    void v6BodyDefaultsToEmptyByCell() throws IOException {
        byte[] v7 = SaveFormat.serialize(snapshot(v6cRecords(), byCellRecords()));
        assertEquals(17, v7[7]);
        int drop = 4 + (4 + 7 + 4 + 27) + (4 + 11 + 4 + 23);
        byte[] v6 = Arrays.copyOf(v7, v7.length - drop - 16);
        v6[7] = 6;
        SaveSnapshot restored = SaveFormat.deserialize(v6);
        assertEquals(List.of(), restored.placedEnabledByCell());
        assertEquals(v6cRecords(), restored.placedEnabled());
        assertEquals(Map.of("fighters guild", 2), restored.factionRanks());
    }

    @Test
    void emptyByCellSurvivesV6Stamp() throws IOException {
        byte[] v7 = SaveFormat.serialize(snapshot(List.of(), List.of()));
        assertEquals(17, v7[7]);
        byte[] v6 = Arrays.copyOf(v7, v7.length - 20);
        v6[7] = 6;
        assertEquals(List.of(), SaveFormat.deserialize(v6).placedEnabledByCell());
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

    // ---- refreshRetainedDisabled (batch-next15 slice 1) ----

    @Test
    void refreshReplacesOnlyItsCellGroup() {
        CellRef k1 = ref(1, "door");
        k1.enabled = false;
        CellRef k2 = ref(2, "door");
        Map<String, Set<String>> retained = Map.of(
            "I:cell_a", Set.of(k1.takeKey(), k2.takeKey()),
            "I:cell_b", Set.of("9:other:0.0:0.0:0.0"));
        Map<String, Set<String>> refreshed =
            PlacedEnabledByCellSection.refreshRetainedDisabled(
                retained, "I:cell_a", List.of(k1, k2));
        assertEquals(Set.of(k1.takeKey()), refreshed.get("I:cell_a"));
        assertEquals(Set.of("9:other:0.0:0.0:0.0"), refreshed.get("I:cell_b"));
    }

    @Test
    void refreshDropsAllEnabledGroup() {
        Map<String, Set<String>> refreshed =
            PlacedEnabledByCellSection.refreshRetainedDisabled(
                Map.of("I:cell_a", Set.of("1:door:0.0:0.0:0.0")),
                "I:cell_a", List.of(ref(1, "door")));
        assertTrue(refreshed.isEmpty());
    }

    @Test
    void refreshNullLiveRefsCopiesUnchangedAndPure() {
        Map<String, Set<String>> retained =
            new java.util.HashMap<>(Map.of("I:cell_a", Set.of("1:door:0.0:0.0:0.0")));
        Map<String, Set<String>> refreshed =
            PlacedEnabledByCellSection.refreshRetainedDisabled(retained, "I:cell_a", null);
        assertEquals(retained, refreshed);
        refreshed.get("I:cell_a").add("junk");
        refreshed.put("I:junk", Set.of());
        assertEquals(Set.of("1:door:0.0:0.0:0.0"), retained.get("I:cell_a"));
        assertFalse(retained.containsKey("I:junk"));
    }

    @Test
    void refreshNullRetainedAndNullCellKey() {
        CellRef off = ref(3, "door");
        off.enabled = false;
        Map<String, Set<String>> refreshed =
            PlacedEnabledByCellSection.refreshRetainedDisabled(
                null, null, java.util.Arrays.asList(off, null));
        assertEquals(Set.of(off.takeKey()), refreshed.get(""));
    }

    @Test
    void refreshSequentialExteriorGroupsAndIdempotence() {
        Map<String, Set<String>> retained = Map.of(
            "E:0,0", Set.of("1:a:0.0:0.0:0.0"),
            "E:1,0", Set.of("2:b:0.0:0.0:0.0"));
        Map<String, Set<String>> once =
            PlacedEnabledByCellSection.refreshRetainedDisabled(
                retained, "E:0,0", List.of(ref(1, "a")));
        once = PlacedEnabledByCellSection.refreshRetainedDisabled(
            once, "E:1,0", List.of(ref(2, "b")));
        assertTrue(once.isEmpty());
        CellRef off = ref(5, "c");
        off.enabled = false;
        Map<String, Set<String>> first =
            PlacedEnabledByCellSection.refreshRetainedDisabled(null, "E:2,0", List.of(off));
        assertEquals(first, PlacedEnabledByCellSection.refreshRetainedDisabled(
            first, "E:2,0", List.of(off)));
    }
}
