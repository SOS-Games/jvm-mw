package io.github.jvmmw.render;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;

import io.github.jvmmw.esm.CellRef;
import io.github.jvmmw.esm.EsmFile;
import io.github.jvmmw.esm.EsmObject;
import io.github.jvmmw.esm.LandRecord;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.nio.IntBuffer;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Batch BJ W1 (lever 3 phase 2): the CellSceneBuilder seams BI named
 * unbounded, now budgeted behind the same {@code jvmmw.debug.hitchSmooth}
 * gate — finishPrepBudget stage 2, the begin() water attach, the
 * attachLiveCollision Long.MAX_VALUE fill, and the step-level flushes.
 * Gate-aware rows: assertions branch on the gate parsed from the same
 * system property the builder reads, so the file passes with the gate
 * absent (legacy single-pass identity) or on. No fps claims: budgets
 * here are admission decisions over existing cursors only.
 *
 * <p>Headless scope: interior loads plus one landless exterior (flat
 * land) under a stub GL. Mesh/template loads on the ref-placement path
 * stay GL-manual; the flush-admission denial window itself is covered
 * by {@link HitchBudgetRulesTest} admitUnit rows (the step-level send
 * sites add no new decision).
 */
class HitchSmoothSeamsTest {

    private static final boolean GATE_ON = HitchBudgetRules.parseGate(
        System.getProperty("jvmmw.debug.hitchSmooth"));

    private static Field field(Object o, String name) throws Exception {
        Field f = o.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    private static EsmFile.LoadedCell interior() {
        EsmFile.LoadedCell c = new EsmFile.LoadedCell();
        c.name = "bjw1-crypt";
        c.interior = true;
        return c;
    }

    private static boolean stepToDone(CellSceneBuilder b, long budgetNs, int maxCalls) {
        for (int i = 0; i < maxCalls; i++) {
            if (b.step(budgetNs)) {
                return true;
            }
        }
        return false;
    }

    @Test
    void interiorCompletesAtMaxBudgetGateIdentity() throws Exception {
        CellSceneBuilder b = new CellSceneBuilder();
        b.begin(interior());
        assertTrue(stepToDone(b, Long.MAX_VALUE, 20));
        assertTrue(b.bulletLive());
        assertTrue(b.lighting.lights.isEmpty());
        // Gate off keeps the legacy one-pass stage 2 (terminal 3);
        // gate on cascades substages 2-5 (terminal 6) in the same call.
        assertEquals(GATE_ON ? 6 : 3, field(b, "prepStage").getInt(b));
        b.dispose();
    }

    @Test
    void interiorCompletesAtTinyBudget() {
        CellSceneBuilder b = new CellSceneBuilder();
        b.begin(interior());
        assertTrue(stepToDone(b, 1L, 20_000));
        assertTrue(b.bulletLive());
        b.dispose();
    }

    /** Prep stage 2 lights: deferred slices finish each pending light once. */
    @Test
    void prepStage2LightsResumeExactlyOnce() throws Exception {
        final int count = 2000;
        CellSceneBuilder b = new CellSceneBuilder();
        b.begin(interior());
        Class<?> pl = Class.forName("io.github.jvmmw.render.CellSceneBuilder$PendingLight");
        Constructor<?> ctor = pl.getDeclaredConstructor(SceneNode.class, EsmObject.class, CellRef.class);
        ctor.setAccessible(true);
        @SuppressWarnings("unchecked")
        List<Object> pending = (List<Object>) field(b, "pendingLights").get(b);
        EsmObject obj = new EsmObject();
        obj.lightRadius = 128;
        for (int i = 0; i < count; i++) {
            SceneNode node = new SceneNode();
            node.world.setTranslation(i, 0, 0);
            pending.add(ctor.newInstance(node, obj, null));
        }
        int maxDelta = 0;
        int prev = 0;
        boolean sawIntermediate = false;
        boolean done = false;
        for (int i = 0; i < 30_000 && !done; i++) {
            done = b.step(1L);
            int now = b.lighting.lights.size();
            maxDelta = Math.max(maxDelta, now - prev);
            sawIntermediate |= now > 0 && now < count;
            prev = now;
        }
        assertTrue(done);
        assertEquals(count, b.lighting.lights.size());
        // The async recast bake submits exactly once across deferrals.
        assertEquals(1, ((AtomicInteger) field(b, "bakeGen").get(b)).get());
        if (GATE_ON) {
            assertTrue(sawIntermediate && maxDelta < count,
                "gate-on lights must spread over slices: maxDelta=" + maxDelta);
        } else {
            assertEquals(count, maxDelta);
        }
        b.dispose();
    }

    /** attachLiveCollision fill: MAX_VALUE one-shot off, ADOPT-capped resumable on. */
    @Test
    void attachCollisionCapMatchesGate() throws Exception {
        CellSceneBuilder b = new CellSceneBuilder();
        b.deferBullet = true;
        b.begin(interior());
        assertTrue(stepToDone(b, Long.MAX_VALUE, 20));
        assertFalse(b.bulletLive());
        @SuppressWarnings("unchecked")
        List<CollisionMesh.Pending> pending =
            (List<CollisionMesh.Pending>) field(b, "pendingCol").get(b);
        SceneNode shared = new SceneNode();
        final int total = 300_000;
        for (int i = 0; i < total; i++) {
            pending.add(new CollisionMesh.Pending(null, shared));
        }
        field(b, "colObj").setInt(b, 0);
        b.attachLiveCollision();
        int calls = 1;
        int colObjAfterFirst = field(b, "colObj").getInt(b);
        boolean liveAfterFirst = b.bulletLive();
        while (!b.bulletLive() && calls < 10_000) {
            b.attachLiveCollision();
            calls++;
        }
        assertTrue(b.bulletLive());
        if (GATE_ON) {
            assertFalse(liveAfterFirst);
            assertTrue(colObjAfterFirst > 0 && colObjAfterFirst < total,
                "first capped call must stop mid-fill: colObj=" + colObjAfterFirst);
            assertTrue(calls > 1);
        } else {
            assertTrue(liveAfterFirst);
            assertEquals(1, calls);
        }
        b.dispose();
    }

    /** Water attach: in begin() off, deferred to the gpu=0 head on. */
    @Test
    void waterAttachMatchesGate() {
        GL20 prevGl = Gdx.gl;
        GL20 prevGl20 = Gdx.gl20;
        GL30 prevGl30 = Gdx.gl30;
        com.badlogic.gdx.Application prevApp = Gdx.app;
        installStubGl();
        try {
            CellSceneBuilder b = new CellSceneBuilder();
            EsmFile.LoadedCell cell = new EsmFile.LoadedCell();
            cell.name = "bjw1-field";
            cell.gridX = 0;
            cell.gridY = 0;
            cell.land = LandRecord.flat(0, 0);
            b.begin(cell);
            int afterBegin = waterChildren(b);
            b.step(1L);
            int afterFirstStep = waterChildren(b);
            boolean done = stepToDone(b, Long.MAX_VALUE, 50);
            assertTrue(done);
            assertEquals(1, waterChildren(b));
            if (GATE_ON) {
                assertEquals(0, afterBegin);
                assertEquals(1, afterFirstStep);
            } else {
                assertEquals(1, afterBegin);
            }
            b.dispose();
        } finally {
            Gdx.gl = prevGl;
            Gdx.gl20 = prevGl20;
            Gdx.gl30 = prevGl30;
            Gdx.app = prevApp;
        }
    }

    private static int waterChildren(CellSceneBuilder b) {
        int n = 0;
        for (SceneNode child : b.end().children) {
            if ("water".equals(child.name)) {
                n++;
            }
        }
        return n;
    }

    /** No-op GL/app stand-ins: buffer gens hand out ids, everything else defaults. */
    private static void installStubGl() {
        InvocationHandler h = (proxy, method, args) -> {
            if (method.getName().startsWith("glGen") && args != null) {
                for (Object a : args) {
                    if (a instanceof IntBuffer buf) {
                        while (buf.hasRemaining()) {
                            buf.put(buf.position(), buf.position() + 1);
                            buf.position(buf.position() + 1);
                        }
                        buf.rewind();
                    }
                }
                return null;
            }
            Class<?> r = method.getReturnType();
            if (r == boolean.class) return false;
            if (r == int.class) return method.getName().startsWith("glCreate") ? 1 : 0;
            if (r == long.class) return 0L;
            if (r == float.class) return 0f;
            if (r == double.class) return 0d;
            if (r == short.class) return (short) 0;
            if (r == byte.class) return (byte) 0;
            if (r == char.class) return (char) 0;
            return null;
        };
        ClassLoader cl = HitchSmoothSeamsTest.class.getClassLoader();
        Gdx.gl = (GL20) Proxy.newProxyInstance(cl, new Class<?>[] {GL20.class}, h);
        Gdx.gl20 = Gdx.gl;
        Gdx.gl30 = (GL30) Proxy.newProxyInstance(cl, new Class<?>[] {GL30.class}, h);
        Gdx.app = (com.badlogic.gdx.Application) Proxy.newProxyInstance(cl,
            new Class<?>[] {com.badlogic.gdx.Application.class}, h);
    }
}
