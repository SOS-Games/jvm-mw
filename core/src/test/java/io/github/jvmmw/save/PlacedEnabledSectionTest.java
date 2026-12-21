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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * PlacedEnabledSection round-trips over in-memory streams (batch
 * next11 slice 3: enabled persistence, current-cell scope).
 *
 * <p>Upstream anchors @ f4bec41: components/esm3/refdata.cpp:118
 * (load mEnabled), :149 (save), :227-243 (enable/disable). The
 * Java section mirrors save/PlacedLockSection.java shape (record,
 * collect, count+strings IO) plus a pure apply over
 * esm/CellRef.java refs (enabled defaults true on fresh load;
 * takeKey carries no cell name). Record presence means disabled;
 * no boolean is stored.
 *
 * <p>Limitations (contract slice 3): current-cell only, so refs
 * disabled in other cells are lost on re-entry (multi-cell needs
 * a cellKey design, v7+). Disabled-on-load scene removal
 * (mwworld/cellstore.cpp:286-290 @ f4bec41) is explicitly NOT
 * ported; disabled refs still render/collide as today (DIFFERS).
 * In SaveFormat the section is tail v6c after v6a/v6b; v1-v5
 * bodies read with empty placedEnabled. Cases hand-computed from
 * the count+strings wire shape; arithmetic shown per case.
 */
class PlacedEnabledSectionTest {

    private static CellRef ref(int frmr, String refId) {
        CellRef ref = new CellRef();
        ref.frmr = frmr;
        ref.refId = refId;
        return ref;
    }

    private static byte[] writeBytes(List<PlacedEnabledSection.PlacedEnabled> enabled)
            throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(baos);
        PlacedEnabledSection.write(out, enabled);
        out.flush();
        return baos.toByteArray();
    }

    private static List<PlacedEnabledSection.PlacedEnabled> readBytes(byte[] bytes)
            throws IOException {
        return PlacedEnabledSection.read(new DataInputStream(new ByteArrayInputStream(bytes)));
    }

    // Empty section: just the int count. 0 records -> 4 bytes on the wire.
    @Test
    void emptyListRoundTrips() throws IOException {
        byte[] bytes = writeBytes(List.of());
        assertEquals(4, bytes.length);
        assertEquals(List.of(), readBytes(bytes));
        assertEquals(List.of(), PlacedEnabledSection.collect(List.of()));
        assertEquals(List.of(), PlacedEnabledSection.collect(null));
    }

    // One record round-trips; a non-ASCII takeKey proves the UTF-8
    // string codec (int byte length + bytes). "7:clé_door:1.0:2.0:3.0"
    // is 22 chars but 23 UTF-8 bytes (é = 2 bytes), so the wire is
    // count int (4) + length int (4) + 23 bytes = 31 bytes.
    @Test
    void roundTripPreservesTakeKey() throws IOException {
        PlacedEnabledSection.PlacedEnabled enabled =
                new PlacedEnabledSection.PlacedEnabled("7:clé_door:1.0:2.0:3.0");
        byte[] bytes = writeBytes(List.of(enabled));
        assertEquals(4 + 4 + "7:clé_door:1.0:2.0:3.0".getBytes(StandardCharsets.UTF_8).length,
                bytes.length);
        List<PlacedEnabledSection.PlacedEnabled> restored = readBytes(bytes);
        assertEquals(List.of(enabled), restored);
        assertEquals("7:clé_door:1.0:2.0:3.0", restored.get(0).takeKey());
    }

    // collect keeps disabled refs only (presence = disabled) and
    // sorts by takeKey; the enabled ref and the null element drop
    // out. Inputs arrive 12 before 11; output must be 11 then 12.
    @Test
    void collectFiltersEnabledAndNullRefs() {
        CellRef plain = ref(10, "plain_box");
        CellRef offA = ref(11, "door_a");
        offA.enabled = false;
        CellRef offB = ref(12, "door_b");
        offB.enabled = false;

        List<PlacedEnabledSection.PlacedEnabled> collected =
                PlacedEnabledSection.collect(Arrays.asList(plain, null, offB, offA));
        assertEquals(2, collected.size());
        assertEquals(offA.takeKey(), collected.get(0).takeKey());
        assertEquals(offB.takeKey(), collected.get(1).takeKey());
    }

    // Sort is lexicographic String.compareTo on takeKey, not numeric:
    // "10:..." < "9:..." because '1' < '9' at the first character.
    // Inputs arrive 9 then 10; output must be 10 then 9.
    @Test
    void collectSortsByTakeKeyLexicographically() {
        CellRef nine = ref(9, "door_nine");
        nine.enabled = false;
        CellRef ten = ref(10, "door_ten");
        ten.enabled = false;
        List<PlacedEnabledSection.PlacedEnabled> collected =
                PlacedEnabledSection.collect(List.of(nine, ten));
        assertEquals(2, collected.size());
        assertTrue(collected.get(0).takeKey().startsWith("10:"));
        assertTrue(collected.get(1).takeKey().startsWith("9:"));
    }

    // Record compact ctor: null takeKey normalizes to "" so write
    // never NPEs and reads back empty.
    @Test
    void placedEnabledNormalizesNull() throws IOException {
        PlacedEnabledSection.PlacedEnabled enabled =
                new PlacedEnabledSection.PlacedEnabled(null);
        assertEquals("", enabled.takeKey());
        assertEquals(List.of(enabled), readBytes(writeBytes(List.of(enabled))));
    }

    // Corrupt inputs: count -1 and count 1_000_001 (MAX_COUNT + 1) are
    // implausible; a negative string length is implausible; a truncated
    // record surfaces as IOException (EOF). Null args fail fast.
    @Test
    void readRejectsImplausibleCountsAndLengths() throws IOException {
        assertThrows(SaveFormat.CorruptSaveException.class, () -> readBytes(rawInt(-1)));
        assertThrows(SaveFormat.CorruptSaveException.class, () -> readBytes(rawInt(1_000_001)));

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(baos);
        out.writeInt(1);
        out.writeInt(-5);
        out.flush();
        assertThrows(SaveFormat.CorruptSaveException.class, () -> readBytes(baos.toByteArray()));

        // Count says 1 record but no record bytes follow.
        ByteArrayOutputStream cut = new ByteArrayOutputStream();
        DataOutputStream cutOut = new DataOutputStream(cut);
        cutOut.writeInt(1);
        cutOut.flush();
        assertThrows(IOException.class, () -> readBytes(cut.toByteArray()));

        assertThrows(NullPointerException.class, () -> PlacedEnabledSection.write(null, List.of()));
        assertThrows(NullPointerException.class,
                () -> PlacedEnabledSection.write(new DataOutputStream(new ByteArrayOutputStream()), null));
        assertThrows(NullPointerException.class, () -> PlacedEnabledSection.read(null));
    }

    // apply flips only listed refs (matched by takeKey): listed
    // enabled refs go disabled, unlisted refs stay enabled, an
    // already-disabled listed ref stays disabled, and a record for
    // a missing ref matches nothing. Empty records are a no-op.
    @Test
    void applyFlipsOnlyListedRefs() {
        CellRef target = ref(21, "target_box");
        CellRef other = ref(22, "other_box");
        CellRef alreadyOff = ref(23, "already_off");
        alreadyOff.enabled = false;

        List<PlacedEnabledSection.PlacedEnabled> records = List.of(
                new PlacedEnabledSection.PlacedEnabled(target.takeKey()),
                new PlacedEnabledSection.PlacedEnabled(alreadyOff.takeKey()),
                new PlacedEnabledSection.PlacedEnabled("99:missing:0.0:0.0:0.0"));
        PlacedEnabledSection.apply(Arrays.asList(target, null, other, alreadyOff), records);
        assertFalse(target.enabled);
        assertTrue(other.enabled);
        assertFalse(alreadyOff.enabled);

        CellRef fresh = ref(24, "fresh_box");
        PlacedEnabledSection.apply(List.of(fresh), List.of());
        assertTrue(fresh.enabled);
    }

    // End to end: collect a disabled ref, write/read the records,
    // then apply to a fresh enabled ref with the same takeKey.
    @Test
    void collectWriteReadApplyRestoresDisabled() throws IOException {
        CellRef source = ref(31, "integrated_door");
        source.enabled = false;
        List<PlacedEnabledSection.PlacedEnabled> collected =
                PlacedEnabledSection.collect(List.of(source));
        assertEquals(1, collected.size());

        CellRef restored = ref(31, "integrated_door");
        assertTrue(restored.enabled);
        PlacedEnabledSection.apply(List.of(restored), readBytes(writeBytes(collected)));
        assertFalse(restored.enabled);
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

    private static SaveSnapshot snapshot(List<PlacedEnabledSection.PlacedEnabled> enabled) {
        return SaveSnapshot.builder(header("PlacedEnabled", 3))
                .factionRanks(Map.of("fighters guild", 2))
                .placedEnabled(enabled)
                .build();
    }

    // v6 tail v6c: an enabled record survives serialize/deserialize
    // byte-stably (version byte 6 at index 7, after the 4-byte magic).
    @Test
    void v6EnabledSurvivesRoundTrip() throws IOException {
        PlacedEnabledSection.PlacedEnabled enabled =
                new PlacedEnabledSection.PlacedEnabled("7:clé_door:1.0:2.0:3.0");
        byte[] bytes = SaveFormat.serialize(snapshot(List.of(enabled)));
        assertEquals(12, bytes[7]);
        SaveSnapshot restored = SaveFormat.deserialize(bytes);
        assertEquals(List.of(enabled), restored.placedEnabled());
        assertEquals(Map.of("fighters guild", 2), restored.factionRanks());
        assertTrue(Arrays.equals(bytes, SaveFormat.serialize(restored)));
    }

    // Drop the v6 tails to stamp a v5 body: v6a empty count (4) +
    // v6b empty count (4) + v6c (count int 4 + length int 4 + UTF-8
    // bytes). The v5 ranks tail stays intact; placedEnabled reads empty.
    @Test
    void v5BodyDefaultsToEmptyEnabled() throws IOException {
        String key = "7:clé_door:1.0:2.0:3.0";
        PlacedEnabledSection.PlacedEnabled enabled =
                new PlacedEnabledSection.PlacedEnabled(key);
        byte[] v6 = SaveFormat.serialize(snapshot(List.of(enabled)));
        assertEquals(12, v6[7]);
        int drop = 4 + 4 + 4 + 4 + 4 + key.getBytes(StandardCharsets.UTF_8).length;
        byte[] v5 = Arrays.copyOf(v6, v6.length - drop - 16);
        v5[7] = 5;
        SaveSnapshot restored = SaveFormat.deserialize(v5);
        assertEquals(List.of(), restored.placedEnabled());
        assertEquals(Map.of("fighters guild", 2), restored.factionRanks());
    }

    @Test
    void emptyEnabledSurvivesV5Stamp() throws IOException {
        byte[] v6 = SaveFormat.serialize(snapshot(List.of()));
        byte[] v5 = Arrays.copyOf(v6, v6.length - 28);
        v5[7] = 5;
        assertEquals(List.of(), SaveFormat.deserialize(v5).placedEnabled());
    }

    private static byte[] rawInt(int value) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(baos);
        out.writeInt(value);
        out.flush();
        return baos.toByteArray();
    }
}
