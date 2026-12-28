package io.github.jvmmw.render;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.math.Matrix4;

import io.github.jvmmw.resource.TexturePaths;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * W1 headless rows: the resumable chunked active flush
 * ({@code flushActiveMergeBudgeted}) emits and strips exactly like the
 * legacy single-shot {@code flushActiveMerge} when driven to
 * completion under a 1 ns budget, and the gate-off path stays the
 * legacy single shot. Gate-aware like {@link ChunkedFarFlushTest}:
 * run with {@code -Djvmmw.debug.hitchSmooth=1} for the chunked rows,
 * absent for gate-off identity. Templates are injected into the
 * {@link GpuCache} cache under a stub GL (MeshGpu construction is the
 * only GL touch); no fps claims.
 */
class ChunkedActiveFlushTest {

    private static final boolean GATE_ON = HitchBudgetRules.parseGate(
        System.getProperty("jvmmw.debug.hitchSmooth"));
    private static final int STRIDE = MeshGpu.STRIDE_FLOATS;
    private static final long TILE_A = 777L;
    private static final long TILE_B = 888L;

    // The stub GL installed by these tests must not leak into other
    // suites sharing the JVM (RainEmitter/grass gate on Gdx.gl null).
    private static GL20 prevGl;
    private static GL20 prevGl20;
    private static GL30 prevGl30;
    private static com.badlogic.gdx.Application prevApp;

    @BeforeAll
    static void captureGl() {
        prevGl = Gdx.gl;
        prevGl20 = Gdx.gl20;
        prevGl30 = Gdx.gl30;
        prevApp = Gdx.app;
    }

    @AfterAll
    static void restoreGl() {
        Gdx.gl = prevGl;
        Gdx.gl20 = prevGl20;
        Gdx.gl30 = prevGl30;
        Gdx.app = prevApp;
    }

    private static Field field(Object o, String name) throws Exception {
        Field f = o.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    private static float[] templateVerts(int verts) {
        float[] out = new float[verts * STRIDE];
        for (int v = 0; v < verts; v++) {
            int off = v * STRIDE;
            out[off] = v;
            out[off + 1] = v * 2f;
            out[off + 5] = 1f; // unit-Y normal
        }
        return out;
    }

    private static SceneNode templateOf(MeshGpu src) {
        SceneNode root = new SceneNode();
        root.meshes.add(new MeshInstance(src));
        return root;
    }

    @SuppressWarnings("unchecked")
    private static void injectTemplate(String meshPath, SceneNode template) throws Exception {
        Field f = GpuCache.class.getDeclaredField("meshTemplates");
        f.setAccessible(true);
        Map<String, SceneNode> cache = (Map<String, SceneNode>) f.get(null);
        cache.put(TexturePaths.normalizeMeshPath(meshPath), template);
    }

    private static Object activePending(String mesh, Matrix4 local, SceneNode inst,
            SceneNode tileNode, long tileKey, boolean hideCarrier) throws Exception {
        Class<?> rec = Class.forName("io.github.jvmmw.render.CellSceneBuilder$ActivePending");
        Constructor<?> ctor = rec.getDeclaredConstructor(String.class, Matrix4.class,
            SceneNode.class, SceneNode.class, long.class, boolean.class);
        ctor.setAccessible(true);
        return ctor.newInstance(mesh, local, inst, tileNode, tileKey, hideCarrier);
    }

    /** One staged carrier instance: a node holding a single dummy mesh. */
    private static SceneNode carrier() {
        SceneNode inst = new SceneNode();
        inst.meshes.add(new MeshInstance(
            new MeshGpu(templateVerts(3), new short[] {0, 1, 2})));
        return inst;
    }

    @SuppressWarnings("unchecked")
    private static void stagePending(CellSceneBuilder b, List<Object> pending) throws Exception {
        List<Object> staged =
            (List<Object>) field(b, "activePending").get(b);
        staged.addAll(pending);
    }

    private static List<MeshGpu> emitted(SceneNode tileNode) {
        List<MeshGpu> out = new ArrayList<>();
        for (MeshInstance inst : tileNode.meshes) {
            out.add(inst.mesh);
        }
        return out;
    }

    private static void assertSameEmission(List<MeshGpu> expected, List<MeshGpu> actual) {
        assertEquals(expected.size(), actual.size(), "emitted mesh count");
        for (int i = 0; i < expected.size(); i++) {
            assertArrayEquals(expected.get(i).verts, actual.get(i).verts, "verts of mesh " + i);
            assertArrayEquals(expected.get(i).indices, actual.get(i).indices,
                "indices of mesh " + i);
        }
    }

    private static boolean flushBudgeted(CellSceneBuilder b, long budgetNs) throws Exception {
        Method m = CellSceneBuilder.class.getDeclaredMethod(
            "flushActiveMergeBudgeted", long.class, long.class);
        m.setAccessible(true);
        return (Boolean) m.invoke(b, System.nanoTime(), budgetNs);
    }

    private static void flushLegacy(CellSceneBuilder b) throws Exception {
        Method m = CellSceneBuilder.class.getDeclaredMethod("flushActiveMerge");
        m.setAccessible(true);
        m.invoke(b);
    }

    private static int activeChunkCount(CellSceneBuilder b) throws Exception {
        return ((List<?>) field(b, "activeChunkMeshes").get(b)).size();
    }

    /** Placements alternating two templates on one tile; every 5th hides its carrier (ACTI-like). */
    private static List<Object> placements(String meshA, String meshB, int count,
            SceneNode tileNode, List<SceneNode> carriers, List<Boolean> hideFlags) throws Exception {
        List<Object> out = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            String mesh = i % 2 == 0 ? meshA : meshB;
            SceneNode inst = carrier();
            boolean hide = i % 5 == 4;
            carriers.add(inst);
            hideFlags.add(hide);
            out.add(activePending(mesh, new Matrix4().setToTranslation(i * 10f, i, 0),
                inst, tileNode, TILE_A, hide));
        }
        return out;
    }

    private static void assertCarrierDone(SceneNode inst, boolean hideCarrier) {
        if (hideCarrier) {
            assertFalse(inst.visible, "ACTI carrier hidden after merge");
            assertFalse(inst.meshes.isEmpty(), "ACTI carrier keeps meshes for picking");
        } else {
            assertTrue(inst.meshes.isEmpty(), "STAT carrier stripped after merge");
        }
    }

    @Test
    void chunkedActiveFlushMatchesLegacySingleShot() throws Exception {
        installStubGl();
        MeshGpu srcA = new MeshGpu(templateVerts(3), new short[] {0, 1, 2});
        srcA.baseTex = 11;
        MeshGpu srcB = new MeshGpu(templateVerts(4), new short[] {0, 1, 2, 0, 2, 3});
        srcB.baseTex = 22;
        injectTemplate("meshes/w1a.nif", templateOf(srcA));
        injectTemplate("meshes/w1b.nif", templateOf(srcB));
        final int count = 40;

        CellSceneBuilder legacy = new CellSceneBuilder();
        SceneNode legacyNode = new SceneNode();
        List<SceneNode> legacyCarriers = new ArrayList<>();
        List<Boolean> legacyHide = new ArrayList<>();
        stagePending(legacy,
            placements("meshes/w1a.nif", "meshes/w1b.nif", count, legacyNode, legacyCarriers, legacyHide));
        flushLegacy(legacy);
        assertTrue(((List<?>) field(legacy, "activePending").get(legacy)).isEmpty());
        List<Boolean> hideExpect = new ArrayList<>(legacyHide);

        CellSceneBuilder chunked = new CellSceneBuilder();
        SceneNode chunkedNode = new SceneNode();
        List<SceneNode> chunkedCarriers = new ArrayList<>();
        List<Boolean> chunkedHide = new ArrayList<>();
        stagePending(chunked,
            placements("meshes/w1a.nif", "meshes/w1b.nif", count, chunkedNode, chunkedCarriers, chunkedHide));
        assertEquals(hideExpect, chunkedHide);
        int calls = 0;
        boolean sawYieldState = false;
        boolean done = false;
        while (!done && calls < 10_000) {
            done = flushBudgeted(chunked, 1L);
            calls++;
            if (!done && !sawYieldState) {
                // Mid-flight: pending intact, no emit/strip yet,
                // resumable byTile+done+cursor retained.
                assertEquals(count,
                    ((List<?>) field(chunked, "activePending").get(chunked)).size());
                assertNotNull(field(chunked, "activeFlushByTile").get(chunked));
                int cursor = field(chunked, "activeFlushCursor").getInt(chunked);
                assertTrue(cursor >= 1 && cursor < count, "cursor=" + cursor);
                assertEquals(cursor,
                    ((List<?>) field(chunked, "activeFlushDone").get(chunked)).size());
                assertTrue(chunkedNode.meshes.isEmpty(), "no emit before flush completes");
                for (SceneNode inst : chunkedCarriers) {
                    assertFalse(inst.meshes.isEmpty(), "no strip before flush completes");
                    assertTrue(inst.visible, "no hide before flush completes");
                }
                sawYieldState = true;
            }
        }
        assertTrue(done);
        assertNull(field(chunked, "activeFlushByTile").get(chunked));
        assertNull(field(chunked, "activeFlushTileNodes").get(chunked));
        assertNull(field(chunked, "activeFlushDone").get(chunked));
        assertEquals(0, field(chunked, "activeFlushCursor").getInt(chunked));
        assertTrue(((List<?>) field(chunked, "activePending").get(chunked)).isEmpty());
        assertSameEmission(emitted(legacyNode), emitted(chunkedNode));
        assertEquals(activeChunkCount(legacy), activeChunkCount(chunked));
        for (int i = 0; i < count; i++) {
            assertCarrierDone(legacyCarriers.get(i), hideExpect.get(i));
            assertCarrierDone(chunkedCarriers.get(i), chunkedHide.get(i));
        }
        if (GATE_ON) {
            assertTrue(sawYieldState && calls > 1,
                "gate-on 1ns budget must yield between placements: calls=" + calls);
        } else {
            assertEquals(1, calls, "gate-off budgeted flush is the legacy single shot");
        }
    }

    @Test
    void chunkedActiveFlushMultiTileMatchesLegacy() throws Exception {
        installStubGl();
        MeshGpu src = new MeshGpu(templateVerts(3), new short[] {0, 1, 2});
        src.baseTex = 44;
        injectTemplate("meshes/w1multi.nif", templateOf(src));
        final int count = 24;

        CellSceneBuilder legacy = new CellSceneBuilder();
        SceneNode legacyA = new SceneNode();
        SceneNode legacyB = new SceneNode();
        List<Object> legacyPending = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            boolean a = i % 2 == 0;
            legacyPending.add(activePending("meshes/w1multi.nif",
                new Matrix4().setToTranslation(i * 10f, i, 0), carrier(),
                a ? legacyA : legacyB, a ? TILE_A : TILE_B, false));
        }
        stagePending(legacy, legacyPending);
        flushLegacy(legacy);

        CellSceneBuilder chunked = new CellSceneBuilder();
        SceneNode chunkedA = new SceneNode();
        SceneNode chunkedB = new SceneNode();
        List<Object> chunkedPending = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            boolean a = i % 2 == 0;
            chunkedPending.add(activePending("meshes/w1multi.nif",
                new Matrix4().setToTranslation(i * 10f, i, 0), carrier(),
                a ? chunkedA : chunkedB, a ? TILE_A : TILE_B, false));
        }
        stagePending(chunked, chunkedPending);
        int calls = 0;
        boolean sawYieldState = false;
        boolean done = false;
        while (!done && calls < 10_000) {
            done = flushBudgeted(chunked, 1L);
            calls++;
            if (!done && !sawYieldState) {
                assertTrue(chunkedA.meshes.isEmpty() && chunkedB.meshes.isEmpty(),
                    "no emit before flush completes");
                sawYieldState = true;
            }
        }
        assertTrue(done);
        assertSameEmission(emitted(legacyA), emitted(chunkedA));
        assertSameEmission(emitted(legacyB), emitted(chunkedB));
        assertEquals(activeChunkCount(legacy), activeChunkCount(chunked));
        if (GATE_ON) {
            assertTrue(sawYieldState && calls > 1,
                "gate-on 1ns budget must yield between placements: calls=" + calls);
        }
    }

    @Test
    void chunkedActiveFlushOverflowMatchesLegacy() throws Exception {
        installStubGl();
        // One template bigger than the 65,000-vert chunk limit: overflow
        // emits land inside a single placement append.
        short[] idx = {0, 1, 2, (short) 65000, (short) 65001, (short) 65002};
        MeshGpu huge = new MeshGpu(templateVerts(66000), idx);
        huge.baseTex = 33;
        injectTemplate("meshes/w1huge.nif", templateOf(huge));
        final int count = 3;

        CellSceneBuilder legacy = new CellSceneBuilder();
        SceneNode legacyNode = new SceneNode();
        List<Object> legacyPending = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            legacyPending.add(activePending("meshes/w1huge.nif",
                new Matrix4().setToTranslation(i * 10f, i, 0), carrier(), legacyNode, TILE_A, false));
        }
        stagePending(legacy, legacyPending);
        flushLegacy(legacy);

        CellSceneBuilder chunked = new CellSceneBuilder();
        SceneNode chunkedNode = new SceneNode();
        List<Object> chunkedPending = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            chunkedPending.add(activePending("meshes/w1huge.nif",
                new Matrix4().setToTranslation(i * 10f, i, 0), carrier(), chunkedNode, TILE_A, false));
        }
        stagePending(chunked, chunkedPending);
        int calls = 0;
        boolean done = false;
        while (!done && calls < 10_000) {
            done = flushBudgeted(chunked, 1L);
            calls++;
        }
        assertTrue(done);
        assertSameEmission(emitted(legacyNode), emitted(chunkedNode));
        assertEquals(activeChunkCount(legacy), activeChunkCount(chunked));
        assertFalse(emitted(chunkedNode).isEmpty());
        if (GATE_ON) {
            assertTrue(calls > 1, "overflow flush must still yield between placements");
        }
    }

    @Test
    void chunkedActiveFlushFailedPlacementNeverResurrects() throws Exception {
        installStubGl();
        MeshGpu src = new MeshGpu(templateVerts(3), new short[] {0, 1, 2});
        src.baseTex = 55;
        injectTemplate("meshes/w1good.nif", templateOf(src));
        // meshes/w1missing.nif is never injected: meshTemplate throws per
        // placement in both flushes (same catch/drop contract).

        CellSceneBuilder legacy = new CellSceneBuilder();
        SceneNode legacyNode = new SceneNode();
        SceneNode legacyGood1 = carrier();
        SceneNode legacyBad = carrier();
        SceneNode legacyGood2 = carrier();
        stagePending(legacy, List.of(
            activePending("meshes/w1good.nif", new Matrix4(), legacyGood1, legacyNode, TILE_A, false),
            activePending("meshes/w1missing.nif", new Matrix4(), legacyBad, legacyNode, TILE_A, false),
            activePending("meshes/w1good.nif", new Matrix4(), legacyGood2, legacyNode, TILE_A, false)));
        flushLegacy(legacy);

        CellSceneBuilder chunked = new CellSceneBuilder();
        SceneNode chunkedNode = new SceneNode();
        SceneNode chunkedGood1 = carrier();
        SceneNode chunkedBad = carrier();
        SceneNode chunkedGood2 = carrier();
        stagePending(chunked, List.of(
            activePending("meshes/w1good.nif", new Matrix4(), chunkedGood1, chunkedNode, TILE_A, false),
            activePending("meshes/w1missing.nif", new Matrix4(), chunkedBad, chunkedNode, TILE_A, false),
            activePending("meshes/w1good.nif", new Matrix4(), chunkedGood2, chunkedNode, TILE_A, false)));
        int calls = 0;
        boolean done = false;
        while (!done && calls < 10_000) {
            done = flushBudgeted(chunked, 1L);
            calls++;
        }
        assertTrue(done);
        assertSameEmission(emitted(legacyNode), emitted(chunkedNode));
        assertEquals(legacy.skippedNif, chunked.skippedNif);
        assertEquals(1, chunked.skippedNif, "missing template fails exactly once");
        // Failed carrier never stripped/hidden in either flush; good ones stripped.
        assertFalse(legacyBad.meshes.isEmpty());
        assertTrue(legacyBad.visible);
        assertFalse(chunkedBad.meshes.isEmpty());
        assertTrue(chunkedBad.visible);
        assertTrue(legacyGood1.meshes.isEmpty() && legacyGood2.meshes.isEmpty());
        assertTrue(chunkedGood1.meshes.isEmpty() && chunkedGood2.meshes.isEmpty());
        assertTrue(((List<?>) field(chunked, "activePending").get(chunked)).isEmpty(),
            "failed placement dropped at completion, never retried");
    }

    @Test
    void budgetedFlushMaxBudgetAndEmptyAreOneShot() throws Exception {
        installStubGl();
        CellSceneBuilder b = new CellSceneBuilder();
        // Empty pending: done immediately, legacy or chunked.
        assertTrue(flushBudgeted(b, 1L));
        MeshGpu src = new MeshGpu(templateVerts(3), new short[] {0, 1, 2});
        injectTemplate("meshes/w1c.nif", templateOf(src));
        SceneNode node = new SceneNode();
        List<Object> pending = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            pending.add(activePending("meshes/w1c.nif",
                new Matrix4().setToTranslation(i * 10f, i, 0), carrier(), node, TILE_A, false));
        }
        stagePending(b, pending);
        assertTrue(flushBudgeted(b, Long.MAX_VALUE));
        assertEquals(1, emitted(node).size());
        assertTrue(Arrays.equals(new short[] {0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14},
            emitted(node).get(0).indices));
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
        ClassLoader cl = ChunkedActiveFlushTest.class.getClassLoader();
        Gdx.gl = (GL20) Proxy.newProxyInstance(cl, new Class<?>[] {GL20.class}, h);
        Gdx.gl20 = Gdx.gl;
        Gdx.gl30 = (GL30) Proxy.newProxyInstance(cl, new Class<?>[] {GL30.class}, h);
        Gdx.app = (com.badlogic.gdx.Application) Proxy.newProxyInstance(cl,
            new Class<?>[] {com.badlogic.gdx.Application.class}, h);
    }
}
