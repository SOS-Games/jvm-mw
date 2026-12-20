package io.github.jvmmw.actor;

import io.github.jvmmw.esm.CellRef;
import io.github.jvmmw.esm.EsmEffect;
import io.github.jvmmw.esm.EsmSpell;
import io.github.jvmmw.esm.MagicRules;
import io.github.jvmmw.render.DoorSwing;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Slice B (batch next7) — trap completion: self-range delivery arm order,
 * bolt ownership context, and the "Disarm Trap Fail" sound payload.
 * Extends LockTrapGateTest / TrapFireDeliveryTest patterns in a new file
 * only; neither existing file is modified.
 *
 * <p>Upstream anchors @ f4bec41: trap construction + sound
 * (door.cpp:173-182 / container.cpp:203-210, sound played before
 * executeImp in action.cpp:29-59); cast-then-clear
 * (actiontrap.cpp:10-35, Action(false, trapSource) at
 * actiontrap.hpp:20-25); non-actor caster skips roll/payment and inflicts
 * self/touch then launches the bolt unconditionally
 * (spellcasting.cpp:385-444). Telekinesis trap-on-trap
 * (actiontrap.cpp:20-27) is pinned only as a negative below: Java picks
 * are capped at DoorSwing.MAX_ACTIVATE and neither LockTrapGate.decide
 * nor Decision carries distance/actor input today.
 *
 * <p>Production wiring is parent-owned, not exercised here: the range0
 * self arm inserted FIRST in JvmMwApp.wireLockGate's trapFireSink
 * (before the range1 touch arm, neutral Caster, selfCast/stackable
 * false, flagged self-to-trapSource divergence) and the non-player
 * shooter path in CellSceneBuilder.spawnBolt. The range-dispatch tests
 * below are a test-local mirror of that intended arm order
 * (range0, then range1, then range2 — production order in
 * JvmMwApp.castSelectedSpell) over real EsmSpell/EsmEffect fixtures;
 * they do not call production rendering code. Sound playback is
 * deferred (no one-shot surface exists): only Decision.sound() is
 * pinned, never audible output. Note (batch-next8): the production
 * trapFireSink field is now
 * {@code BiConsumer<LockTrapGate.Decision, CellRef>} (bolt origin at
 * the trap ref, projectilemanager.cpp:294 @ f4bec41); this file's local
 * {@code Consumer<Decision>} mirrors are unchanged and still compile,
 * and the Decision reflection pins below hold (Decision not extended).
 */
class TrapCompletionTest {

    /** ActionTrap sound id set by Door/Container (door.cpp:180 / container.cpp:208 @ f4bec41). */
    private static final String TRAP_FAIL_SOUND = "Disarm Trap Fail";

    // ---- Decision payload pins over the real LockTrapGate.decide ----

    @Test
    void trappedUnlockedFiresTrapWithFailSoundAndSpellPayload() {
        // !locked || hasKey with isTrapped builds ActionTrap(getTrap(), ptr)
        // and sets "Disarm Trap Fail" (door.cpp:173-182 @ f4bec41).
        LockTrapGate.Decision d = LockTrapGate.decide(false, false, true, "firebite", "LockedDoor");
        assertEquals(LockTrapGate.Outcome.TRAP_FIRE, d.outcome());
        assertNull(d.message());
        assertEquals(TRAP_FAIL_SOUND, d.sound());
        assertEquals("firebite", d.trapSpellId());
    }

    @Test
    void trappedUnlockedWithHeldKeyStillFiresTrapWithFailSound() {
        // Key use requires locked (door.cpp:158 @ f4bec41): locked && hasKey
        // is false here, so the trap fires with the fail sound and spell id
        // even though the player holds the key (door.cpp:175-181 @ f4bec41).
        LockTrapGate.Decision d = LockTrapGate.decide(false, true, true, "frosttrap", "LockedChest");
        assertEquals(LockTrapGate.Outcome.TRAP_FIRE, d.outcome());
        assertEquals(TRAP_FAIL_SOUND, d.sound());
        assertEquals("frosttrap", d.trapSpellId());
    }

    @Test
    void lockedTrappedWithKeyDisarmsWithDisarmTrapSoundAndNoSpell() {
        // locked && hasKey uses the key, clears the trap and plays
        // "Disarm Trap" (door.cpp:158-170 / container.cpp:177-189 @ f4bec41);
        // no trap spell is carried to any delivery sink.
        LockTrapGate.Decision d = LockTrapGate.decide(true, true, true, "firebite", "LockedDoor");
        assertEquals(LockTrapGate.Outcome.KEY_USED_PROCEED, d.outcome());
        assertEquals("#{sKeyUsed}", d.message());
        assertEquals("Disarm Trap", d.sound());
        assertNull(d.trapSpellId());
    }

    @Test
    void untrappedPathsCarryNoTrapSpell() {
        // Untrapped proceed and locked-without-key paths never carry a trap
        // spell: only TRAP_FIRE sets trapSpellId (LockTrapGate.decide).
        LockTrapGate.Decision proceed = LockTrapGate.decide(false, false, false, "", "LockedDoor");
        assertEquals(LockTrapGate.Outcome.PROCEED, proceed.outcome());
        assertNull(proceed.sound());
        assertNull(proceed.trapSpellId());

        LockTrapGate.Decision locked = LockTrapGate.decide(true, false, true, "firebite", "LockedChest");
        assertEquals(LockTrapGate.Outcome.LOCKED_NO_KEY, locked.outcome());
        assertEquals("LockedChest", locked.sound());
        assertNull(locked.trapSpellId());
    }

    // ---- Neutral caster: no roll, no payment (real MagicRules.Caster) ----

    @Test
    void neutralCasterCarriesNoCastRollOrPaymentInputs() {
        // The trap source is not an actor, so CastSpell::cast skips the
        // success roll and skill payment entirely (spellcasting.cpp:394
        // @ f4bec41) and inflicts/launches directly (:436-441 @ f4bec41).
        // The parent sink's neutral Caster mirrors that: uncapped chance
        // 100 ("when nobody casts") and unit fatigue term by default.
        MagicRules.Caster caster = new MagicRules.Caster();
        assertEquals(100.0, caster.uncappedChance);
        assertEquals(1.0, caster.fatigueTerm);
        assertEquals(0.0, caster.willpower);
        assertEquals(0.0, caster.luck);
    }

    // ---- Sink-delivery mirror (accept-before-clear) ----

    @Test
    void sinkReceivesTrapFireOnceWithTrapStillSetBeforeClear() {
        // Production TRAP_FIRE arm order (CellSceneBuilder applyLockGate):
        // trapFireSink.accept(decision), then clearTrap — mirroring
        // cast-then-clear upstream (actiontrap.cpp:26-34 @ f4bec41):
        // inside the sink the ref still carries its trap spell.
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
    void sinkStaysSilentOnNonTrapOutcomesSoTrapClearsOnlyAfterTrapFire() {
        // Only TRAP_FIRE reaches ActionTrap (door.cpp:175-181 @ f4bec41);
        // key-used disarms instead (door.cpp:164-170 @ f4bec41) and the
        // other outcomes carry no trapSpellId to deliver.
        List<LockTrapGate.Decision> delivered = new ArrayList<>();
        Consumer<LockTrapGate.Decision> trapFireSink = delivered::add;

        CellRef ref = new CellRef();
        ref.lockLevel = 25;
        ref.locked = true;
        ref.trap = "firebite";
        LockTrapGate.Decision keyUsed = LockTrapGate.decide(ref.locked, true, !ref.trap.isEmpty(),
                ref.trap, "LockedDoor");
        assertEquals(LockTrapGate.Outcome.KEY_USED_PROCEED, keyUsed.outcome());
        LockTrapGate.applyUnlock(ref);
        LockTrapGate.clearTrap(ref);
        if (keyUsed.outcome() == LockTrapGate.Outcome.TRAP_FIRE) {
            trapFireSink.accept(keyUsed);
        }
        assertEquals(List.of(), delivered);
        assertEquals("", ref.trap);
    }

    // ---- Range-dispatch mirror: range0 self FIRST, then touch, then bolt ----

    /** One fixture effect line at the given range (0=self, 1=touch, 2=target/bolt). */
    private static EsmEffect effect(int range) {
        return new EsmEffect(0, -1, -1, range, 0, 0, 1, 1);
    }

    /** Fixture spell carrying one effect line per given range, in order. */
    private static EsmSpell spell(String id, int... ranges) {
        EsmSpell spell = new EsmSpell();
        spell.id = id;
        for (int range : ranges) {
            spell.effects.add(effect(range));
        }
        return spell;
    }

    /** Test-local mirror of the parent predicate: any line at this range. */
    private static boolean hasRange(EsmSpell spell, int range) {
        for (EsmEffect line : spell.effects) {
            if (line.range == range) {
                return true;
            }
        }
        return false;
    }

    /**
     * Test-local mirror of the intended parent sink dispatch: range0
     * (self) arm first, then range1 (touch), then range2 (bolt) —
     * production order in JvmMwApp.castSelectedSpell; the parent inserts
     * the range0 arm before range1 in wireLockGate's trapFireSink.
     * Upstream inflicts self lines on the caster unconditionally
     * (spellcasting.cpp:436 @ f4bec41), touch on the target (:438-439
     * @ f4bec41), and launches the bolt unconditionally (:441 @ f4bec41).
     */
    private static List<Integer> dispatchArms(EsmSpell spell) {
        List<Integer> arms = new ArrayList<>();
        if (hasRange(spell, 0)) {
            arms.add(0);
        }
        if (hasRange(spell, 1)) {
            arms.add(1);
        }
        if (hasRange(spell, 2)) {
            arms.add(2);
        }
        return arms;
    }

    @Test
    void selfOnlySpellSelectsOnlyRange0Arm() {
        assertEquals(List.of(0), dispatchArms(spell("selftrap", 0)));
    }

    @Test
    void touchOnlySpellSelectsOnlyRange1Arm() {
        assertEquals(List.of(1), dispatchArms(spell("touchtrap", 1)));
    }

    @Test
    void boltOnlySpellSelectsOnlyRange2Arm() {
        assertEquals(List.of(2), dispatchArms(spell("bolttrap", 2)));
    }

    @Test
    void mixedSpellDispatchesRange0BeforeRange1BeforeRange2() {
        List<Integer> arms = dispatchArms(spell("mixedtrap", 2, 0, 1));
        assertEquals(List.of(0, 1, 2), arms);
        assertTrue(arms.indexOf(0) < arms.indexOf(1));
        assertTrue(arms.indexOf(1) < arms.indexOf(2));
    }

    @Test
    void touchBoltSpellWithoutSelfLineSkipsRange0Arm() {
        assertEquals(List.of(1, 2), dispatchArms(spell("touchbolttrap", 1, 2)));
    }

    @Test
    void spellWithNoEffectLinesSelectsNoArm() {
        assertEquals(List.of(), dispatchArms(spell("emptytrap")));
    }

    // ---- Telekinesis negative pin: no distance/actor input exists today ----

    @Test
    void decideCarriesNoDistanceOrActorInputForTelekinesisBranch() {
        // Upstream sends the out-of-range player activation to trap-on-trap
        // (actiontrap.cpp:20-27 @ f4bec41). That branch is unrepresentable
        // today: decide takes only (locked, hasKey, trapped, trapSpellId,
        // lockedSound) and Decision carries no distance/actor field, while
        // every Java pick is capped at DoorSwing.MAX_ACTIVATE. Pin the
        // current shape instead of inventing a distance parameter.
        Method decide;
        try {
            decide = LockTrapGate.class.getMethod("decide",
                    boolean.class, boolean.class, boolean.class, String.class, String.class);
        } catch (NoSuchMethodException e) {
            throw new AssertionError("LockTrapGate.decide signature changed", e);
        }
        assertEquals(5, decide.getParameterCount());
        for (Method m : LockTrapGate.class.getDeclaredMethods()) {
            for (Class<?> param : m.getParameterTypes()) {
                assertTrue(param != float.class && param != double.class,
                        "unexpected distance-like parameter on " + m.getName());
            }
        }
        List<String> components = new ArrayList<>();
        for (var component : LockTrapGate.Decision.class.getRecordComponents()) {
            components.add(component.getName());
        }
        assertEquals(List.of("outcome", "message", "sound", "trapSpellId"), components);
        assertEquals(192f, DoorSwing.MAX_ACTIVATE);
    }
}
