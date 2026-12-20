package io.github.jvmmw.actor;

import io.github.jvmmw.esm.CellRef;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Trap-fire delivery contract (Slice 2): the TRAP_FIRE decision payload the
 * delivery sink receives, and when the sink fires relative to the trap clear.
 * Upstream, Door/Container build an ActionTrap from the ref's trap spell and
 * tag it "Disarm Trap Fail" (door.cpp:178-181 / container.cpp:206-209
 * @ f4bec41); ActionTrap::executeImp casts from the trap source — trap-on-trap
 * on the telekinesis branch (actiontrap.cpp:20-27 @ f4bec41), trap-on-actor
 * otherwise (actiontrap.cpp:28-33 @ f4bec41) — and only then clears the trap
 * (actiontrap.cpp:34 @ f4bec41). The trap source is not an actor, so
 * CastSpell::cast skips the success roll and skill payment entirely
 * (spellcasting.cpp:394 @ f4bec41) and goes straight to inflict/launch
 * (spellcasting.cpp:436-441 @ f4bec41): no player cast roll exists upstream.
 * In Java the TRAP_FIRE arm today only clears the trap and drops spell and
 * sound (CellSceneBuilder.java:1051-1054); the parent adds a
 * trapFireSink mirroring lockMessageSink (CellSceneBuilder.java:116),
 * invoked in that arm before clearTrap, and wired in
 * JvmMwApp.wireLockGate (JvmMwApp.java:375-382) to resolve the spell by
 * id and apply it through the delivery layer. These tests pin the
 * decision payload and the sink invocation contract (TRAP_FIRE only,
 * exactly once, before the clear) against that shape. Note (batch-next8):
 * the production field is now
 * {@code BiConsumer<LockTrapGate.Decision, CellRef>} so the bolt arm can
 * origin at the trap ref; this file's local
 * {@code Consumer<Decision>} mirror is unchanged (invocation contract
 * only) and still compiles.
 */
class TrapFireDeliveryTest {

    /** ActionTrap sound id set by Door/Container (door.cpp:180 / container.cpp:208 @ f4bec41). */
    private static final String TRAP_FAIL_SOUND = "Disarm Trap Fail";

    @Test
    void unlockedTrappedDoorDecisionCarriesTrapPayloadForSink() {
        // !isLocked || hasKey with isTrapped builds ActionTrap(getTrap(), ptr)
        // and sets "Disarm Trap Fail" (door.cpp:173-181 @ f4bec41); the
        // ActionTrap ctor stores spell id + trap source (actiontrap.hpp:20-25
        // @ f4bec41). Java decide mirrors it (LockTrapGate.java:66-68).
        LockTrapGate.Decision d = LockTrapGate.decide(false, false, true, "firebite", "LockedDoor");
        assertEquals(LockTrapGate.Outcome.TRAP_FIRE, d.outcome());
        assertNull(d.message());
        assertEquals(TRAP_FAIL_SOUND, d.sound());
        assertEquals("firebite", d.trapSpellId());
    }

    @Test
    void unlockedTrappedContainerDecisionUsesSameFailSoundAndSpellPassthrough() {
        // Container builds the same ActionTrap with the same sound
        // (container.cpp:203-210 @ f4bec41); the caller lockedSound
        // ("LockedChest", container.cpp:215 @ f4bec41) must not leak into a
        // TRAP_FIRE payload, and the spell id passes through unchanged.
        LockTrapGate.Decision d = LockTrapGate.decide(false, false, true, "frosttrap", "LockedChest");
        assertEquals(LockTrapGate.Outcome.TRAP_FIRE, d.outcome());
        assertNull(d.message());
        assertEquals(TRAP_FAIL_SOUND, d.sound());
        assertEquals("frosttrap", d.trapSpellId());
    }

    @Test
    void unlockedTrappedWithKeyStillFiresTrapWithPayload() {
        // Key use requires locked (door.cpp:158 @ f4bec41): locked && hasKey
        // is false, !locked || hasKey is true, trapped -> TRAP_FIRE with the
        // fail sound and spell id (door.cpp:175-181 @ f4bec41). Holding the
        // key alone never disarms an unlocked trapped ref.
        LockTrapGate.Decision d = LockTrapGate.decide(false, true, true, "firebite", "LockedDoor");
        assertEquals(LockTrapGate.Outcome.TRAP_FIRE, d.outcome());
        assertEquals(TRAP_FAIL_SOUND, d.sound());
        assertEquals("firebite", d.trapSpellId());
    }

    @Test
    void sinkReceivesTrapFireDecisionOnceBeforeTrapIsCleared() {
        // Parent arm sequence (CellSceneBuilder.java:1051-1054 today clears
        // only): on TRAP_FIRE invoke trapFireSink(decision), then clearTrap.
        // Ordering mirrors upstream cast-then-clear (actiontrap.cpp:26-34
        // @ f4bec41): inside the sink the ref still carries its trap spell.
        CellRef ref = new CellRef();
        ref.trap = "firebite";
        LockTrapGate.Decision d = LockTrapGate.decide(ref.locked, false, !ref.trap.isEmpty(),
                ref.trap, "LockedDoor");
        assertEquals(LockTrapGate.Outcome.TRAP_FIRE, d.outcome());

        List<LockTrapGate.Decision> delivered = new ArrayList<>();
        List<String> trapAtSink = new ArrayList<>();
        Consumer<LockTrapGate.Decision> trapFireSink = decision -> {
            delivered.add(decision);
            trapAtSink.add(ref.trap);
        };
        if (d.outcome() == LockTrapGate.Outcome.TRAP_FIRE) {
            trapFireSink.accept(d);
            LockTrapGate.clearTrap(ref);
        }

        assertEquals(1, delivered.size());
        assertEquals("firebite", delivered.get(0).trapSpellId());
        assertEquals(TRAP_FAIL_SOUND, delivered.get(0).sound());
        assertNull(delivered.get(0).message());
        assertEquals(List.of("firebite"), trapAtSink);
        assertEquals("", ref.trap);
    }

    @Test
    void sinkIsNotInvokedOnNonTrapOutcomes() {
        // Only TRAP_FIRE reaches ActionTrap (door.cpp:175-181 @ f4bec41):
        // key-used disarms instead (door.cpp:164-170 @ f4bec41), untrapped
        // proceeds, locked-without-key is FailedAction (door.cpp:233-239
        // @ f4bec41). No other outcome carries a trapSpellId to deliver
        // (LockTrapGate.java:62-72).
        List<LockTrapGate.Decision> delivered = new ArrayList<>();
        Consumer<LockTrapGate.Decision> trapFireSink = delivered::add;

        LockTrapGate.Decision keyUsed = LockTrapGate.decide(true, true, true, "firebite", "LockedDoor");
        LockTrapGate.Decision proceed = LockTrapGate.decide(false, false, false, "", "LockedDoor");
        LockTrapGate.Decision locked = LockTrapGate.decide(true, false, true, "firebite", "LockedChest");
        for (LockTrapGate.Decision d : List.of(keyUsed, proceed, locked)) {
            assertNull(d.trapSpellId());
            if (d.outcome() == LockTrapGate.Outcome.TRAP_FIRE) {
                trapFireSink.accept(d);
            }
        }
        assertEquals(List.of(), delivered);
    }

    @Test
    void trapFiresOnceThenProceedsAfterClear() {
        // ActionTrap clears the trap after casting (actiontrap.cpp:34
        // @ f4bec41; setTrap(RefId())), so a second activation of the same
        // ref finds no trap and proceeds instead of firing again.
        CellRef ref = new CellRef();
        ref.trap = "firebite";
        LockTrapGate.Decision first = LockTrapGate.decide(false, false, !ref.trap.isEmpty(),
                ref.trap, "LockedDoor");
        assertEquals(LockTrapGate.Outcome.TRAP_FIRE, first.outcome());
        LockTrapGate.clearTrap(ref);

        LockTrapGate.Decision second = LockTrapGate.decide(ref.locked, false,
                ref.trap != null && !ref.trap.isEmpty(), ref.trap, "LockedDoor");
        assertEquals(LockTrapGate.Outcome.PROCEED, second.outcome());
        assertNull(second.trapSpellId());
        assertNull(second.sound());
    }

    @Test
    void lockedTrappedWithKeyDisarmsInsteadOfFiring() {
        // locked && hasKey unlocks, clears the trap and plays "Disarm Trap"
        // (door.cpp:158-170 / container.cpp:177-189 @ f4bec41); isTrapped is
        // then false upstream so no ActionTrap is built. Java:
        // KEY_USED_PROCEED with null trapSpellId (LockTrapGate.java:62-64),
        // and the delivery sink stays silent.
        List<LockTrapGate.Decision> delivered = new ArrayList<>();
        Consumer<LockTrapGate.Decision> trapFireSink = delivered::add;

        LockTrapGate.Decision d = LockTrapGate.decide(true, true, true, "firebite", "LockedDoor");
        assertEquals(LockTrapGate.Outcome.KEY_USED_PROCEED, d.outcome());
        assertEquals("Disarm Trap", d.sound());
        assertNull(d.trapSpellId());
        if (d.outcome() == LockTrapGate.Outcome.TRAP_FIRE) {
            trapFireSink.accept(d);
        }
        assertEquals(List.of(), delivered);
    }
}
