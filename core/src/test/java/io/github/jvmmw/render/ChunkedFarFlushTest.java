package io.github.jvmmw.render;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.math.Matrix4;

import io.github.jvmmw.resource.TexturePaths;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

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
 * Batch BK W1 headless rows: the resumable chunked far flush
 * ({@code flushFarChunkBudgeted}) emits exactly the legacy
 * {@code flushFarChunk} chunks (same meshes, order, verts) when driven
 * to completion under a 1 ns budget, and the gate-off path stays the
 * legacy single shot. Gate-aware like {@link HitchSmoothSeamsTest}:
 * run with {@code -Djvmmw.debug.hitchSmooth=1} for the chunked rows,
 * absent for gate-off identity. Templates are injected into the
 * {@link GpuCache} cache under a stub GL (MeshGpu construction is the
 * only GL touch); no fps claims.
 */
class ChunkedFarFlushTest {

    private static final boolean GATE_ON = HitchBudgetRules.parseGate(
        System.getProperty("jvmmw.debug.hitchSmooth"));
    private static final int STRIDE = MeshGpu.STRIDE_FLOATS;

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

    private static List<CellSceneBuilder.FarPlacement> placements(
            String meshA, String meshB, int count) {
        List<CellSceneBuilder.FarPlacement> out = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            String mesh = i % 2 == 0 ? meshA : meshB;
            out.add(new CellSceneBuilder.FarPlacement(mesh,
                new Matrix4().setToTranslation(i * 10f, i, 0)));
        }
        return out;
    }

    private static SceneNode stagePending(CellSceneBuilder b,
            List<CellSceneBuilder.FarPlacement> pending) throws Exception {
        @SuppressWarnings("unchecked")
        List<CellSceneBuilder.FarPlacement> farPending =
            (List<CellSceneBuilder.FarPlacement>) field(b, "farPending").get(b);
        farPending.addAll(pending);
        field(b, "farPendingTileKey").setLong(b, 4242L);
        SceneNode tileNode = new SceneNode();
        field(b, "farPendingNode").set(b, tileNode);
        return tileNode;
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
            "flushFarChunkBudgeted", long.class, long.class);
        m.setAccessible(true);
        return (Boolean) m.invoke(b, System.nanoTime(), budgetNs);
    }

    private static void flushLegacy(CellSceneBuilder b) throws Exception {
        Method m = CellSceneBuilder.class.getDeclaredMethod("flushFarChunk");
        m.setAccessible(true);
        m.invoke(b);
    }

    @Test
    void chunkedFlushMatchesLegacySingleShot() throws Exception {
        installStubGl();
        MeshGpu srcA = new MeshGpu(templateVerts(3), new short[] {0, 1, 2});
        srcA.baseTex = 11;
        MeshGpu srcB = new MeshGpu(templateVerts(4), new short[] {0, 1, 2, 0, 2, 3});
        srcB.baseTex = 22;
        injectTemplate("meshes/bka.nif", templateOf(srcA));
        injectTemplate("meshes/bkb.nif", templateOf(srcB));
        final int count = 40;

        CellSceneBuilder legacy = new CellSceneBuilder();
        SceneNode legacyNode = stagePending(legacy,
            placements("meshes/bka.nif", "meshes/bkb.nif", count));
        flushLegacy(legacy);
        assertTrue(((List<?>) field(legacy, "farPending").get(legacy)).isEmpty());
        assertEquals(Long.MIN_VALUE, field(legacy, "farPendingTileKey").getLong(legacy));

        CellSceneBuilder chunked = new CellSceneBuilder();
        SceneNode chunkedNode = stagePending(chunked,
            placements("meshes/bka.nif", "meshes/bkb.nif", count));
        int calls = 0;
        boolean sawYieldState = false;
        boolean done = false;
        while (!done && calls < 10_000) {
            done = flushBudgeted(chunked, 1L);
            calls++;
            if (!done && !sawYieldState) {
                // Mid-flight: pending tile intact, nothing emitted yet,
                // resumable groups+cursor retained.
                assertEquals(count,
                    ((List<?>) field(chunked, "farPending").get(chunked)).size());
                assertEquals(4242L, field(chunked, "farPendingTileKey").getLong(chunked));
                assertTrue(chunkedNode.meshes.isEmpty(), "no emit before flush completes");
                assertNotNull(field(chunked, "farFlushGroups").get(chunked));
                int cursor = field(chunked, "farFlushCursor").getInt(chunked);
                assertTrue(cursor >= 1 && cursor < count, "cursor=" + cursor);
                sawYieldState = true;
            }
        }
        assertTrue(done);
        assertNull(field(chunked, "farFlushGroups").get(chunked));
        assertTrue(((List<?>) field(chunked, "farPending").get(chunked)).isEmpty());
        assertEquals(Long.MIN_VALUE, field(chunked, "farPendingTileKey").getLong(chunked));
        assertSameEmission(emitted(legacyNode), emitted(chunkedNode));
        assertEquals(legacy.farChunks, chunked.farChunks);
        if (GATE_ON) {
            assertTrue(sawYieldState && calls > 1,
                "gate-on 1ns budget must yield between placements: calls=" + calls);
        } else {
            assertEquals(1, calls, "gate-off budgeted flush is the legacy single shot");
        }
    }

    @Test
    void chunkedFlushOverflowGroupMatchesLegacy() throws Exception {
        installStubGl();
        // One template bigger than the 65,000-vert chunk limit: overflow
        // emits land inside a single placement append.
        short[] idx = {0, 1, 2, (short) 65000, (short) 65001, (short) 65002};
        MeshGpu huge = new MeshGpu(templateVerts(66000), idx);
        huge.baseTex = 33;
        injectTemplate("meshes/bkhuge.nif", templateOf(huge));
        final int count = 3;

        CellSceneBuilder legacy = new CellSceneBuilder();
        SceneNode legacyNode = stagePending(legacy,
            placements("meshes/bkhuge.nif", "meshes/bkhuge.nif", count));
        flushLegacy(legacy);

        CellSceneBuilder chunked = new CellSceneBuilder();
        SceneNode chunkedNode = stagePending(chunked,
            placements("meshes/bkhuge.nif", "meshes/bkhuge.nif", count));
        int calls = 0;
        boolean done = false;
        while (!done && calls < 10_000) {
            done = flushBudgeted(chunked, 1L);
            calls++;
        }
        assertTrue(done);
        assertSameEmission(emitted(legacyNode), emitted(chunkedNode));
        assertEquals(legacy.farChunks, chunked.farChunks);
        assertFalse(emitted(chunkedNode).isEmpty());
        if (GATE_ON) {
            assertTrue(calls > 1, "overflow flush must still yield between placements");
        }
    }

    @Test
    void budgetedFlushMaxBudgetAndEmptyAreOneShot() throws Exception {
        installStubGl();
        CellSceneBuilder b = new CellSceneBuilder();
        // Empty pending: done immediately, legacy or chunked.
        assertTrue(flushBudgeted(b, 1L));
        MeshGpu src = new MeshGpu(templateVerts(3), new short[] {0, 1, 2});
        injectTemplate("meshes/bkc.nif", templateOf(src));
        SceneNode node = stagePending(b, placements("meshes/bkc.nif", "meshes/bkc.nif", 5));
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
        ClassLoader cl = ChunkedFarFlushTest.class.getClassLoader();
        Gdx.gl = (GL20) Proxy.newProxyInstance(cl, new Class<?>[] {GL20.class}, h);
        Gdx.gl20 = Gdx.gl;
        Gdx.gl30 = (GL30) Proxy.newProxyInstance(cl, new Class<?>[] {GL30.class}, h);
        Gdx.app = (com.badlogic.gdx.Application) Proxy.newProxyInstance(cl,
            new Class<?>[] {com.badlogic.gdx.Application.class}, h);
    }
}
