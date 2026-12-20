package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** CellRefLock derivation matrix, ZeroLock round-trip, unlock negation, and setter guards. */
class CellRefLockTest {
    @Test
    void blankDefaults() {
        // Blank defaults (components/esm3/cellref.cpp:266-270 @ f4bec41).
        CellRefLock state = new CellRefLock();
        assertEquals(0, state.getLockLevel());
        assertFalse(state.isLocked());
        assertEquals("", state.getKey());
        assertEquals("", state.getTrap());
        assertEquals(-1, state.referenceBlocked);
        assertFalse(state.hasChanged());
        assertEquals(Integer.MAX_VALUE, CellRefLock.ZERO_LOCK);
    }

    @Test
    void derivationMatrixContentFile() {
        // Content file (cellref.cpp:158-159): a key alone locks, even at level 0.
        assertTrue(CellRefLock.deriveLockedAfterLoad(false, 0, true));
        assertTrue(CellRefLock.deriveLockedAfterLoad(false, 5, true));
        assertTrue(CellRefLock.deriveLockedAfterLoad(true, 5, true));
        assertFalse(CellRefLock.deriveLockedAfterLoad(true, 0, true));
        assertFalse(CellRefLock.deriveLockedAfterLoad(true, -3, true));
        // A key with the negated (previously unlocked) level still locks from a content file.
        assertTrue(CellRefLock.deriveLockedAfterLoad(false, -3, true));
        // ZeroLock is positive, so a saved locked-at-0 ref derives locked here too.
        assertTrue(CellRefLock.deriveLockedAfterLoad(true, CellRefLock.ZERO_LOCK, true));
    }

    @Test
    void derivationMatrixSaveFormat() {
        // Save format (cellref.cpp:160-161): only a positive level locks; a key alone does not.
        assertFalse(CellRefLock.deriveLockedAfterLoad(false, 0, false));
        assertTrue(CellRefLock.deriveLockedAfterLoad(false, 5, false));
        assertTrue(CellRefLock.deriveLockedAfterLoad(true, 5, false));
        assertFalse(CellRefLock.deriveLockedAfterLoad(true, 0, false));
        assertFalse(CellRefLock.deriveLockedAfterLoad(false, -3, false));
    }

    @Test
    void zeroLockAfterLoad() {
        // cellref.cpp:162-163: ZeroLock reads back as 0; any other level passes through.
        assertEquals(0, CellRefLock.lockLevelAfterLoad(CellRefLock.ZERO_LOCK));
        assertEquals(7, CellRefLock.lockLevelAfterLoad(7));
        assertEquals(-7, CellRefLock.lockLevelAfterLoad(-7));
        assertEquals(0, CellRefLock.lockLevelAfterLoad(0));

        // Instance derive (cellref.cpp:156-164) applies both halves to the holder.
        CellRefLock state = new CellRefLock();
        state.setLockLevel(CellRefLock.ZERO_LOCK);
        state.deriveLockedAfterLoad(true, false);
        assertTrue(state.isLocked());
        assertEquals(0, state.getLockLevel());

        CellRefLock keyed = new CellRefLock();
        keyed.deriveLockedAfterLoad(false, true);
        assertTrue(keyed.isLocked());
        assertEquals(0, keyed.getLockLevel());
    }

    @Test
    void zeroLockRoundTrip() {
        // Locked at level 0 saves as ZeroLock (cellref.cpp:233-238) and loads back locked at 0.
        CellRefLock state = new CellRefLock();
        state.lock(0);
        assertTrue(state.isLocked());
        assertEquals(CellRefLock.ZERO_LOCK, CellRefLock.lockLevelForSave(state.isLocked(), state.getLockLevel()));

        CellRefLock loaded = new CellRefLock();
        loaded.setLockLevel(CellRefLock.ZERO_LOCK);
        loaded.deriveLockedAfterLoad(true, false);
        assertTrue(loaded.isLocked());
        assertEquals(0, loaded.getLockLevel());
    }

    @Test
    void lockLevelForSaveMatrix() {
        // cellref.cpp:233-238: only a locked level of 0 encodes as ZeroLock.
        assertEquals(CellRefLock.ZERO_LOCK, CellRefLock.lockLevelForSave(true, 0));
        assertEquals(7, CellRefLock.lockLevelForSave(true, 7));
        assertEquals(-7, CellRefLock.lockLevelForSave(true, -7));
        // Unlocked refs write no FLTV at all upstream; the helper leaves the level untouched.
        assertEquals(0, CellRefLock.lockLevelForSave(false, 0));
        assertEquals(7, CellRefLock.lockLevelForSave(false, 7));
    }

    @Test
    void lockUnlockNegation() {
        CellRefLock state = new CellRefLock();
        state.lock(30);
        assertEquals(30, state.getLockLevel());
        assertTrue(state.isLocked());
        // cellref.cpp:325-329: unlock negates the level and clears the flag.
        state.unlock();
        assertEquals(-30, state.getLockLevel());
        assertFalse(state.isLocked());
        // A second unlock negates again (level 30) but stays unlocked, literally.
        state.unlock();
        assertEquals(30, state.getLockLevel());
        assertFalse(state.isLocked());

        // Locking at 0 then unlocking negates 0 to 0.
        CellRefLock zero = new CellRefLock();
        zero.lock(0);
        zero.unlock();
        assertEquals(0, zero.getLockLevel());
        assertFalse(zero.isLocked());
    }

    @Test
    void guardNoOps() {
        // Guarded setters (cellref.cpp:305-317, :352-364, :366-378) flag nothing at the current value.
        CellRefLock state = new CellRefLock();
        state.setLockLevel(0);
        state.setKey("");
        state.setTrap("");
        assertFalse(state.hasChanged());

        state.setLockLevel(10);
        assertTrue(state.hasChanged());
        assertEquals(10, state.getLockLevel());

        CellRefLock keyed = new CellRefLock();
        keyed.setKey("key1");
        assertTrue(keyed.hasChanged());
        assertEquals("key1", keyed.getKey());

        CellRefLock trapped = new CellRefLock();
        trapped.setTrap("trap1");
        assertTrue(trapped.hasChanged());
        assertEquals("trap1", trapped.getTrap());
    }

    @Test
    void setLockedSetsNoChangedFlag() {
        // cellref.cpp:342-350 sets no mChanged, unlike setLockLevel: pin the quirk.
        CellRefLock state = new CellRefLock();
        state.setLocked(true);
        assertTrue(state.isLocked());
        assertFalse(state.hasChanged());

        // lock(0) on a fresh ref: setLockLevel(0) is a guarded no-op, so still no flag.
        CellRefLock zero = new CellRefLock();
        zero.lock(0);
        assertTrue(zero.isLocked());
        assertFalse(zero.hasChanged());
    }

    @Test
    void keyTrapLowercase() {
        // RefIds normalize lowercase; re-setting the same id in another case is a guarded no-op.
        CellRefLock state = new CellRefLock();
        state.setKey("Dungeon_Key_01");
        assertEquals("dungeon_key_01", state.getKey());
        state.setTrap("Poison_Trap");
        assertEquals("poison_trap", state.getTrap());

        CellRefLock again = new CellRefLock();
        again.setKey("dungeon_key_01");
        again.setKey("DUNGEON_KEY_01");
        assertEquals("dungeon_key_01", again.getKey());
        assertTrue(again.hasChanged());
    }
}
