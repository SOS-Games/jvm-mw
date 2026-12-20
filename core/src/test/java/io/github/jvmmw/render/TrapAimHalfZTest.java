package io.github.jvmmw.render;

import io.github.jvmmw.JvmMwApp;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Batch next11 slice 2 — trap bolt aim offset: the in-range aim vertical
 * becomes the formula {@code BulletWorld.HEIGHT * 0.5f} (numerically the
 * literal {@code 64f} today), and beyond range no bolt spawns at all.
 *
 * <p>Upstream anchors @ f4bec41:
 * // OpenMW apps/openmw/mwworld/actiontrap.cpp:20-34 @ f4bec41 — beyond
 * activation range the cast is caster == target == trap source (:24-26);
 * in range it is caster trap source, target the activating actor (:30-32);
 * the trap clears after the cast (:34).
 * // OpenMW apps/openmw/mwmechanics/spellcasting.cpp:127-141 @ f4bec41 —
 * fallback direction starts (0,1,0) (:129); the half-extent z offset
 * applies only to actor targets (:131-132); the fallback is
 * (targetPos+offset)-casterPos (:137-138) and launches the bolt (:140).
 * // OpenMW apps/openmw/mwmechanics/spellcasting.cpp:436-441 @ f4bec41 —
 * self inflict on the caster, touch inflict on the target, then the bolt
 * launch (:441). For the beyond-range trap cast caster == target, so the
 * fallback direction is exactly zero.
 * // OpenMW apps/openmw/mwworld/projectilemanager.cpp:294-300 @ f4bec41 —
 * the bolt spawns at the caster (trap) position; the half-extent torso
 * bump applies only to actor casters (:295-300).
 * // OpenMW apps/openmw/mwworld/projectilemanager.cpp:310-311,329-333
 * @ f4bec41 — a non-actor orients along the fallback direction (:310-311);
 * a zero-length fallback for a non-actor logs "direction to target is
 * empty" and returns before any bolt or launch sound (:329-333).
 * // OpenMW apps/openmw/mwworld/projectilemanager.cpp:479-481 @ f4bec41 —
 * velocity is the normalized orient direction times the bolt speed.
 *
 * <p>Beyond-range verdict (slice 2): do NOT spawn a bolt. Caster == target
 * == trap source gives a zero fallback, so upstream aborts at
 * projectilemanager.cpp:329-333; Java's log-only beyond-range self arm
 * (JvmMwApp trapSelfFireSink) is therefore bolt-parity. The zero-direction
 * cases below pin that abort.
 *
 * <p>Parent wiring under test (post-edit API, compile failure until it
 * lands is expected): {@code JvmMwApp.trapAimPointGl(float eyeX, float
 * eyeY, float eyeZ, float eyeHeight, float playerHalfZ)} returns
 * {@code float[]{eyeX, eyeY - eyeHeight + playerHalfZ, eyeZ}}; the range-2
 * sink arm passes {@code BulletWorld.HEIGHT * 0.5f} as {@code playerHalfZ}
 * (replacing the literal {@code 64f}) and otherwise keeps the raw trap-feet
 * origin, the {@code < 1e-6} spawn guard, and the velocity formula. No
 * sink-signature change; {@code LockTrapGate.Decision} stays untouched.
 *
 * <p>Seam justification (mirror allowed here, same limitation as
 * TrapBoltOriginTest.java:53-58): the sink needs Gdx plus a loaded cell,
 * so it is not headless-exercisable. The aim point is pinned on the real
 * extracted helper above; the direction / no-spawn / velocity verdicts use
 * the test-local mirrors below, parameterized by {@code halfZ}, over a real
 * {@code CellRef}, the real {@code BulletWorld.EYE_HEIGHT} /
 * {@code BulletWorld.HEIGHT}, and the real {@code MagicRules} bolt speed.
 *
 * <p>Stated limitations (deferred halves): per-race upstream {@code halfZ}
 * magnitude (collision-box {@code mExtents.z} from shape data) is not
 * established — this slice is formula parity only, and the Java capsule
 * stays fixed {@code HEIGHT=128} for all races (BulletWorld.java:53).
 * Beyond-range self/touch inflict and area splash around the trap position
 * (spellcasting.cpp:96-123,436-439 @ f4bec41) stay deferred: no
 * explode-at-position helper exists in CellSceneBuilder today, so the
 * log-only arm keeps its documented-divergence comment. Eye-vs-feet
 * horizontal parity under camera offsets is assumed, not body-verified.
 */
class TrapAimHalfZTest {

    /** Fake GL eye: feet at y = 196 - 96 = 100 (real BulletWorld.EYE_HEIGHT). */
    private static final float[] EYE_GL = {0f, 196f, 0f};

    // ---- Test-local mirrors of the parent wiring (halfZ-parameterized) ----

    /** Parent range-2 origin: raw TES trap pos converted (x, z, -y), no offsets. */
    private static float[] glOrigin(CellRef ref) {
        return new float[]{ref.pos[0], ref.pos[2], -ref.pos[1]};
    }

    /** Parent aim point mirror: player feet + (0,0,halfZ) in TES, converted to GL. */
    private static float[] aimPointGl(float[] eyeGl, float eyeHeight, float halfZ) {
        return new float[]{eyeGl[0], eyeGl[1] - eyeHeight + halfZ, eyeGl[2]};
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

    private static CellRef trapRef(float tesX, float tesY, float tesZ) {
        CellRef ref = new CellRef();
        ref.pos[0] = tesX;
        ref.pos[1] = tesY;
        ref.pos[2] = tesZ;
        ref.trap = "firebite";
        return ref;
    }

    private static void assertVecEquals(float[] expected, float[] actual) {
        assertVecEquals(expected, actual, 1e-4f);
    }

    private static void assertVecEquals(float[] expected, float[] actual, float tol) {
        assertEquals(3, actual.length);
        for (int i = 0; i < 3; i++) {
            assertEquals(expected[i], actual[i], tol, "component " + i);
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

    // ---- Real extracted helper: JvmMwApp.trapAimPointGl (post-edit API) ----

    @Test
    void capsuleHalfHeightFormulaEqualsLegacy64Today() {
        // The slice-2 formula change is numerically identical today:
        // BulletWorld.HEIGHT (BulletWorld.java:53, 128) * 0.5f == 64f, the
        // literal the sink arm used at eye.y - EYE_HEIGHT + 64f.
        assertEquals(128f, BulletWorld.HEIGHT, 1e-6f);
        assertEquals(64f, BulletWorld.HEIGHT * 0.5f, 1e-6f);
        assertEquals(96f, BulletWorld.EYE_HEIGHT, 1e-6f);
    }

    @Test
    void helperAimAt64MatchesLegacyChestPoint() {
        // Real helper at halfZ=64 over a non-axis eye: feet (10, 100, 20),
        // aim (10, 164, 20) — x/z pass through, y is feet + 64. The formula
        // halfZ (HEIGHT * 0.5f) must give the identical point today.
        float[] aim = JvmMwApp.trapAimPointGl(10f, 196f, 20f, BulletWorld.EYE_HEIGHT, 64f);
        assertVecEquals(new float[]{10f, 164f, 20f}, aim);

        float[] formulaAim = JvmMwApp.trapAimPointGl(10f, 196f, 20f,
            BulletWorld.EYE_HEIGHT, BulletWorld.HEIGHT * 0.5f);
        assertVecEquals(aim, formulaAim);
    }

    @Test
    void helperAimAt70RaisesAimPointBySix() {
        // Tall-race stand-in: halfZ=70 lifts the aim point exactly 6 above
        // the halfZ=64 point and leaves x/z untouched — the halfZ term is a
        // pure vertical offset (spellcasting.cpp:131-132 @ f4bec41).
        float[] aim64 = JvmMwApp.trapAimPointGl(10f, 196f, 20f, BulletWorld.EYE_HEIGHT, 64f);
        float[] aim70 = JvmMwApp.trapAimPointGl(10f, 196f, 20f, BulletWorld.EYE_HEIGHT, 70f);
        assertVecEquals(new float[]{10f, 170f, 20f}, aim70);
        assertEquals(6f, aim70[1] - aim64[1], 1e-6f);
        assertEquals(aim64[0], aim70[0], 1e-6f);
        assertEquals(aim64[2], aim70[2], 1e-6f);
    }

    @Test
    void helperAimFeedsHandComputedHalfZ70Diagonal() {
        // Diagonal fixture TES (30, 120, 204) -> GL origin (30, 204, -120).
        // Real helper at halfZ=70: aim (0, 170, 0); delta (-30, -34, 120),
        // length^2 = 900 + 1156 + 14400 = 16456 (spellcasting.cpp:137-138
        // @ f4bec41 direction shape, halfZ term from :131-132).
        float[] origin = glOrigin(trapRef(30f, 120f, 204f));
        assertVecEquals(new float[]{30f, 204f, -120f}, origin);

        float[] aim = JvmMwApp.trapAimPointGl(EYE_GL[0], EYE_GL[1], EYE_GL[2],
            BulletWorld.EYE_HEIGHT, 70f);
        assertVecEquals(new float[]{0f, 170f, 0f}, aim);

        BoltAim bolt = unitDir(origin, aim);
        assertTrue(bolt.spawn());
        double len = Math.sqrt(16456.0);
        assertEquals((float) len, bolt.length(), 1e-3f);
        assertEquals((float) (-30.0 / len), bolt.direction()[0], 1e-5f);
        assertEquals((float) (-34.0 / len), bolt.direction()[1], 1e-5f);
        assertEquals((float) (120.0 / len), bolt.direction()[2], 1e-5f);
    }

    // ---- Mirror directions: halfZ=64 reproduces today, halfZ=70 differs ----

    @Test
    void mirrorHalfZ64ReproducesTodaysDiagonalDirection() {
        // halfZ=64 is today's literal: aim (0, 164, 0); delta (-30, -40,
        // 120), length 130, unit (-3/13, -4/13, 12/13) — the same hand
        // computation as TrapBoltOriginTest's diagonal case.
        CellRef ref = trapRef(30f, 120f, 204f);
        float[] origin = glOrigin(ref);
        assertVecEquals(new float[]{30f, 204f, -120f}, origin);

        float[] aim = aimPointGl(EYE_GL, BulletWorld.EYE_HEIGHT, 64f);
        assertVecEquals(new float[]{0f, 164f, 0f}, aim);

        BoltAim bolt = unitDir(origin, aim);
        assertTrue(bolt.spawn());
        assertEquals(130f, bolt.length(), 1e-4f);
        assertEquals(-3f / 13f, bolt.direction()[0], 1e-6f);
        assertEquals(-4f / 13f, bolt.direction()[1], 1e-6f);
        assertEquals(12f / 13f, bolt.direction()[2], 1e-6f);
    }

    @Test
    void mirrorHalfZ70PinsDifferentDiagonalDirection() {
        // halfZ=70 (tall-race stand-in): aim (0, 170, 0); delta (-30, -34,
        // 120), length^2 = 16456. The direction differs from the halfZ=64
        // direction — a higher aim point tilts the bolt flatter toward the
        // player, so y-component magnitude shrinks and z grows.
        float[] origin = glOrigin(trapRef(30f, 120f, 204f));

        float[] aim64 = aimPointGl(EYE_GL, BulletWorld.EYE_HEIGHT, 64f);
        float[] aim70 = aimPointGl(EYE_GL, BulletWorld.EYE_HEIGHT, 70f);
        assertVecEquals(new float[]{0f, 170f, 0f}, aim70);

        BoltAim bolt64 = unitDir(origin, aim64);
        BoltAim bolt70 = unitDir(origin, aim70);
        assertTrue(bolt70.spawn());
        double len = Math.sqrt(16456.0);
        assertEquals((float) len, bolt70.length(), 1e-3f);
        assertEquals((float) (-30.0 / len), bolt70.direction()[0], 1e-5f);
        assertEquals((float) (-34.0 / len), bolt70.direction()[1], 1e-5f);
        assertEquals((float) (120.0 / len), bolt70.direction()[2], 1e-5f);
        assertFalse(nearlyEqual(bolt64.direction(), bolt70.direction()),
            "halfZ=70 must pin a different direction than halfZ=64");
        assertTrue(Math.abs(bolt70.direction()[1]) < Math.abs(bolt64.direction()[1]));
        assertTrue(bolt70.direction()[2] > bolt64.direction()[2]);
    }

    // ---- Beyond-range / zero-direction verdict: no bolt spawns ----

    @Test
    void zeroDirectionSkipsSpawnAtBothHalfZ() {
        // Origin == aim at each halfZ: upstream logs "direction to target
        // is empty" and aborts for a non-actor caster
        // (projectilemanager.cpp:329-333 @ f4bec41). This is also the
        // beyond-range shape: caster == target == trap source
        // (actiontrap.cpp:24 @ f4bec41) makes the fallback direction
        // exactly zero (spellcasting.cpp:137-138 @ f4bec41), so beyond
        // range no bolt spawns and Java's log-only self arm is bolt-parity.
        // halfZ=64: TES (0, 0, 164) -> GL origin (0, 164, 0) == aim64.
        float[] aim64 = aimPointGl(EYE_GL, BulletWorld.EYE_HEIGHT, 64f);
        float[] origin64 = glOrigin(trapRef(0f, 0f, 164f));
        assertVecEquals(aim64, origin64);
        BoltAim bolt64 = unitDir(origin64, aim64);
        assertFalse(bolt64.spawn());
        assertEquals(0f, bolt64.length(), 1e-6f);
        assertVecEquals(new float[]{0f, 0f, 0f}, bolt64.direction());

        // halfZ=70: TES (0, 0, 170) -> GL origin (0, 170, 0) == aim70, with
        // the aim taken from the real helper this time.
        float[] aim70 = JvmMwApp.trapAimPointGl(EYE_GL[0], EYE_GL[1], EYE_GL[2],
            BulletWorld.EYE_HEIGHT, 70f);
        float[] origin70 = glOrigin(trapRef(0f, 0f, 170f));
        assertVecEquals(aim70, origin70);
        BoltAim bolt70 = unitDir(origin70, aim70);
        assertFalse(bolt70.spawn());
        assertEquals(0f, bolt70.length(), 1e-6f);
        assertVecEquals(new float[]{0f, 0f, 0f}, bolt70.direction());
    }

    // ---- Velocity: real boltSpeed formula over real spell fixtures ----

    @Test
    void velocityScalesHalfZ70DirectionByRealBoltSpeed() {
        // Parent keeps the existing formula: boltSpeed(TARGET_SPELL_MAX_SPEED,
        // averageMgefSpeed(...)). One range-2 line at effect 0 with mgef
        // speed 2 gives average 2 and speed 1000 * 2 = 2000; the halfZ=70
        // diagonal (-30, -34, 120)/sqrt(16456) scaled by 2000 is the bolt
        // velocity (projectilemanager.cpp:479-481 @ f4bec41 shape).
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

        float[] origin = glOrigin(trapRef(30f, 120f, 204f));
        float[] aim = aimPointGl(EYE_GL, BulletWorld.EYE_HEIGHT, 70f);
        BoltAim bolt = unitDir(origin, aim);
        assertTrue(bolt.spawn());
        double len = Math.sqrt(16456.0);
        float[] velocity = {bolt.direction()[0] * (float) speed,
            bolt.direction()[1] * (float) speed, bolt.direction()[2] * (float) speed};
        assertVecEquals(new float[]{(float) (-60000.0 / len), (float) (-68000.0 / len),
            (float) (240000.0 / len)}, velocity, 1e-3f);
        float vlen = (float) Math.sqrt(velocity[0] * velocity[0]
            + velocity[1] * velocity[1] + velocity[2] * velocity[2]);
        assertEquals(2000f, vlen, 1e-3f);
    }

    // ---- Decision shape stays unextended (slice 2 scope guard) ----

    @Test
    void decisionShapeUnchangedSoAimNeedsNoDecisionField() {
        // Slice 2 touches only the aim vertical in the sink: Decision
        // components stay [outcome, message, sound, trapSpellId] and no
        // LockTrapGate method takes a float/double (position) input, so
        // the TrapBoltOriginTest / TrapCompletionTest reflection pins hold
        // unedited on the production side.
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
