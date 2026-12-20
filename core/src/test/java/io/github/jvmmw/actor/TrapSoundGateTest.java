package io.github.jvmmw.actor;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.jvmmw.esm.CellRef;

/**
 * Batch-next10 slice 1: gate sound firings (which
 * {@code LockTrapGate.Decision} arms play a sound).
 *
 * <p>Upstream anchors @ f4bec41: mwclass/door.cpp:162-169 (unlock
 * with key plays "Disarm Trap" when trapped, after the unlock),
 * door.cpp:175-181 + container.cpp:200-209 (locked without key
 * plays the FailedAction locked sound), container.cpp:182-189 and
 * mwworld/actiontrap.cpp:26-34 (trapped activation plays
 * "Disarm Trap Fail"). The builder arm itself is private and needs
 * a live scene, so this test replays the builder's exact switch
 * over the real {@code LockTrapGate.decide} with recording sinks
 * (same mirror shape as TrapCompletionTest, unmodified).
 * Limitation: firing order versus the unlock/message side effects
 * inside the builder is covered by construction, not pinned here.
 */
class TrapSoundGateTest {

    /** Exact replay of the builder's sound firings over real decide(). */
    private static List<String> fireSounds(LockTrapGate.Decision decision) {
        List<String> fired = new ArrayList<>();
        switch (decision.outcome()) {
            case LOCKED_NO_KEY, KEY_USED_PROCEED, TRAP_FIRE -> {
                if (decision.sound() != null) {
                    fired.add(decision.sound());
                }
            }
            default -> {
                // PROCEED never fires (its Decision carries no sound).
            }
        }
        return fired;
    }

    private static CellRef ref(boolean locked, boolean trapped, boolean hasKey) {
        CellRef ref = new CellRef();
        ref.locked = locked;
        ref.trap = trapped ? "fireball" : "";
        ref.key = hasKey ? "iron key" : "";
        return ref;
    }

    @Test
    void lockedWithoutKeyPlaysLockedSound() {
        CellRef ref = ref(true, false, false);
        LockTrapGate.Decision decision = LockTrapGate.decide(
            ref.locked, false, !ref.trap.isEmpty(), ref.trap, "LockedDoor");
        assertEquals(LockTrapGate.Outcome.LOCKED_NO_KEY, decision.outcome());
        assertEquals(List.of("LockedDoor"), fireSounds(decision));
    }

    @Test
    void keyUsedOnTrappedPlaysDisarmTrap() {
        CellRef ref = ref(true, true, true);
        LockTrapGate.Decision decision = LockTrapGate.decide(
            ref.locked, true, !ref.trap.isEmpty(), ref.trap, "LockedChest");
        assertEquals(LockTrapGate.Outcome.KEY_USED_PROCEED, decision.outcome());
        assertEquals(List.of("Disarm Trap"), fireSounds(decision));
    }

    @Test
    void keyUsedUntrappedPlaysNothing() {
        CellRef ref = ref(true, false, true);
        LockTrapGate.Decision decision = LockTrapGate.decide(
            ref.locked, true, !ref.trap.isEmpty(), ref.trap, "LockedDoor");
        assertEquals(LockTrapGate.Outcome.KEY_USED_PROCEED, decision.outcome());
        assertEquals(List.of(), fireSounds(decision));
    }

    @Test
    void trapFirePlaysDisarmTrapFail() {
        CellRef ref = ref(false, true, false);
        LockTrapGate.Decision decision = LockTrapGate.decide(
            ref.locked, false, !ref.trap.isEmpty(), ref.trap, "LockedDoor");
        assertEquals(LockTrapGate.Outcome.TRAP_FIRE, decision.outcome());
        assertEquals(List.of("Disarm Trap Fail"), fireSounds(decision));
    }

    @Test
    void plainProceedPlaysNothing() {
        CellRef ref = ref(false, false, false);
        LockTrapGate.Decision decision = LockTrapGate.decide(
            ref.locked, false, !ref.trap.isEmpty(), ref.trap, "LockedDoor");
        assertEquals(LockTrapGate.Outcome.PROCEED, decision.outcome());
        assertTrue(fireSounds(decision).isEmpty());
    }
}
