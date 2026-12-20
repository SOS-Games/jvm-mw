package io.github.jvmmw.render;

import io.github.jvmmw.actor.LockTrapGate;
import io.github.jvmmw.esm.CellRef;
import io.github.jvmmw.esm.EsmEffect;
import io.github.jvmmw.esm.EsmMagicEffect;
import io.github.jvmmw.esm.EsmSpell;
import io.github.jvmmw.esm.MagicRules;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Slice B (batch-next8) — trap bolt origin: a range-2 trap spell must spawn
 * at the trap source and fly at the player, not leave the player's eye.
 *
 * <p>Upstream anchors @ f4bec41:
 * // OpenMW apps/openmw/mwworld/actiontrap.cpp:10-35 @ f4bec41 — casts from
 * the trap source (trap-on-actor :28-33), clears the trap after the cast
 * (:34).
 * // OpenMW apps/openmw/mwmechanics/spellcasting.cpp:127-141 @ f4bec41 —
 * bolt direction is (targetPos+offset)-casterPos (:136-138); the half-extent
 * offset applies only to actor targets (:131-132).
 * // OpenMW apps/openmw/mwmechanics/spellcasting.cpp:394-441 @ f4bec41 —
 * a non-actor caster skips the success roll and payment (:394) and launches
 * the bolt (:441).
 * // OpenMW apps/openmw/mwworld/projectilemanager.cpp:291-333 @ f4bec41 —
 * the bolt spawns at the caster (trap) position (:294); the half-extent
 * torso bump applies only when the caster is an actor (:295-300), never to
 * a trap source; a zero-length direction for a non-actor logs and aborts
 * (:329-333).
 *
 * <p>Parent-owned wiring (not exercised here): CellSceneBuilder.trapFireSink
 * becomes {@code BiConsumer<LockTrapGate.Decision, CellRef>} and the
 * TRAP_FIRE arm calls {@code accept(decision, ref)} before clearTrap;
 * JvmMwApp.wireLockGate's range-2 arm then spawns at
 * {@code (ref.pos[0], ref.pos[2], -ref.pos[1])} — no +64, no +48 forward
 * offset — aimed at {@code (eye.x, eye.y - EYE_HEIGHT + 64, eye.z)},
 * skipping the spawn when the direction length is {@code < 1e-6}, with
 * velocity {@code unitDir * boltSpeed} (the existing boltSpeed formula at
 * JvmMwApp.java:417-418 stays unchanged). The +64 chest point is the
 * inherited Java precedent (NpcMannequin.java:3380-3383); upstream aims at
 * feet + getHalfExtents(target).z (spellcasting.cpp:131-132), exact offset
 * deferred. Trap sound playback and the telekinesis branch stay deferred.
 *
 * <p>Honest mirror limitation (same as TrapCompletionTest.java:36-46):
 * CellSceneBuilder.applyLockGate is private and the app sink needs Gdx and
 * a loaded cell, so neither is exercised headlessly. The test-local mirrors
 * below pin the math the parent wiring must implement, over a real CellRef
 * with pos set directly, the real BulletWorld.EYE_HEIGHT, and the real
 * MagicRules bolt-speed formula.
 */
class TrapBoltOriginTest {

    /** Fake GL eye: feet at y = 196 - 96 = 100, chest aim at y = 100 + 64 = 164. */
    private static final float[] EYE_GL = {0f, 196f, 0f};

    // ---- Test-local mirrors of the parent wiring ----

    /** Parent range-2 origin: raw TES trap pos converted (x, z, -y), no offsets. */
    private static float[] glOrigin(CellRef ref) {
        return new float[]{ref.pos[0], ref.pos[2], -ref.pos[1]};
    }

    /** Parent aim point: player feet + (0,0,64) in TES, converted to GL. */
    private static float[] aimPointGl(float[] eyeGl, float eyeHeight) {
        return new float[]{eyeGl[0], eyeGl[1] - eyeHeight + 64f, eyeGl[2]};
    }

    /** Direction plus spawn verdict; skip when length < 1e-6 (upstream abort). */
    private record BoltAim(boolean spawn, float[] direction, float length) {
    }

    private static BoltAim unitDir(float[] origin, float[] aim) {
        float dx = aim[0] - origin[0];
        float dy = aim[1] - origin[1];
        float dz = aim[2] - origin[2];
        float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1e-6f) {
            return new BoltAim(false, new float[]{0f, 0f, 0f}, len);
        }
        return new BoltAim(true, new float[]{dx / len, dy / len, dz / len}, len);
    }

    /** Today's production spawn point (eye + lookDir*48), kept only as the negative contrast. */
    private static float[] legacyEyeBoltOrigin(float[] eyeGl, float[] lookDir) {
        return new float[]{eyeGl[0] + lookDir[0] * 48f,
            eyeGl[1] + lookDir[1] * 48f, eyeGl[2] + lookDir[2] * 48f};
    }

    private static CellRef trapRef(float tesX, float tesY, float tesZ) {
        CellRef ref = new CellRef();
        ref.pos[0] = tesX;
        ref.pos[1] = tesY;
        ref.pos[2] = tesZ;
        ref.trap = "firebite";
        return ref;
    }

    private static void assertVecEquals(float[] expected, float[] actual) {
        assertEquals(3, actual.length);
        for (int i = 0; i < 3; i++) {
            assertEquals(expected[i], actual[i], 1e-4f, "component " + i);
        }
    }

    private static boolean nearlyEqual(float[] a, float[] b) {
        for (int i = 0; i < 3; i++) {
            if (Math.abs(a[i] - b[i]) > 1e-4f) {
                return false;
            }
        }
        return true;
    }

    // ---- Hand-computed geometry over a real CellRef ----

    @Test
    void axisAlignedTrapEastOfEyeSpawnsDueWestAtTrapGlOrigin() {
        // Trap due east of the player and below the eye: TES (164, 0, 164)
        // converts to GL (164, 164, 0); the aim point is (0, 164, 0), so the
        // bolt flies due west. Origin GL y stays 164: no +64 torso bump for a
        // non-actor caster (projectilemanager.cpp:294-300 @ f4bec41).
        CellRef ref = trapRef(164f, 0f, 164f);
        float[] origin = glOrigin(ref);
        assertVecEquals(new float[]{164f, 164f, 0f}, origin);
        assertEquals(164f, origin[1], 1e-4f);

        float[] aim = aimPointGl(EYE_GL, BulletWorld.EYE_HEIGHT);
        assertVecEquals(new float[]{0f, 164f, 0f}, aim);

        // The origin is the trap position, never today's eye + lookDir*48.
        float[] legacy = legacyEyeBoltOrigin(EYE_GL, new float[]{0f, 0f, -1f});
        assertVecEquals(new float[]{0f, 196f, -48f}, legacy);
        assertFalse(nearlyEqual(origin, legacy));

        BoltAim bolt = unitDir(origin, aim);
        assertTrue(bolt.spawn());
        assertEquals(164f, bolt.length(), 1e-4f);
        assertVecEquals(new float[]{-1f, 0f, 0f}, bolt.direction());
        assertTrue(bolt.direction()[0] < 0f, "bolt must point from trap toward player");
    }

    @Test
    void diagonalTrapSpawnsTowardPlayerChestWithTesToGlConversion() {
        // TES (30, 120, 204) converts to GL (30, 204, -120): GL z = -TES y
        // pins the conversion sign (JvmMwApp.java:2119 precedent). Aim minus
        // origin is (-30, -40, 120), length 130, so the unit direction is
        // (-3/13, -4/13, 12/13) toward the player chest.
        CellRef ref = trapRef(30f, 120f, 204f);
        float[] origin = glOrigin(ref);
        assertVecEquals(new float[]{30f, 204f, -120f}, origin);
        assertEquals(-120f, origin[2], 1e-4f);

        float[] aim = aimPointGl(EYE_GL, BulletWorld.EYE_HEIGHT);
        assertVecEquals(new float[]{0f, 164f, 0f}, aim);
        assertFalse(nearlyEqual(origin, legacyEyeBoltOrigin(EYE_GL, new float[]{1f, 0f, 0f})));

        BoltAim bolt = unitDir(origin, aim);
        assertTrue(bolt.spawn());
        assertEquals(130f, bolt.length(), 1e-4f);
        assertEquals(-3f / 13f, bolt.direction()[0], 1e-6f);
        assertEquals(-4f / 13f, bolt.direction()[1], 1e-6f);
        assertEquals(12f / 13f, bolt.direction()[2], 1e-6f);
        assertTrue(bolt.direction()[0] < 0f);
        assertTrue(bolt.direction()[1] < 0f, "chest aim is below the trap");
        assertTrue(bolt.direction()[2] > 0f);
        float[] d = bolt.direction();
        assertEquals(1f, (float) Math.sqrt(d[0] * d[0] + d[1] * d[1] + d[2] * d[2]), 1e-5f);
    }

    @Test
    void zeroLengthAimEqualsOriginSkipsSpawn() {
        // Trap GL origin (0, 164, 0) equals the aim point: upstream logs
        // "direction to target is empty" and aborts the launch for a
        // non-actor caster (projectilemanager.cpp:329-333 @ f4bec41).
        CellRef ref = trapRef(0f, 0f, 164f);
        float[] origin = glOrigin(ref);
        float[] aim = aimPointGl(EYE_GL, BulletWorld.EYE_HEIGHT);
        assertVecEquals(aim, origin);

        BoltAim bolt = unitDir(origin, aim);
        assertFalse(bolt.spawn());
        assertEquals(0f, bolt.length(), 1e-6f);
        assertVecEquals(new float[]{0f, 0f, 0f}, bolt.direction());
    }

    @Test
    void subThresholdDirectionSkipsAndAboveThresholdSpawns() {
        // The parent skip gate is length < 1e-6. A 5e-7 gap still aborts;
        // a 1e-3 gap spawns due west. Both sit safely off the boundary.
        float[] aim = aimPointGl(EYE_GL, BulletWorld.EYE_HEIGHT);

        BoltAim tiny = unitDir(glOrigin(trapRef(5e-7f, 0f, 164f)), aim);
        assertFalse(tiny.spawn());
        assertTrue(tiny.length() < 1e-6f);

        BoltAim small = unitDir(glOrigin(trapRef(0.001f, 0f, 164f)), aim);
        assertTrue(small.spawn());
        assertVecEquals(new float[]{-1f, 0f, 0f}, small.direction());
    }

    // ---- Velocity: real boltSpeed formula over real spell fixtures ----

    @Test
    void velocityScalesUnitDirByRealBoltSpeedFormula() {
        // Parent keeps the existing formula (JvmMwApp.java:417-418):
        // boltSpeed(TARGET_SPELL_MAX_SPEED, averageMgefSpeed(...)). One
        // range-2 line at effect 0 with mgef speed 2 gives average 2 and
        // speed 1000 * 2 = 2000; the axis case velocity is (-2000, 0, 0).
        EsmSpell spell = new EsmSpell();
        spell.id = "firebite";
        spell.effects.add(new EsmEffect(0, -1, -1, 2, 0, 0, 1, 1));
        EsmMagicEffect mgef = new EsmMagicEffect();
        mgef.speed = 2f;
        EsmMagicEffect[] mgefs = {mgef};

        double average = MagicRules.averageMgefSpeed(spell.effects, mgefs);
        assertEquals(2.0, average, 1e-9);
        double speed = MagicRules.boltSpeed(MagicRules.TARGET_SPELL_MAX_SPEED, average);
        assertEquals(2000.0, speed, 1e-9);

        float[] origin = glOrigin(trapRef(164f, 0f, 164f));
        float[] aim = aimPointGl(EYE_GL, BulletWorld.EYE_HEIGHT);
        BoltAim bolt = unitDir(origin, aim);
        assertTrue(bolt.spawn());
        float[] velocity = {bolt.direction()[0] * (float) speed,
            bolt.direction()[1] * (float) speed, bolt.direction()[2] * (float) speed};
        assertVecEquals(new float[]{-2000f, 0f, 0f}, velocity);
    }

    // ---- Sink mirror: BiConsumer captures the ref before the trap clears ----

    @Test
    void sinkMirrorCapturesOriginBeforeClearTrapWithRealGate() {
        // Real gate first (LockTrapGate.decide), then the test-local
        // BiConsumer<Decision, CellRef> mirror of the parent-wired sink:
        // accept(decision, ref) while the ref still carries its trap, then
        // clearTrap (actiontrap.cpp:26-34 @ f4bec41 cast-then-clear order).
        CellRef ref = trapRef(164f, 0f, 164f);
        LockTrapGate.Decision decision = LockTrapGate.decide(ref.locked, false,
            !ref.trap.isEmpty(), ref.trap, "LockedDoor");
        assertEquals(LockTrapGate.Outcome.TRAP_FIRE, decision.outcome());

        List<String> spellAtSink = new ArrayList<>();
        List<String> trapAtSink = new ArrayList<>();
        List<float[]> originAtSink = new ArrayList<>();
        BiConsumer<LockTrapGate.Decision, CellRef> trapFireSink = (d, r) -> {
            spellAtSink.add(d.trapSpellId());
            trapAtSink.add(r.trap);
            originAtSink.add(glOrigin(r));
        };
        if (decision.outcome() == LockTrapGate.Outcome.TRAP_FIRE) {
            trapFireSink.accept(decision, ref);
            LockTrapGate.clearTrap(ref);
        }

        assertEquals(List.of("firebite"), spellAtSink);
        assertEquals(List.of("firebite"), trapAtSink);
        assertEquals(1, originAtSink.size());
        assertVecEquals(new float[]{164f, 164f, 0f}, originAtSink.get(0));
        assertEquals("", ref.trap);
    }

    // ---- Decision shape stays unextended (TrapCompletionTest pins stay green) ----

    @Test
    void decisionShapeUnchangedSoTrapOriginNeedsNoDecisionField() {
        // Slice B passes the ref through the sink instead of extending
        // Decision: components stay [outcome, message, sound, trapSpellId]
        // and no LockTrapGate method takes a float/double (position) input,
        // so the TrapCompletionTest.java:272-290 reflection pins hold.
        List<String> components = new ArrayList<>();
        for (var component : LockTrapGate.Decision.class.getRecordComponents()) {
            components.add(component.getName());
        }
        assertEquals(List.of("outcome", "message", "sound", "trapSpellId"), components);
        for (Method m : LockTrapGate.class.getDeclaredMethods()) {
            for (Class<?> param : m.getParameterTypes()) {
                assertTrue(param != float.class && param != double.class,
                    "unexpected position-like parameter on " + m.getName());
            }
        }
    }
}
