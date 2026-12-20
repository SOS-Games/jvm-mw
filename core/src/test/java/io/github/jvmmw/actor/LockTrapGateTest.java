package io.github.jvmmw.actor;

import io.github.jvmmw.esm.CellRef;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Lock/key/trap activation gate truth table (door.cpp/container.cpp @ f4bec41). */
class LockTrapGateTest {
    @Test
    void lockedTrappedNoKeyIsLockedNoKeyAndTrapDoesNotFire() {
        // locked && hasKey = true && false = false; !locked || hasKey = false || false = false
        // -> LOCKED_NO_KEY (door.cpp:233-239 @ f4bec41); empty FailedAction message, locked sound only.
        LockTrapGate.Decision d = LockTrapGate.decide(true, false, true, "firebite", "LockedDoor");
        assertEquals(LockTrapGate.Outcome.LOCKED_NO_KEY, d.outcome());
        assertNull(d.message());
        assertEquals("LockedDoor", d.sound());
        assertNull(d.trapSpellId());
    }

    @Test
    void lockedTrappedWithKeyUsesKeyAndDisarmsTrap() {
        // locked && hasKey = true && true = true -> KEY_USED_PROCEED (door.cpp:158-171 @ f4bec41);
        // trapped, so "Disarm Trap" sound (door.cpp:167-168 / container.cpp:185-186 @ f4bec41).
        LockTrapGate.Decision d = LockTrapGate.decide(true, true, true, "firebite", "LockedDoor");
        assertEquals(LockTrapGate.Outcome.KEY_USED_PROCEED, d.outcome());
        assertEquals("#{sKeyUsed}", d.message());
        assertEquals("Disarm Trap", d.sound());
        assertNull(d.trapSpellId());
    }

    @Test
    void lockedUntrappedWithKeyUsesKeySilently() {
        // locked && hasKey = true -> KEY_USED_PROCEED; !trapped, so no disarm sound (door.cpp:164 @ f4bec41).
        LockTrapGate.Decision d = LockTrapGate.decide(true, true, false, "", "LockedChest");
        assertEquals(LockTrapGate.Outcome.KEY_USED_PROCEED, d.outcome());
        assertEquals("#{sKeyUsed}", d.message());
        assertNull(d.sound());
        assertNull(d.trapSpellId());
    }

    @Test
    void lockedUntrappedNoKeyUsesCallerLockedSound() {
        // locked && hasKey = false; !locked || hasKey = false -> LOCKED_NO_KEY with the
        // caller-supplied container sound (container.cpp:215 @ f4bec41).
        LockTrapGate.Decision d = LockTrapGate.decide(true, false, false, "", "LockedChest");
        assertEquals(LockTrapGate.Outcome.LOCKED_NO_KEY, d.outcome());
        assertNull(d.message());
        assertEquals("LockedChest", d.sound());
        assertNull(d.trapSpellId());
    }

    @Test
    void unlockedTrappedFiresTrap() {
        // locked && hasKey = false; !locked || hasKey = true; trapped -> TRAP_FIRE
        // (door.cpp:175-181 / container.cpp:203-209 @ f4bec41), spell id passed through.
        LockTrapGate.Decision d = LockTrapGate.decide(false, false, true, "firebite", "LockedDoor");
        assertEquals(LockTrapGate.Outcome.TRAP_FIRE, d.outcome());
        assertNull(d.message());
        assertEquals("Disarm Trap Fail", d.sound());
        assertEquals("firebite", d.trapSpellId());
    }

    @Test
    void unlockedTrappedWithKeyStillFiresTrap() {
        // Key use requires locked (door.cpp:158 @ f4bec41): locked && hasKey = false && true = false;
        // !locked || hasKey = true; trapped -> TRAP_FIRE. A key alone never disarms.
        LockTrapGate.Decision d = LockTrapGate.decide(false, true, true, "firebite", "LockedDoor");
        assertEquals(LockTrapGate.Outcome.TRAP_FIRE, d.outcome());
        assertEquals("Disarm Trap Fail", d.sound());
        assertEquals("firebite", d.trapSpellId());
    }

    @Test
    void unlockedUntrappedProceeds() {
        // locked && hasKey = false; !locked || hasKey = true; !trapped -> PROCEED
        // (door.cpp:184-231 teleport/door, container.cpp:193-201 open @ f4bec41).
        LockTrapGate.Decision d = LockTrapGate.decide(false, false, false, "", "LockedDoor");
        assertEquals(LockTrapGate.Outcome.PROCEED, d.outcome());
        assertNull(d.message());
        assertNull(d.sound());
        assertNull(d.trapSpellId());
        // hasKey does not change the untrapped proceed branch.
        assertEquals(LockTrapGate.Outcome.PROCEED,
                LockTrapGate.decide(false, true, false, "", "LockedDoor").outcome());
    }

    @Test
    void applyUnlockNegatesLockLevelAndClearsLocked() {
        // setLockLevel(-getLockLevel()); setLocked(false) (cellref.cpp:327-328 @ f4bec41):
        // -25 encodes unlocked at magnitude 25.
        CellRef ref = new CellRef();
        ref.lockLevel = 25;
        ref.locked = true;
        LockTrapGate.applyUnlock(ref);
        assertEquals(-25, ref.lockLevel);
        assertFalse(ref.locked);
        // Literal negation again flips back: -(-25) = 25 (cellref.cpp:327 @ f4bec41).
        LockTrapGate.applyUnlock(ref);
        assertEquals(25, ref.lockLevel);
        assertFalse(ref.locked);
    }

    @Test
    void clearTrapEmptiesTrapId() {
        // setTrap(RefId()) (actiontrap.cpp:34 @ f4bec41; also door.cpp:166 / container.cpp:184 on key use).
        CellRef ref = new CellRef();
        ref.trap = "firebite";
        LockTrapGate.clearTrap(ref);
        assertEquals("", ref.trap);
    }

    @Test
    void keyUsedSequenceUnlocksAndClearsTrapBeforeProceed() {
        // Caller sequence for KEY_USED_PROCEED on a locked+trapped ref with its key in hand:
        // decide -> applyUnlock + clearTrap (door.cpp:162-169 @ f4bec41), then proceed.
        CellRef ref = new CellRef();
        ref.lockLevel = 25;
        ref.locked = true;
        ref.trap = "firebite";
        LockTrapGate.Decision d = LockTrapGate.decide(ref.locked, true, !ref.trap.isEmpty(),
                ref.trap, "LockedDoor");
        assertEquals(LockTrapGate.Outcome.KEY_USED_PROCEED, d.outcome());
        LockTrapGate.applyUnlock(ref);
        LockTrapGate.clearTrap(ref);
        assertEquals(-25, ref.lockLevel);
        assertFalse(ref.locked);
        assertEquals("", ref.trap);
        assertTrue(ref.lockLevel < 0);
    }
}
