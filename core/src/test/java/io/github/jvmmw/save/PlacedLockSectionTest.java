package io.github.jvmmw.save;

import io.github.jvmmw.esm.CellRef;
import io.github.jvmmw.esm.CellRefLock;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * PlacedLockSection round-trips over in-memory streams. No OpenMW
 * test covers the cellref FLTV encoding (apps/openmw_tests and
 * apps/components_tests carry no lockLevel hits at f4bec41), so
 * cases are hand-computed from components/esm3/cellref.cpp:231-245
 * and :266-270 @ f4bec41; arithmetic shown per case.
 */
class PlacedLockSectionTest {

    private static CellRef ref(int frmr, String refId) {
        CellRef ref = new CellRef();
        ref.frmr = frmr;
        ref.refId = refId;
        return ref;
    }

    private static byte[] writeBytes(List<PlacedLockSection.PlacedLock> locks) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(baos);
        PlacedLockSection.write(out, locks);
        out.flush();
        return baos.toByteArray();
    }

    private static List<PlacedLockSection.PlacedLock> readBytes(byte[] bytes) throws IOException {
        return PlacedLockSection.read(new DataInputStream(new ByteArrayInputStream(bytes)));
    }

    // Empty section: just the int count. 0 records -> 4 bytes on the wire.
    @Test
    void emptyListRoundTrips() throws IOException {
        byte[] bytes = writeBytes(List.of());
        assertEquals(4, bytes.length);
        assertEquals(List.of(), readBytes(bytes));
        assertEquals(List.of(), PlacedLockSection.collect(List.of()));
        assertEquals(List.of(), PlacedLockSection.collect(null));
    }

    // One record round-trips field for field; a non-ASCII takeKey
    // proves the UTF-8 string codec (int byte length + bytes).
    // "clé" is 3 chars but 4 UTF-8 bytes (c=1, l=1, é=2), so the
    // length prefix for that string alone is 4.
    @Test
    void roundTripPreservesFields() throws IOException {
        PlacedLockSection.PlacedLock lock = new PlacedLockSection.PlacedLock(
                "7:clé_door:1.0:2.0:3.0", 25, true, "iron_key", "fire_trap", 3);
        List<PlacedLockSection.PlacedLock> restored = readBytes(writeBytes(List.of(lock)));
        assertEquals(List.of(lock), restored);
        PlacedLockSection.PlacedLock back = restored.get(0);
        assertEquals("7:clé_door:1.0:2.0:3.0", back.takeKey());
        assertEquals(25, back.lockLevelForSave());
        assertTrue(back.locked());
        assertEquals("iron_key", back.key());
        assertEquals("fire_trap", back.trap());
        assertEquals(3, back.referenceBlocked());
    }

    // ZERO_LOCK (cellref.cpp:235-238): locked at level 0 encodes as
    // Integer.MAX_VALUE (2^31 - 1) on the wire; decoding through
    // lockLevelAfterLoad reads it back as 0, still locked.
    @Test
    void zeroLockEncodeDecode() throws IOException {
        CellRef ref = ref(3, "door_zero");
        ref.locked = true;
        ref.lockLevel = 0;
        List<PlacedLockSection.PlacedLock> locks = PlacedLockSection.collect(List.of(ref));
        assertEquals(1, locks.size());
        assertEquals(Integer.MAX_VALUE, locks.get(0).lockLevelForSave());
        assertEquals(CellRefLock.ZERO_LOCK, locks.get(0).lockLevelForSave());

        PlacedLockSection.PlacedLock back = readBytes(writeBytes(locks)).get(0);
        assertEquals(CellRefLock.ZERO_LOCK, back.lockLevelForSave());
        assertEquals(0, CellRefLock.lockLevelAfterLoad(back.lockLevelForSave()));
        assertTrue(back.locked());
    }

    // isChanged = not blank on the lock slice (cellref.cpp:266-270
    // blanks: level 0, unlocked, key "", trap "", blocked -1).
    // Each single-field deviation is changed; all-blank is not.
    @Test
    void isChangedMatrix() {
        assertFalse(PlacedLockSection.isChanged(ref(1, "plain")));

        CellRef lockedOnly = ref(2, "locked_only");
        lockedOnly.locked = true;
        assertTrue(PlacedLockSection.isChanged(lockedOnly));

        CellRef levelOnly = ref(3, "level_only");
        levelOnly.lockLevel = 30;
        assertTrue(PlacedLockSection.isChanged(levelOnly));

        CellRef negativeLevel = ref(4, "unlocked_negated");
        negativeLevel.lockLevel = -30;
        assertTrue(PlacedLockSection.isChanged(negativeLevel));

        CellRef keyOnly = ref(5, "key_only");
        keyOnly.key = "iron_key";
        assertTrue(PlacedLockSection.isChanged(keyOnly));

        CellRef trapOnly = ref(6, "trap_only");
        trapOnly.trap = "fire_trap";
        assertTrue(PlacedLockSection.isChanged(trapOnly));

        CellRef blockedOnly = ref(7, "blocked_only");
        blockedOnly.referenceBlocked = 2;
        assertTrue(PlacedLockSection.isChanged(blockedOnly));

        // Null key/trap read as empty (CellRef defaults "" but fields are settable).
        CellRef nulls = ref(8, "null_fields");
        nulls.key = null;
        nulls.trap = null;
        assertFalse(PlacedLockSection.isChanged(nulls));
    }

    // collect keeps changed refs only and encodes lockLevelForSave
    // (CellRefLock.java:79-85): locked 7 -> 7; unlocked -30 -> -30
    // (pass-through); unlocked 0 with key -> 0; locked 0 -> ZERO_LOCK
    // covered above. Blank ref and null element drop out.
    @Test
    void collectFiltersAndEncodes() {
        CellRef locked7 = ref(11, "door_a");
        locked7.locked = true;
        locked7.lockLevel = 7;
        locked7.key = "iron_key";

        CellRef unlockedNeg = ref(12, "door_b");
        unlockedNeg.lockLevel = -30;

        CellRef keyed = ref(13, "door_c");
        keyed.key = "iron_key";

        List<PlacedLockSection.PlacedLock> locks = PlacedLockSection.collect(
                java.util.Arrays.asList(ref(10, "plain_box"), null, locked7, unlockedNeg, keyed));
        assertEquals(3, locks.size());
        // Sorted by takeKey: "11:door_a:..." < "12:door_b:..." < "13:door_c:...".
        assertEquals(7, locks.get(0).lockLevelForSave());
        assertTrue(locks.get(0).locked());
        assertEquals("iron_key", locks.get(0).key());
        assertEquals(-30, locks.get(1).lockLevelForSave());
        assertFalse(locks.get(1).locked());
        assertEquals(0, locks.get(2).lockLevelForSave());
        assertFalse(locks.get(2).locked());
        assertEquals("iron_key", locks.get(2).key());
        assertEquals(-1, locks.get(2).referenceBlocked());
    }

    // Sort is lexicographic String.compareTo on takeKey, not numeric:
    // "10:..." < "9:..." because '1' < '9' at the first character.
    // Inputs arrive 9 then 10; output must be 10 then 9.
    @Test
    void collectSortsByTakeKeyLexicographically() {
        CellRef nine = ref(9, "door_nine");
        nine.locked = true;
        CellRef ten = ref(10, "door_ten");
        ten.locked = true;
        List<PlacedLockSection.PlacedLock> locks = PlacedLockSection.collect(List.of(nine, ten));
        assertEquals(2, locks.size());
        assertTrue(locks.get(0).takeKey().startsWith("10:"));
        assertTrue(locks.get(1).takeKey().startsWith("9:"));
    }

    // Record compact ctor: null strings normalize to "" so write
    // never NPEs and reads back empty.
    @Test
    void placedLockNormalizesNulls() throws IOException {
        PlacedLockSection.PlacedLock lock = new PlacedLockSection.PlacedLock(
                null, 5, true, null, null, -1);
        assertEquals("", lock.takeKey());
        assertEquals("", lock.key());
        assertEquals("", lock.trap());
        assertEquals(List.of(lock), readBytes(writeBytes(List.of(lock))));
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

        assertThrows(NullPointerException.class, () -> PlacedLockSection.write(null, List.of()));
        assertThrows(NullPointerException.class,
                () -> PlacedLockSection.write(new DataOutputStream(new ByteArrayOutputStream()), null));
        assertThrows(NullPointerException.class, () -> PlacedLockSection.read(null));
    }

    private static byte[] rawInt(int value) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(baos);
        out.writeInt(value);
        out.flush();
        return baos.toByteArray();
    }
}
