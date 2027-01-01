/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.render;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.utils.BufferUtils;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.nio.ShortBuffer;
import java.util.List;

/**
 * One grass model drawn for many placements in a single instanced draw
 * (batch AH W2): the template's own vertices/indices plus one
 * column-major instance matrix per placement. Upstream shapes this the
 * same way — per-instance matrices from authored entries
 * (groundcover.cpp:40-58 @ f4bec41, computeInstanceMatrix) — while this
 * codebase merged every placement into far-chunk geometry instead
 * (CellSceneBuilder.bakeGroundcoverTile/flushFarChunk, one baked copy
 * per placement). Placements, scales and rotations are copied verbatim
 * through {@link EsmTransforms#setLocal}, so the instanced and merged
 * forms place identical geometry; only the draw changes.
 *
 * <p>Own VAO/VBO/EBO/instance-VBO: template meshes are shared cache
 * copies ({@code GpuCache.meshTemplate}), so setting an attribute
 * divisor on their VAO would leak instancing into every other user.
 * Locations 0-3 keep the MeshGpu interleaved layout; the instance
 * matrix occupies locations 7-10 (four vec4 columns, divisor 1),
 * leaving 4 unused and 5-6 to GPU skinning (MeshGpu:38-40).
 *
 * <p>Fail-open: {@link #upload} returns null and {@link #drawInstanced}
 * returns false whenever instancing cannot run (null/empty inputs,
 * fewer than two instances, no GL30, GL error), so the caller keeps
 * today's merged draw. The draw itself needs the instanced vertex
 * program in ForwardRenderer (see {@link #VERT_INSTANCED}); this class
 * owns only mesh production and the instanced element draw.
 *
 * <p>Reflection: the draw path is pass-ready — {@link #VERT_INSTANCED}
 * carries u_clipPlane, ForwardRenderer prepares the instanced program
 * with the mirror plane, and its grassFar distance cap already exempts
 * the reflection pass — but its collect walk skips every farChunk mesh
 * in reflection today, these carriers included, so nothing reflects.
 * Upstream agrees at its default: groundcover carries Mask_Groundcover
 * (groundcover.cpp:457 @ f4bec41) and the reflection camera mask adds
 * it only at detail 5 (water.cpp:396-397 @ f4bec41; default detail 2,
 * settings-default.cfg:674 @ f4bec41). {@link GrassReflectionRules}
 * owns that decision; wiring it into the collect walk is an integrator
 * seam in ForwardRenderer.
 *
 * <p>Shadows: grass receives but never casts, matching upstream
 * @ f4bec41 — the groundcover chunk carries Mask_Groundcover
 * (groundcover.cpp:457, vismask.hpp:58) and neither shadow-casting
 * traversal mask ever sets that bit (renderingmanager.cpp:173-186;
 * shadow.cpp:202,211), while receiving uses mask ~0u (shadow.cpp:40)
 * and the groundcover shaders sample it. ForwardRenderer's caster
 * skip and plain-VERT depth programs are therefore faithful; this
 * class intentionally has no depth vertex variant. Casting would
 * need a trimmed instanced depth shader (instance matrix + wind,
 * v_uv/v_color only) wired through ForwardRenderer — see the
 * GrassInstancedMeshTest pin.
 */
public final class GrassInstancedMesh {
    /** First instance-matrix attribute location (vec4 column 0). */
    public static final int INSTANCE_ATTRIB_LOCATION = 7;
    /** Floats per instance matrix (column-major 4x4). */
    public static final int INSTANCE_FLOATS = 16;
    /** Byte stride of one instance record. */
    public static final int INSTANCE_STRIDE_BYTES = INSTANCE_FLOATS * 4;
    /** Placements below this keep the merged draw (batching cannot win). */
    public static final int MIN_INSTANCES = 2;
    /** Placed-static batches refuse counts below this (builder gate). */
    public static final int MIN_PLACED_INSTANCES = 4;

    public final int vao;
    public final int vbo;
    public final int ebo;
    public final int instanceBuffer;
    public final int indexCount;
    public final int instanceCount;
    /** Retained CPU copies (packed instances are read-only after upload). */
    public final float[] verts;
    public final short[] indices;
    public final float[] instances;

    private GrassInstancedMesh(int vao, int vbo, int ebo, int instanceBuffer,
            float[] verts, short[] indices, float[] instances) {
        this.vao = vao;
        this.vbo = vbo;
        this.ebo = ebo;
        this.instanceBuffer = instanceBuffer;
        this.verts = verts;
        this.indices = indices;
        this.instances = instances;
        this.indexCount = indices.length;
        this.instanceCount = instances.length / INSTANCE_FLOATS;
    }

    /**
     * Pure gate (headless-testable): instancing needs a real base mesh,
     * at least {@link #MIN_INSTANCES} placements, and an available
     * instanced draw. Anything else keeps the merged path.
     */
    public static boolean useInstancing(int vertexCount, int indexCount,
            int instanceCount, boolean instancedDrawAvailable) {
        return instancedDrawAvailable && vertexCount > 0 && indexCount > 0
            && instanceCount >= MIN_INSTANCES;
    }

    /** True when the live GL context exposes GL30 instancing. */
    public static boolean instancingAvailable() {
        try {
            return Gdx.gl30 != null && Gdx.gl != null;
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    /**
     * Pack placement matrices column-major, one 16-float record per
     * placement in list order. Null lists and null entries fail open
     * to an empty array; the gate then keeps the merged draw.
     */
    public static float[] packMatrices(List<Matrix4> locals) {
        if (locals == null || locals.isEmpty()) {
            return new float[0];
        }
        float[] out = new float[locals.size() * INSTANCE_FLOATS];
        int o = 0;
        for (Matrix4 m : locals) {
            if (m == null) {
                m = new Matrix4();
            }
            System.arraycopy(m.val, 0, out, o, INSTANCE_FLOATS);
            o += INSTANCE_FLOATS;
        }
        return out;
    }

    /**
     * Pack authored groundcover entries exactly as the merged bake
     * places them: {@code EsmTransforms.setLocal(pos, rot, scale)}
     * verbatim, no height snap, no redistribution.
     */
    public static float[] packEntries(List<GroundcoverPlacer.Entry> entries) {
        if (entries == null || entries.isEmpty()) {
            return new float[0];
        }
        float[] out = new float[entries.size() * INSTANCE_FLOATS];
        Matrix4 local = new Matrix4();
        int o = 0;
        for (GroundcoverPlacer.Entry entry : entries) {
            if (entry == null) {
                local.idt();
            } else {
                EsmTransforms.setLocal(local, entry.pos, entry.rot, entry.scale);
            }
            System.arraycopy(local.val, 0, out, o, INSTANCE_FLOATS);
            o += INSTANCE_FLOATS;
        }
        return out;
    }

    /** Vertices the merged form would bake for the same placements. */
    public static long mergedVertexCount(int baseVertexCount, int instanceCount) {
        return (long) baseVertexCount * instanceCount;
    }

    /** Triangles one instanced draw submits (base tris times instances). */
    public static long instancedTriangles(int indexCount, int instanceCount) {
        return (long) (indexCount / 3) * instanceCount;
    }

    /**
     * Upload one base mesh plus packed instances into a fresh VAO.
     * Returns null — leaving the caller on the merged draw — for null
     * or mis-sized arrays, a gated-out instance count, no GL30, or any
     * GL failure (buffers created so far are deleted first).
     *
     * @param baseVerts interleaved MeshGpu layout (STRIDE_FLOATS per vertex)
     * @param packedInstances column-major records from {@link #packEntries}
     */
    public static GrassInstancedMesh upload(float[] baseVerts, short[] baseIndices,
            float[] packedInstances) {
        if (baseVerts == null || baseIndices == null || packedInstances == null
                || baseVerts.length == 0 || baseIndices.length == 0
                || packedInstances.length % INSTANCE_FLOATS != 0) {
            return null;
        }
        int vertexCount = baseVerts.length / MeshGpu.STRIDE_FLOATS;
        int instanceCount = packedInstances.length / INSTANCE_FLOATS;
        if (!useInstancing(vertexCount, baseIndices.length, instanceCount,
                instancingAvailable())) {
            return null;
        }
        int vao = 0;
        int vbo = 0;
        int ebo = 0;
        int instBuf = 0;
        try {
            FloatBuffer fb = ByteBuffer.allocateDirect(baseVerts.length * 4)
                .order(ByteOrder.nativeOrder()).asFloatBuffer();
            fb.put(baseVerts).flip();
            ShortBuffer sb = ByteBuffer.allocateDirect(baseIndices.length * 2)
                .order(ByteOrder.nativeOrder()).asShortBuffer();
            sb.put(baseIndices).flip();
            FloatBuffer ib = ByteBuffer.allocateDirect(packedInstances.length * 4)
                .order(ByteOrder.nativeOrder()).asFloatBuffer();
            ib.put(packedInstances).flip();

            IntBuffer ids = BufferUtils.newIntBuffer(1);
            Gdx.gl30.glGenVertexArrays(1, ids);
            vao = ids.get(0);
            ids.clear();
            Gdx.gl.glGenBuffers(1, ids);
            vbo = ids.get(0);
            ids.clear();
            Gdx.gl.glGenBuffers(1, ids);
            ebo = ids.get(0);
            ids.clear();
            Gdx.gl.glGenBuffers(1, ids);
            instBuf = ids.get(0);

            Gdx.gl30.glBindVertexArray(vao);
            Gdx.gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, vbo);
            Gdx.gl.glBufferData(GL20.GL_ARRAY_BUFFER, baseVerts.length * 4, fb,
                GL20.GL_STATIC_DRAW);
            Gdx.gl.glBindBuffer(GL20.GL_ELEMENT_ARRAY_BUFFER, ebo);
            Gdx.gl.glBufferData(GL20.GL_ELEMENT_ARRAY_BUFFER, baseIndices.length * 2, sb,
                GL20.GL_STATIC_DRAW);
            int stride = MeshGpu.STRIDE_FLOATS * 4;
            Gdx.gl.glEnableVertexAttribArray(0);
            Gdx.gl.glVertexAttribPointer(0, MeshGpu.LAYOUT.componentsOf("position"),
                GL20.GL_FLOAT, false, stride, MeshGpu.LAYOUT.offsetOf("position") * 4);
            Gdx.gl.glEnableVertexAttribArray(1);
            Gdx.gl.glVertexAttribPointer(1, MeshGpu.LAYOUT.componentsOf("normal"),
                GL20.GL_FLOAT, false, stride, MeshGpu.LAYOUT.offsetOf("normal") * 4);
            Gdx.gl.glEnableVertexAttribArray(2);
            Gdx.gl.glVertexAttribPointer(2, MeshGpu.LAYOUT.componentsOf("uv"),
                GL20.GL_FLOAT, false, stride, MeshGpu.LAYOUT.offsetOf("uv") * 4);
            Gdx.gl.glEnableVertexAttribArray(3);
            Gdx.gl.glVertexAttribPointer(3, MeshGpu.LAYOUT.componentsOf("color"),
                GL20.GL_FLOAT, false, stride, MeshGpu.LAYOUT.offsetOf("color") * 4);

            Gdx.gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, instBuf);
            Gdx.gl.glBufferData(GL20.GL_ARRAY_BUFFER, packedInstances.length * 4, ib,
                GL20.GL_STATIC_DRAW);
            for (int col = 0; col < 4; col++) {
                int loc = INSTANCE_ATTRIB_LOCATION + col;
                Gdx.gl.glEnableVertexAttribArray(loc);
                Gdx.gl.glVertexAttribPointer(loc, 4, GL20.GL_FLOAT, false,
                    INSTANCE_STRIDE_BYTES, col * 16);
                Gdx.gl30.glVertexAttribDivisor(loc, 1);
            }
            Gdx.gl30.glBindVertexArray(0);
            Gdx.gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, 0);
            Gdx.gl.glBindBuffer(GL20.GL_ELEMENT_ARRAY_BUFFER, 0);
            return new GrassInstancedMesh(vao, vbo, ebo, instBuf,
                baseVerts, baseIndices, packedInstances);
        } catch (RuntimeException | LinkageError e) {
            deleteBuffers(vao, vbo, ebo, instBuf);
            return null;
        }
    }

    /**
     * The one instanced draw for this batch. The caller owns program,
     * uniforms (u_model/u_mvp carry the node transform, instance
     * matrices carry placements) and GL state, matching submitMesh.
     * False — nothing drawn — when this batch has no live VAO.
     */
    public boolean drawInstanced(int primitive) {
        if (vao == 0 || instanceCount <= 0 || Gdx.gl30 == null) {
            return false;
        }
        Gdx.gl30.glBindVertexArray(vao);
        Gdx.gl30.glDrawElementsInstanced(primitive, indexCount,
            GL20.GL_UNSIGNED_SHORT, 0, instanceCount);
        Gdx.gl30.glBindVertexArray(0);
        return true;
    }

    public void dispose() {
        deleteBuffers(vao, vbo, ebo, instanceBuffer);
    }

    private static void deleteBuffers(int vaoId, int vboId, int eboId, int instId) {
        try {
            IntBuffer ids = BufferUtils.newIntBuffer(1);
            if (vaoId != 0) {
                ids.put(0, vaoId);
                Gdx.gl30.glDeleteVertexArrays(1, ids);
            }
            int[] bufs = {vboId, eboId, instId};
            for (int b : bufs) {
                if (b != 0) {
                    ids.put(0, b);
                    Gdx.gl.glDeleteBuffers(1, ids);
                }
            }
        } catch (RuntimeException | LinkageError e) {
            // Already failing open; a dead GL context owns no handles.
        }
    }

    /**
     * Instanced twin of ForwardRenderer's world VERT (locations 0-3,
     * u_mvp/u_model/u_view/u_clipPlane): each vertex is placed by its
     * instance matrix first, then the node transform, exactly as the
     * merged bake applies placement then node world. Normals use the
     * upper 3x3 with no inverse-transpose, matching FarMerger.
     * Integrator: compile as the cutout variant's program.
     *
     * <p>Wind/stomp/fade (batch W1) mirror upstream's groundcover
     * displacement (groundcover.vert:62-102 @ f4bec41) and vertex fade
     * collapse (groundcover.vert:145-148 @ f4bec41), computed in
     * {@code placed} space — already TES cell space here (template
     * verts are raw NIF z-up, instance matrices raw ESM; the cell root
     * converts once via u_model) — so the upstream xy-ground/z-up
     * formula transfers verbatim with h = a_pos.z. All seven grass
     * uniforms default to 0 in GL and ForwardRenderer uploads none yet,
     * so an unwired program renders exactly as before:
     * {@code u_grassWindSpeed} zero gates wind off (a deliberate
     * fail-open deviation: upstream still sways at windSpeed 0 via its
     * +0.1 displace base, vert:66-69 @ f4bec41), zero stomp range
     * disables stomp, non-positive fade end disables the collapse.
     * {@code u_grassPlayerPos} is TES (see GrassWindRules). The
     * fragment smoothstep fade (groundcover.frag:56-57 @ f4bec41) stays
     * an integrator seam on the shared FRAG; v_euclideanDepth is
     * exported here for it.
     */
    public static final String VERT_INSTANCED = """
        #version 330
        // World-mesh vertex, instanced (groundcover): per-instance matrix
        // at locations 7-10 (divisor 1), then the node transform.
        // placed space is TES cell space (z up): wind/stomp displace
        // placed.xy by groundcoverDisplacement (groundcover.vert
        // @ f4bec41), h = a_pos.z. Zero grass uniforms = no motion.
        layout(location = 0) in vec3 a_pos;
        layout(location = 1) in vec3 a_normal;
        layout(location = 2) in vec2 a_uv;
        layout(location = 3) in vec4 a_color;
        layout(location = 7) in vec4 a_inst0;
        layout(location = 8) in vec4 a_inst1;
        layout(location = 9) in vec4 a_inst2;
        layout(location = 10) in vec4 a_inst3;
        uniform mat4 u_mvp;
        uniform mat4 u_model;
        uniform mat4 u_view;
        uniform vec4 u_clipPlane;
        uniform float u_grassTime;
        uniform float u_grassWindSpeed;
        uniform vec3 u_grassPlayerPos;
        uniform float u_grassStompRange;
        uniform float u_grassStompDistance;
        uniform float u_grassStompHeight;
        uniform float u_grassFadeEnd;
        out vec3 v_normal;
        out vec3 v_worldPos;
        out float v_viewZ;
        out float v_euclideanDepth;
        out vec2 v_uv;
        out vec4 v_color;
        vec2 groundcoverDisplacement(in vec3 worldpos, float h)
        {
            vec2 windDirection = vec2(1.0);
            vec3 footPos = u_grassPlayerPos;
            vec3 windVec = vec3(u_grassWindSpeed * windDirection, 1.0);
            float v = length(windVec);
            vec2 displace = vec2(2.0 * windVec + 0.1);
            vec2 harmonics = vec2(0.0);
            harmonics += vec2((1.0 - 0.10*v) * sin(1.0*u_grassTime + worldpos.xy / 1100.0));
            harmonics += vec2((1.0 - 0.04*v) * cos(2.0*u_grassTime + worldpos.xy / 750.0));
            harmonics += vec2((1.0 + 0.14*v) * sin(3.0*u_grassTime + worldpos.xy / 500.0));
            harmonics += vec2((1.0 + 0.28*v) * sin(5.0*u_grassTime + worldpos.xy / 200.0));
            float windGate = u_grassWindSpeed > 0.0 ? 1.0 : 0.0;
            vec2 stomp = vec2(0.0);
            if (u_grassStompRange > 0.0 && u_grassStompDistance > 0.0) {
                float d = length(worldpos.xy - footPos.xy);
                if (d < u_grassStompRange && d > 0.0)
                    stomp = (u_grassStompDistance / d - u_grassStompDistance / u_grassStompRange) * (worldpos.xy - footPos.xy);
                if (u_grassStompHeight > 0.5) {
                    stomp *= clamp((worldpos.z - footPos.z) / max(h, 1e-4), 0.0, 1.0);
                }
            }
            return clamp(0.02 * h, 0.0, 1.0) * (harmonics * displace * windGate + stomp);
        }
        void main() {
            v_uv = a_uv;
            v_color = a_color;
            mat4 inst = mat4(a_inst0, a_inst1, a_inst2, a_inst3);
            vec4 placed = inst * vec4(a_pos, 1.0);
            placed.xy += groundcoverDisplacement(placed.xyz, a_pos.z);
            vec4 world = u_model * placed;
            v_worldPos = world.xyz;
            v_viewZ = (u_view * world).z;
            v_euclideanDepth = length((u_view * world).xyz);
            v_normal = mat3(u_model) * (mat3(inst) * a_normal);
            gl_Position = u_mvp * placed;
            if (u_grassFadeEnd > 0.0) {
                vec3 originView = (u_view * (u_model * vec4(a_inst3.xyz, 1.0))).xyz;
                if (length(originView) > u_grassFadeEnd)
                    gl_Position = vec4(0.0, 0.0, 0.0, 1.0);
            }
            gl_ClipDistance[0] = length(u_clipPlane.xyz) < 1e-6 ? 1.0 : dot(vec4(world.xyz, 1.0), u_clipPlane);
        }
        """;

    /**
     * Placed-static instancing variant: same instanced transform
     * (locs 7-10, divisor 1, then u_model) with no wind, stomp, or
     * fade displacement. World-space instance matrices come from
     * {@link io.github.jvmmw.render.CellSceneBuilder} batching.
     */
    public static final String VERT_INSTANCED_PLACED = """
        #version 330
        // World-mesh vertex, instanced (placed statics): per-instance
        // matrix at locations 7-10 (divisor 1), then the node transform.
        layout(location = 0) in vec3 a_pos;
        layout(location = 1) in vec3 a_normal;
        layout(location = 2) in vec2 a_uv;
        layout(location = 3) in vec4 a_color;
        layout(location = 7) in vec4 a_inst0;
        layout(location = 8) in vec4 a_inst1;
        layout(location = 9) in vec4 a_inst2;
        layout(location = 10) in vec4 a_inst3;
        uniform mat4 u_mvp;
        uniform mat4 u_model;
        uniform mat4 u_view;
        uniform vec4 u_clipPlane;
        out vec3 v_normal;
        out vec3 v_worldPos;
        out float v_viewZ;
        out float v_euclideanDepth;
        out vec2 v_uv;
        out vec4 v_color;
        void main() {
            v_uv = a_uv;
            v_color = a_color;
            mat4 inst = mat4(a_inst0, a_inst1, a_inst2, a_inst3);
            vec4 placed = inst * vec4(a_pos, 1.0);
            vec4 world = u_model * placed;
            v_worldPos = world.xyz;
            v_viewZ = (u_view * world).z;
            v_euclideanDepth = length((u_view * world).xyz);
            v_normal = mat3(u_model) * (mat3(inst) * a_normal);
            gl_Position = u_mvp * placed;
            gl_ClipDistance[0] = length(u_clipPlane.xyz) < 1e-6 ? 1.0 : dot(vec4(world.xyz, 1.0), u_clipPlane);
        }
        """;
}
