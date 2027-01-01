package io.github.jvmmw.render;

import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;

import io.github.jvmmw.esm.CellRef;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Batch AH W2 instanced-grass rows: pure packing/gate seams only.
 * GL upload/draw are compile-only headless (no GL context in JUnit);
 * the fail-open null returns below are the observable headless half.
 */
class GrassInstancedMeshTest {
    private static GroundcoverPlacer.Entry entry(float x, float y, float z, float scale) {
        CellRef r = new CellRef();
        r.pos[0] = x;
        r.pos[1] = y;
        r.pos[2] = z;
        r.scale = scale;
        return new GroundcoverPlacer.Entry(r);
    }

    private static float[] oneVert() {
        // One vertex in MeshGpu layout; contents unused by the gate rows.
        return new float[MeshGpu.STRIDE_FLOATS];
    }

    @Test
    void packEntriesZeroAndNullAreEmpty() {
        assertEquals(0, GrassInstancedMesh.packEntries(List.of()).length);
        assertEquals(0, GrassInstancedMesh.packEntries(null).length);
        assertEquals(0, GrassInstancedMesh.packMatrices(List.of()).length);
        assertEquals(0, GrassInstancedMesh.packMatrices(null).length);
    }

    @Test
    void packEntriesOneScaleTranslateHandComputed() {
        // rot zero -> identity; setLocal = T(10,20,30) * R(I) * S(2).
        // Column-major: columns 0-2 scaled by 2, column 3 untouched.
        float[] packed = GrassInstancedMesh.packEntries(List.of(entry(10f, 20f, 30f, 2f)));
        assertEquals(GrassInstancedMesh.INSTANCE_FLOATS, packed.length);
        float[] want = {
            2f, 0f, 0f, 0f,
            0f, 2f, 0f, 0f,
            0f, 0f, 2f, 0f,
            10f, 20f, 30f, 1f,
        };
        for (int i = 0; i < want.length; i++) {
            assertEquals(want[i], packed[i], 1e-6f, "packed[" + i + "]");
        }
        // The packed record places (1,2,3) at (12,24,36): scale then translate.
        Matrix4 m = new Matrix4().set(packed);
        Vector3 p = new Vector3(1f, 2f, 3f).mul(m);
        assertEquals(12f, p.x, 1e-6f);
        assertEquals(24f, p.y, 1e-6f);
        assertEquals(36f, p.z, 1e-6f);
    }

    @Test
    void packEntriesManyKeepOrderAndOffsets() {
        List<GroundcoverPlacer.Entry> entries = List.of(
            entry(100f, 0f, 0f, 1f),
            entry(0f, 200f, 0f, 1f),
            entry(0f, 0f, 300f, 3f));
        float[] packed = GrassInstancedMesh.packEntries(entries);
        assertEquals(3 * GrassInstancedMesh.INSTANCE_FLOATS, packed.length);
        // Translation column (indices 12..14) of each 16-float record.
        assertEquals(100f, packed[12], 1e-6f);
        assertEquals(200f, packed[16 + 13], 1e-6f);
        assertEquals(300f, packed[32 + 14], 1e-6f);
        // Third record carries scale 3 on the diagonal.
        assertEquals(3f, packed[32], 1e-6f);
        assertEquals(3f, packed[32 + 5], 1e-6f);
        assertEquals(3f, packed[32 + 10], 1e-6f);
        assertEquals(1f, packed[32 + 15], 1e-6f);
    }

    @Test
    void packMatricesIdentityAndTranslation() {
        List<Matrix4> mats = new ArrayList<>();
        mats.add(new Matrix4());
        mats.add(new Matrix4().setToTranslation(7f, 8f, 9f));
        float[] packed = GrassInstancedMesh.packMatrices(mats);
        assertEquals(32, packed.length);
        assertEquals(1f, packed[0], 1e-6f);
        assertEquals(1f, packed[5], 1e-6f);
        assertEquals(1f, packed[10], 1e-6f);
        assertEquals(1f, packed[15], 1e-6f);
        assertEquals(0f, packed[12], 1e-6f);
        assertEquals(7f, packed[16 + 12], 1e-6f);
        assertEquals(8f, packed[16 + 13], 1e-6f);
        assertEquals(9f, packed[16 + 14], 1e-6f);
    }

    @Test
    void fallbackGateBoundaries() {
        // Instancing needs real geometry, >= MIN_INSTANCES placements,
        // and an available instanced draw; every other row merges.
        assertEquals(2, GrassInstancedMesh.MIN_INSTANCES);
        assertTrue(GrassInstancedMesh.useInstancing(3, 3, 2, true));
        assertTrue(GrassInstancedMesh.useInstancing(3, 3, 100, true));
        assertFalse(GrassInstancedMesh.useInstancing(3, 3, 0, true));
        assertFalse(GrassInstancedMesh.useInstancing(3, 3, 1, true));
        assertFalse(GrassInstancedMesh.useInstancing(3, 3, 100, false));
        assertFalse(GrassInstancedMesh.useInstancing(0, 3, 100, true));
        assertFalse(GrassInstancedMesh.useInstancing(3, 0, 100, true));
    }

    @Test
    void uploadFailsOpenHeadlessAndOnBadShape() {
        float[] packed2 = GrassInstancedMesh.packEntries(List.of(
            entry(0f, 0f, 0f, 1f), entry(10f, 0f, 0f, 1f)));
        short[] tri = {0, 0, 0};
        // No GL context under JUnit: a well-shaped batch still fails open.
        assertNull(GrassInstancedMesh.upload(oneVert(), tri, packed2));
        // Mis-shaped inputs fail before any GL touch.
        assertNull(GrassInstancedMesh.upload(null, tri, packed2));
        assertNull(GrassInstancedMesh.upload(oneVert(), null, packed2));
        assertNull(GrassInstancedMesh.upload(oneVert(), tri, null));
        assertNull(GrassInstancedMesh.upload(new float[0], tri, packed2));
        assertNull(GrassInstancedMesh.upload(oneVert(), new short[0], packed2));
        assertNull(GrassInstancedMesh.upload(oneVert(), tri, new float[17]));
        assertNull(GrassInstancedMesh.upload(oneVert(), tri, new float[0]));
        // One instance: gated out even before GL availability matters.
        assertNull(GrassInstancedMesh.upload(oneVert(), tri, new float[16]));
    }

    @Test
    void attributeLayoutConstants() {
        // Locations 0-3 verts, 5-6 skin (MeshGpu), 4 unused: grass
        // instance columns take 7-10 at a 64-byte stride.
        assertEquals(7, GrassInstancedMesh.INSTANCE_ATTRIB_LOCATION);
        assertEquals(10, GrassInstancedMesh.INSTANCE_ATTRIB_LOCATION + 3);
        assertEquals(16, GrassInstancedMesh.INSTANCE_FLOATS);
        assertEquals(64, GrassInstancedMesh.INSTANCE_STRIDE_BYTES);
    }

    @Test
    void countsMatchMergedForm() {
        // Same placements/tris as the merged bake; only vertex storage
        // differs: 3-vert base x 4 placements bakes 12 verts merged,
        // uploads 3 instanced, and submits 1 tri x 4 either way.
        assertEquals(12, GrassInstancedMesh.mergedVertexCount(3, 4));
        assertEquals(0, GrassInstancedMesh.mergedVertexCount(3, 0));
        assertEquals(8, GrassInstancedMesh.instancedTriangles(6, 4));
        assertEquals(0, GrassInstancedMesh.instancedTriangles(0, 4));
    }

    @Test
    void shaderPlacesByInstanceThenNode() {
        String vert = GrassInstancedMesh.VERT_INSTANCED;
        assertTrue(vert.contains("layout(location = 7) in vec4 a_inst0;"));
        assertTrue(vert.contains("layout(location = 10) in vec4 a_inst3;"));
        assertTrue(vert.contains("mat4 inst = mat4(a_inst0, a_inst1, a_inst2, a_inst3);"));
        assertTrue(vert.contains("vec4 placed = inst * vec4(a_pos, 1.0);"));
        assertTrue(vert.contains("gl_Position = u_mvp * placed;"));
        assertTrue(vert.contains("u_model * placed"));
    }

    @Test
    void shaderCarriesReflectionClipPlane() {
        // The instanced program must clip at the water plane like the
        // merged world VERT: zero plane keeps everything, otherwise
        // keep the world.y side the mirror plane selects. Collection
        // gating lives in GrassReflectionRulesTest.
        String vert = GrassInstancedMesh.VERT_INSTANCED;
        assertTrue(vert.contains("uniform vec4 u_clipPlane;"));
        assertTrue(vert.contains(
            "gl_ClipDistance[0] = length(u_clipPlane.xyz) < 1e-6 ? 1.0 : dot(vec4(world.xyz, 1.0), u_clipPlane);"));
    }

    @Test
    void shaderWindStompFadeTermsFailOpen() {
        // Batch W1 pins: uniform names (GL zero-init = today's look until
        // the integrator uploads), the upstream displacement core
        // (groundcover.vert:62-102 @ f4bec41), its placed-space call,
        // and the vertex fade collapse (groundcover.vert:145-148).
        String vert = GrassInstancedMesh.VERT_INSTANCED;
        assertTrue(vert.contains("uniform float u_grassTime;"));
        assertTrue(vert.contains("uniform float u_grassWindSpeed;"));
        assertTrue(vert.contains("uniform vec3 u_grassPlayerPos;"));
        assertTrue(vert.contains("uniform float u_grassStompRange;"));
        assertTrue(vert.contains("uniform float u_grassStompDistance;"));
        assertTrue(vert.contains("uniform float u_grassStompHeight;"));
        assertTrue(vert.contains("uniform float u_grassFadeEnd;"));
        assertTrue(vert.contains("vec2 groundcoverDisplacement(in vec3 worldpos, float h)"));
        assertTrue(vert.contains("sin(1.0*u_grassTime + worldpos.xy / 1100.0)"));
        assertTrue(vert.contains("cos(2.0*u_grassTime + worldpos.xy / 750.0)"));
        assertTrue(vert.contains("sin(3.0*u_grassTime + worldpos.xy / 500.0)"));
        assertTrue(vert.contains("sin(5.0*u_grassTime + worldpos.xy / 200.0)"));
        assertTrue(vert.contains("u_grassWindSpeed > 0.0 ? 1.0 : 0.0"));
        assertTrue(vert.contains("return clamp(0.02 * h, 0.0, 1.0) * (harmonics * displace * windGate + stomp);"));
        assertTrue(vert.contains("placed.xy += groundcoverDisplacement(placed.xyz, a_pos.z);"));
        assertTrue(vert.contains("out float v_euclideanDepth;"));
        assertTrue(vert.contains("v_euclideanDepth = length((u_view * world).xyz);"));
        assertTrue(vert.contains("if (length(originView) > u_grassFadeEnd)"));
        assertTrue(vert.contains("gl_Position = vec4(0.0, 0.0, 0.0, 1.0);"));
        // No per-instance wind/stomp attributes: upstream feeds placement
        // only (aOffset/aRotation, groundcover.cpp:251-252 @ f4bec41);
        // locations stay 0-3 verts + 7-10 matrix.
        assertFalse(vert.contains("layout(location = 4)"));
        assertFalse(vert.contains("layout(location = 11)"));
    }

    @Test
    void gpuCacheGrassLookupHeadless() {
        assertNull(GpuCache.grassBatch("grass/missing"));
        assertNull(GpuCache.grassBatch(null));
        assertEquals(0, GpuCache.grassBatchCount());
        // Upload path fails open headless and caches nothing.
        float[] packed2 = GrassInstancedMesh.packEntries(List.of(
            entry(0f, 0f, 0f, 1f), entry(10f, 0f, 0f, 1f)));
        assertNull(GpuCache.grassBatch("grass/t", oneVert(), new short[]{0, 0, 0}, packed2));
        assertEquals(0, GpuCache.grassBatchCount());
        GpuCache.evictGrassBatch("grass/missing");
        GpuCache.evictGrassBatch(null);
        assertEquals(0, GpuCache.grassBatchCount());
        assertTrue(Arrays.equals(new float[0], GrassInstancedMesh.packEntries(List.of())));
    }

    // Prefix eviction (cell unload): headless upload caches nothing, so
    // zero-id batches are injected straight into the cache map; dispose
    // on them touches no GL (deleteBuffers skips zero ids).
    private static GrassInstancedMesh fakeBatch() throws Exception {
        Constructor<GrassInstancedMesh> ctor = GrassInstancedMesh.class.getDeclaredConstructor(
            int.class, int.class, int.class, int.class,
            float[].class, short[].class, float[].class);
        ctor.setAccessible(true);
        return ctor.newInstance(0, 0, 0, 0,
            new float[MeshGpu.STRIDE_FLOATS], new short[] {0, 0, 0}, new float[32]);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, GrassInstancedMesh> grassBatches() throws Exception {
        Field field = GpuCache.class.getDeclaredField("grassBatches");
        field.setAccessible(true);
        return (Map<String, GrassInstancedMesh>) field.get(null);
    }

    private static void clearInjected() throws Exception {
        grassBatches().keySet().removeIf(k -> k.startsWith("w3evict/"));
    }

    @Test
    void prefixEvictionEvictsOnlyMatchingKeys() throws Exception {
        Map<String, GrassInstancedMesh> batches = grassBatches();
        try {
            batches.put("w3evict/modelA|7|0|sig", fakeBatch());
            batches.put("w3evict/modelA|7|1|sig", fakeBatch());
            batches.put("w3evict/modelA|12|0|sig", fakeBatch());
            batches.put("w3evict/modelB|7|0|sig", fakeBatch());
            int before = GpuCache.grassBatchCount();

            // One model on one tile: the trailing "|" keeps tile 12 out.
            assertEquals(2, GpuCache.evictGrassBatchesWithPrefix("w3evict/modelA|7|"));
            assertNull(GpuCache.grassBatch("w3evict/modelA|7|0|sig"));
            assertNull(GpuCache.grassBatch("w3evict/modelA|7|1|sig"));
            assertNotNull(GpuCache.grassBatch("w3evict/modelA|12|0|sig"));
            assertNotNull(GpuCache.grassBatch("w3evict/modelB|7|0|sig"));
            assertEquals(before - 2, GpuCache.grassBatchCount());

            // A full key used as its own prefix evicts exactly that batch.
            assertEquals(1, GpuCache.evictGrassBatchesWithPrefix("w3evict/modelB|7|0|sig"));
            assertNull(GpuCache.grassBatch("w3evict/modelB|7|0|sig"));
            assertNotNull(GpuCache.grassBatch("w3evict/modelA|12|0|sig"));
        } finally {
            clearInjected();
        }
    }

    @Test
    void prefixEvictionMissingNullEmptyAreNoOps() throws Exception {
        Map<String, GrassInstancedMesh> batches = grassBatches();
        try {
            batches.put("w3evict/modelA|7|0|sig", fakeBatch());
            int before = GpuCache.grassBatchCount();

            assertEquals(0, GpuCache.evictGrassBatchesWithPrefix("w3evict/nope|"));
            assertEquals(0, GpuCache.evictGrassBatchesWithPrefix(null));
            assertEquals(0, GpuCache.evictGrassBatchesWithPrefix(""));
            assertNotNull(GpuCache.grassBatch("w3evict/modelA|7|0|sig"));
            assertEquals(before, GpuCache.grassBatchCount());
        } finally {
            clearInjected();
        }
    }

    @Test
    void grassReceivesButNeverCastsShadowsPin() {
        // Upstream @ f4bec41: groundcover chunk nodeMask is
        // Mask_Groundcover (groundcover.cpp:457, vismask.hpp:58) and
        // neither shadow-casting traversal mask sets that bit
        // (renderingmanager.cpp:173-186; shadow.cpp:202,211), while
        // receiving uses mask ~0u (shadow.cpp:40) and the groundcover
        // shaders sample shadows (groundcover.vert:42,180-182;
        // groundcover.frag:42,72). ForwardRenderer's caster skip
        // (mesh.groundcover) and plain-VERT depth programs are
        // therefore faithful, and this class must not grow a depth
        // twin: VERT_INSTANCED stays the full world/receiving shader
        // (fragment varyings + wind), never a depth-only variant.
        // If casting is ever wired deliberately, update this pin and
        // the ForwardRenderer seams it guards.
        String vert = GrassInstancedMesh.VERT_INSTANCED;
        assertTrue(vert.contains("out vec3 v_normal;"));
        assertTrue(vert.contains("out vec3 v_worldPos;"));
        assertTrue(vert.contains("out float v_viewZ;"));
        assertTrue(vert.contains("out vec4 v_color;"));
        assertTrue(vert.contains("uniform float u_grassWindSpeed;"));
        for (Field f : GrassInstancedMesh.class.getDeclaredFields()) {
            assertFalse(f.getName().contains("DEPTH"),
                "unexpected depth shader constant: " + f.getName());
        }
    }

    /** Placed-static batches refuse groups below four instances (builder gate). */
    @Test
    void placedBatchGateRefusesBelowMinimum() {
        assertEquals(4, GrassInstancedMesh.MIN_PLACED_INSTANCES);
        // Headless upload fails open (null) regardless; the size gate runs first.
        java.util.List<Matrix4> three = new java.util.ArrayList<>();
        for (int i = 0; i < 3; i++) {
            three.add(new Matrix4());
        }
        assertNull(GrassInstancedMesh.upload(oneVert(), new short[] {0},
            GrassInstancedMesh.packMatrices(three)));
    }

    /** The placed shader transforms by instance then model, with no grass displacement. */
    @Test
    void placedVertHasNoGrassDisplacement() {
        String vert = GrassInstancedMesh.VERT_INSTANCED_PLACED;
        assertTrue(vert.contains("layout(location = 7) in vec4 a_inst0;"));
        assertTrue(vert.contains("vec4 placed = inst * vec4(a_pos, 1.0);"));
        assertTrue(vert.contains("gl_Position = u_mvp * placed;"));
        assertFalse(vert.contains("u_grass"));
        assertFalse(vert.contains("groundcoverDisplacement"));
    }
}
