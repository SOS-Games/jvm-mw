package io.github.jvmmw.actor;

import io.github.jvmmw.esm.CellRef;
import io.github.jvmmw.esm.MagicRules;
import io.github.jvmmw.render.DoorSwing;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Slice 2 (batch next10) — telekinesis Option B: extended activation picks
 * plus beyond-range self trap. Headless seam only, per contract: the pure
 * {@link DoorSwing#telekinesisMaxDistance(float)} table, the strict
 * beyond-range predicate, the real {@link LockTrapGate#decide} TRAP_FIRE
 * outcome routed through test-local sink mirrors (the
 * {@code TrapCompletionTest} precedent at its sink-delivery test), and the
 * real {@link MagicEffects#magnitudeOf} aggregate over
 * {@link EffectInstance} fixtures. No pick/AABB test: extended ray picks
 * need live scene nodes and are not headless; they get a manual in-game
 * check at close-out.
 *
 * <p>Upstream anchors @ f4bec41: self-vs-actor trap branch on strict
 * {@code > getMaxActivationDistance()}, both branches clear the trap
 * (mwworld/actiontrap.cpp:10-35, branch :20-27); max activation distance
 * (mwworld/worldimp.cpp:883-891) and GUI gate + telekinesis magnitude +
 * focus extension + allowTelekinesis rejection (:898-922, extension :916);
 * {@code feetToGameUnits} = feet * ceil(UnitsPerFoot)
 * (worldimp.cpp:3428-3433; components/misc/constants.hpp:11,
 * UnitsPerFoot 21.33333333f, ceil 22); door allowTelekinesis +
 * teleport guard (mwclass/door.cpp:247-253, :186-192); actor
 * allowTelekinesis false (mwclass/actor.cpp:60-63); self-inflict lines
 * land on the trap-source object (mwmechanics/spellcasting.cpp:436-441).
 * Java anchors: DoorSwing.MAX_ACTIVATE 192f (DoorSwing.java:27),
 * MagicRules.EFFECT_TELEKINESIS 59 (MagicRules.java:176),
 * MagicEffects.magnitudeOf (MagicEffects.java:55 instance, :86 static).
 * {@code LockTrapGate.decide}/{@code Decision} stay untouched, so the
 * TrapCompletionTest reflection pin holds verbatim.
 *
 * <p>Production wiring is parent-owned, not exercised here: the
 * {@code CellSceneBuilder.applyLockGate(ref, lockedSound, beyondRange)}
 * overload, {@code activationMaxDistance()} computed once per pick site,
 * the {@code trapSelfFireSink} field, and the JvmMwApp log-only self-sink
 * wiring. The sink tests below are a test-local mirror of the contract's
 * combined TRAP_FIRE order only: in-range = player sink, then sound sink,
 * then clearTrap; beyond-range = self sink, then sound sink, then
 * clearTrap, return "". They never call production rendering code.
 *
 * <p>Deferred halves / documented divergences (contract slice 2):
 * self-arm bolt launch + area splash around the trap (upstream can still
 * splash a near player; near-unreachable past 192, documented divergence —
 * Java self-sink is log-only / no player delivery, bolt launch skipped);
 * corpse telekinesis classification; GUI/console focus paths;
 * GMST-driven {@code iMaxActivateDist} (Java hardcodes 192f, pinned);
 * verifying the class.hpp default-allow body before relying on ACTI/item
 * picks beyond doors/containers.
 */
class TelekinesisTrapTest {

    /** ActionTrap sound id set by Door/Container (door.cpp:180 / container.cpp:208 @ f4bec41). */
    private static final String TRAP_FAIL_SOUND = "Disarm Trap Fail";

    // ---- (a) Range table via the pure helper ----
    // worldimp.cpp:916 extends the max distance by
    // feetToGameUnits(magnitude) = magnitude * ceil(21.333...) = magnitude * 22
    // (worldimp.cpp:3428-3433, constants.hpp:11 @ f4bec41).

    @Test
    void telekinesisMaxDistanceTable() {
        assertEquals(192f, DoorSwing.telekinesisMaxDistance(192f, 0f), 1e-6f);
        assertEquals(412f, DoorSwing.telekinesisMaxDistance(192f, 10f), 1e-6f);
        assertEquals(1292f, DoorSwing.telekinesisMaxDistance(192f, 50f), 1e-6f);
        // Zero magnitude is exactly the pinned base cap, never below it.
        assertEquals(DoorSwing.MAX_ACTIVATE, DoorSwing.telekinesisMaxDistance(192f, 0f), 1e-6f);
        assertEquals(192f, DoorSwing.MAX_ACTIVATE);
    }

    // ---- (b) Strict-> beyond-range boundary ----

    /**
     * Test-local mirror of the parent predicate: beyond-range is a strict
     * {@code >} against the base max activation distance, not against the
     * telekinesis-extended pick distance (actiontrap.cpp:20-22 compares the
     * focus distance to {@code getMaxActivationDistance()}; the extension at
     * worldimp.cpp:916 only widens the pick). A distance that is pickable
     * via telekinesis is therefore still beyond-range for the trap.
     */
    private static boolean beyondRange(float dist) {
        return dist > DoorSwing.MAX_ACTIVATE;
    }

    @Test
    void beyondRangeBoundaryIsStrictGreaterThanMaxActivate() {
        assertFalse(beyondRange(192.0f));
        assertFalse(beyondRange(191.999f));
        assertTrue(beyondRange(192.001f));
        // Pickable at magnitude 10 (extended max 412) yet still beyond the
        // 192 trap range: the self arm, not the player arm, must fire.
        assertTrue(192.001f < DoorSwing.telekinesisMaxDistance(192f, 10f));
        assertTrue(beyondRange(300f));
        assertFalse(beyondRange(DoorSwing.MAX_ACTIVATE));
    }

    // ---- (c) Sink-order mirrors over the real decide ----

    /**
     * Mirror of the contract's combined TRAP_FIRE routing in
     * {@code CellSceneBuilder.applyLockGate}: in-range delivers to the
     * player trap sink, beyond-range to the self sink, then the Slice-1
     * sound sink fires on {@code decision.sound()}, then the trap clears.
     * Trap is still set at every sink entry in both arms
     * (cast-then-clear, actiontrap.cpp:26-34 @ f4bec41).
     */
    private static final class SinkMirror {
        final List<LockTrapGate.Decision> playerDeliveries = new ArrayList<>();
        final List<LockTrapGate.Decision> selfDeliveries = new ArrayList<>();
        final List<LockTrapGate.Decision> soundDeliveries = new ArrayList<>();
        final List<String> trapAtPlayerSink = new ArrayList<>();
        final List<String> trapAtSelfSink = new ArrayList<>();
        final List<String> trapAtSoundSink = new ArrayList<>();
        final List<String> order = new ArrayList<>();

        final BiConsumer<LockTrapGate.Decision, CellRef> playerSink = (decision, ref) -> {
            playerDeliveries.add(decision);
            trapAtPlayerSink.add(ref.trap);
            order.add("player");
        };
        final BiConsumer<LockTrapGate.Decision, CellRef> selfSink = (decision, ref) -> {
            selfDeliveries.add(decision);
            trapAtSelfSink.add(ref.trap);
            order.add("self");
        };
        final BiConsumer<LockTrapGate.Decision, CellRef> soundSink = (decision, ref) -> {
            soundDeliveries.add(decision);
            trapAtSoundSink.add(ref.trap);
            order.add("sound");
        };

        void applyTrapFire(LockTrapGate.Decision decision, CellRef ref, boolean beyond) {
            if (decision.outcome() != LockTrapGate.Outcome.TRAP_FIRE) {
                return;
            }
            if (beyond) {
                selfSink.accept(decision, ref);
            } else {
                playerSink.accept(decision, ref);
            }
            if (decision.sound() != null) {
                soundSink.accept(decision, ref);
            }
            LockTrapGate.clearTrap(ref);
        }
    }

    private static CellRef trappedRef(String trapSpellId) {
        CellRef ref = new CellRef();
        ref.trap = trapSpellId;
        return ref;
    }

    @Test
    void beyondRangeTrapFireCallsSelfSinkOncePlayerSinkNeverTrapIntactThenCleared() {
        // Player activated outside trap range: trap-on-trap self cast
        // (actiontrap.cpp:20-27 @ f4bec41); the spell and the
        // "Disarm Trap Fail" sound still ride the Decision, and the trap
        // is cleared after the sink in both branches (:34 @ f4bec41).
        CellRef ref = trappedRef("firebite");
        LockTrapGate.Decision d = LockTrapGate.decide(ref.locked, false, !ref.trap.isEmpty(),
                ref.trap, "LockedDoor");
        assertEquals(LockTrapGate.Outcome.TRAP_FIRE, d.outcome());
        assertEquals(TRAP_FAIL_SOUND, d.sound());
        assertEquals("firebite", d.trapSpellId());
        assertNull(d.message());

        SinkMirror mirror = new SinkMirror();
        mirror.applyTrapFire(d, ref, beyondRange(300f));

        assertEquals(1, mirror.selfDeliveries.size());
        assertEquals(0, mirror.playerDeliveries.size());
        assertEquals(1, mirror.soundDeliveries.size());
        assertEquals("firebite", mirror.selfDeliveries.get(0).trapSpellId());
        assertEquals(TRAP_FAIL_SOUND, mirror.selfDeliveries.get(0).sound());
        assertEquals(List.of("firebite"), mirror.trapAtSelfSink);
        assertEquals(List.of("firebite"), mirror.trapAtSoundSink);
        assertEquals(List.of("self", "sound"), mirror.order);
        assertEquals("", ref.trap);
    }

    @Test
    void inRangeTrapFireCallsPlayerSinkOnceSelfSinkNeverTrapIntactThenCleared() {
        // Exactly at the boundary is in range (strict >): player-activated
        // within range casts trap-on-actor (actiontrap.cpp:28-33 @ f4bec41).
        CellRef ref = trappedRef("frosttrap");
        LockTrapGate.Decision d = LockTrapGate.decide(ref.locked, false, !ref.trap.isEmpty(),
                ref.trap, "LockedChest");
        assertEquals(LockTrapGate.Outcome.TRAP_FIRE, d.outcome());

        SinkMirror mirror = new SinkMirror();
        mirror.applyTrapFire(d, ref, beyondRange(192.0f));

        assertEquals(1, mirror.playerDeliveries.size());
        assertEquals(0, mirror.selfDeliveries.size());
        assertEquals(1, mirror.soundDeliveries.size());
        assertEquals("frosttrap", mirror.playerDeliveries.get(0).trapSpellId());
        assertEquals(TRAP_FAIL_SOUND, mirror.playerDeliveries.get(0).sound());
        assertEquals(List.of("frosttrap"), mirror.trapAtPlayerSink);
        assertEquals(List.of("frosttrap"), mirror.trapAtSoundSink);
        assertEquals(List.of("player", "sound"), mirror.order);
        assertEquals("", ref.trap);
    }

    @Test
    void nonTrapOutcomesFireNoTrapSinkInEitherArm() {
        // Only TRAP_FIRE reaches ActionTrap (door.cpp:175-181 @ f4bec41);
        // key-used disarms instead (door.cpp:164-170 @ f4bec41), so neither
        // the player sink nor the self sink may fire beyond range either.
        SinkMirror mirror = new SinkMirror();

        CellRef untrapped = new CellRef();
        LockTrapGate.Decision proceed = LockTrapGate.decide(false, false, false, "", "LockedDoor");
        assertEquals(LockTrapGate.Outcome.PROCEED, proceed.outcome());
        mirror.applyTrapFire(proceed, untrapped, true);

        CellRef lockedTrapped = trappedRef("firebite");
        lockedTrapped.locked = true;
        LockTrapGate.Decision keyUsed = LockTrapGate.decide(true, true, true, "firebite", "LockedDoor");
        assertEquals(LockTrapGate.Outcome.KEY_USED_PROCEED, keyUsed.outcome());
        mirror.applyTrapFire(keyUsed, lockedTrapped, true);

        assertEquals(List.of(), mirror.playerDeliveries);
        assertEquals(List.of(), mirror.selfDeliveries);
        assertEquals(List.of(), mirror.soundDeliveries);
        assertEquals("firebite", lockedTrapped.trap);
    }

    // ---- (d) Telekinesis magnitude aggregate ----

    /** Live-effect fixture shape copied from EffectInstancesTest.live. */
    private static EffectInstance live(int effectId, float lastRolled, String sourceId) {
        EffectInstance instance = new EffectInstance();
        instance.effectId = effectId;
        instance.skill = -1;
        instance.attribute = -1;
        instance.lastRolled = lastRolled;
        instance.sourceId = sourceId;
        instance.durationTotal = 10f;
        instance.timeLeft = 10f;
        return instance;
    }

    @Test
    void telekinesisAggregateSumsOnlyTelekinesisInstances() {
        // World extension reads the aggregated Telekinesis magnitude
        // (worldimp.cpp:911-916 @ f4bec41); other kinds never contribute.
        List<EffectInstance> live = List.of(
                live(MagicRules.EFFECT_TELEKINESIS, 10f, "telekinesis spell"),
                live(MagicRules.EFFECT_TELEKINESIS, 5.5f, "telekinesis potion"),
                live(14, 99f, "unrelated effect"));

        assertEquals(15.5f, MagicEffects.magnitudeOf(live, MagicRules.EFFECT_TELEKINESIS), 1e-6f);
        assertEquals(99f, MagicEffects.magnitudeOf(live, 14), 1e-6f);
        assertEquals(0f, MagicEffects.magnitudeOf(List.of(), MagicRules.EFFECT_TELEKINESIS), 1e-6f);

        // Instance-store shape (MagicEffects.java:55) agrees with the
        // one-shot static helper (MagicEffects.java:86).
        MagicEffects store = new MagicEffects();
        store.rebuildFrom(live);
        assertEquals(15.5f, store.magnitudeOf(MagicRules.EFFECT_TELEKINESIS), 1e-6f);

        // Aggregate feeds the pure helper directly: 192 + 15.5 * 22.
        float magnitude = MagicEffects.magnitudeOf(live, MagicRules.EFFECT_TELEKINESIS);
        assertEquals(533f, DoorSwing.telekinesisMaxDistance(192f, magnitude), 1e-6f);
    }

    @Test
    void singleTelekinesisInstanceAggregatesToItsRolledMagnitude() {
        List<EffectInstance> live = List.of(
                live(MagicRules.EFFECT_TELEKINESIS, 1f, "telekinesis spell"));
        assertEquals(1f, MagicEffects.magnitudeOf(live, MagicRules.EFFECT_TELEKINESIS), 1e-6f);
        assertEquals(214f, DoorSwing.telekinesisMaxDistance(192f,
                MagicEffects.magnitudeOf(live, MagicRules.EFFECT_TELEKINESIS)), 1e-6f);
    }
}
