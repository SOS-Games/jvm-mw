package io.github.jvmmw.render;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.math.collision.BoundingBox;
import com.badlogic.gdx.utils.BufferUtils;
import io.github.jvmmw.nif.SkinWeights;
import io.github.sosgames.engine.threed.VertexLayout;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.nio.ShortBuffer;

/**
 * GPU mesh the renderer actually draws: vertices, indices, and Morrowind
 * textures (base, dark, detail, glow).
 *
 * Chairs and trees share one copy. People and creatures each get their own
 * so idle animation can move vertices without changing the shared original.
 */
public final class MeshGpu {
    public static final int COLOR_NONE = 0;
    public static final int COLOR_EMISSION = 1;
    public static final int COLOR_AMB_DIFF = 2;

    /** Uniform bone array size for GPU skinning; skins over this keep the CPU path. */
    public static final int MAX_SKIN_BONES = 64;
    /**
     * Bone-index attribute location: vec4 float holding skin bone indices
     * (0..63, exact in float) in separate VBOs, so the interleaved layout
     * (locations 0-3, stride 12 floats) is untouched. Location 4 stays
     * unused, matching the current 0-3 shader inputs.
     */
    public static final int BONE_ATTRIB_LOCATION = 5;
    /** Bone-weight attribute location: vec4 float, renormalized per vertex. */
    public static final int WEIGHT_ATTRIB_LOCATION = 6;

    public final int vao;
    public final int vbo;
    public final int ebo;
    public final int indexCount;
    /** Retained CPU arrays (phase 67): far paging merges template geometry from these. */
    public final float[] verts;
    public final short[] indices;
    private final FloatBuffer scratch;
    private final int vertexBytes;

    public int baseTex;
    /** Second texture slot (sky moon circle mask on unit 1). */
    public int baseTex2;
    public int darkTex;
    public int detailTex;
    public int glowTex;
    public int baseWrapS = GL20.GL_REPEAT;
    public int baseWrapT = GL20.GL_REPEAT;
    public int darkWrapS = GL20.GL_REPEAT;
    public int darkWrapT = GL20.GL_REPEAT;
    public int detailWrapS = GL20.GL_REPEAT;
    public int detailWrapT = GL20.GL_REPEAT;
    public int glowWrapS = GL20.GL_REPEAT;
    public int glowWrapT = GL20.GL_REPEAT;
    public boolean useDark;
    public boolean useDetail;
    public boolean useGlow;

    public final float[] ambient = {1, 1, 1};
    public final float[] diffuse = {1, 1, 1};
    public final float[] emissive = {0, 0, 0};
    public float matAlpha = 1f;
    public int colorMode = COLOR_NONE;

    public boolean alphaBlend;
    public boolean alphaTest;
    public boolean terrainPass;
    public boolean useBlendMap;
    public int blendMapTex;
    /** Merged land draw (phase 65): shader blends up to 8 layers by packed weights in one draw. */
    public boolean landBlend;
    /** Second merged chunk of a tile: adds onto the first chunk with ONE, ONE blending. */
    public boolean landAdditive;
    /** Merged far chunk mesh (phase 67): skipped by the water reflection (phase 69). */
    public boolean farChunk;
    /** Land detail class (debug isolation and land.tiles dump): coarse stride-4 mesh. */
    public boolean landCoarse;
    /** Land detail tier ({@link LandMesh.Tier} ordinal): 0 fine, 1 coarse-4, 2 coarse-8; 0 on non-land meshes. */
    public int landTier;
    /** Land tile grid key ({@link LandMesh} {@code gridKey}) for terrainPass meshes; 0 otherwise. */
    public long landTileKey;
    /** Merged groundcover mesh (batch next25): forced cutout material, no shadow casting, distance-capped in the renderer. */
    public boolean groundcover;
    /** Instanced grass batch carrier (Batch AH): when set and the renderer
     *  gate passes, this mesh draws instanced from the batch VAO instead of
     *  its own (template) VAO; localMin/localMax hold the placed union. */
    public GrassInstancedMesh grass;

    /** Horizon culling hysteresis state: true while the last test blocked this mesh. */
    public boolean horizonBlocked;

    /** Frame counter value at the last main-pass draw; the F3 actor list reads staleness from it. */
    public int drawStamp;

    /** Monotonic frame counter stamped by the renderer. */
    public static int drawClock;

    /** Consecutive blocked tests while waiting out the cull debounce. */
    public short horizonBlockedFrames;
    /** Layer texture ids for {@link #landBlend}, sampler array slots 0..n-1. */
    public int[] landLayerTex;
    /** RGBA weight textures for {@link #landBlend}: layers 0-3 and 4-7 of the chunk. */
    public int landWeight0;
    public int landWeight1;
    public int blendMapWrapS = GL20.GL_CLAMP_TO_EDGE;
    public int blendMapWrapT = GL20.GL_CLAMP_TO_EDGE;
    public float uvScale = 1f;
    public boolean noSorter;
    public int blendSrc = GL20.GL_SRC_ALPHA;
    public int blendDst = GL20.GL_ONE_MINUS_SRC_ALPHA;
    public int alphaFunc = 3;
    public float alphaRef = 0.5f;
    public boolean depthTest = true;
    public boolean depthWrite = true;
    public int depthFunc = GL20.GL_GEQUAL;
    public boolean cull = true;
    public int primitive = GL20.GL_TRIANGLES;
    public boolean waterShader;
    public boolean skyShader;
    public int skyPass;

    public int textureId;

    /**
     * Morph targets retained from NiMorphData (batch next23
     * slice 4), or null when this mesh never morphs. Each entry is
     * one morph's vertex positions (3 floats per vertex: absolute
     * positions, or deltas when {@link #morphRelative}). Keyframe
     * weights come from the container kf tracks, sampled per frame.
     */
    public java.util.List<float[]> morphTargets;
    /** Per-morph weight keyframes, parallel to {@link #morphTargets}. */
    public java.util.List<io.github.jvmmw.nif.NifKeyMap> morphKeyFrames;
    public boolean morphRelative;

    /**
     * NiFlipController diffuse swap (batch BJ W2), or nulls when this
     * mesh never flips: {@link #flipTex} holds the resolved source
     * texture ids in source order (empty sources skipped, as
     * upstream), {@link #flip} the retained controller driving
     * {@link FlipTextureRules}, {@link #flipInterp} its float
     * interpolator keys for the delta==0 branch (null at VER_MW,
     * where the link is absent). Read-only after build; shared by
     * {@link #dynamicCopy()} like the morph arrays. The renderer
     * repoints {@link #baseTex} per frame from these; absent flip
     * data keeps the bind-time texture byte-identical.
     */
    public int[] flipTex;
    public io.github.jvmmw.nif.NifFile.FlipControllerStub flip;
    public io.github.jvmmw.nif.NifKeyMap flipInterp;

    /** GPU skinning bone-index VBO (location 5), or 0 when this mesh has no skin bones. */
    public int boneBuffer;
    /** GPU skinning bone-weight VBO (location 6), or 0 when this mesh has no skin bones. */
    public int boneWeightBuffer;
    /** Retained extraction for the bone-matrix combiner; null on the CPU skinning path. */
    public SkinWeights skinWeights;
    /** Retained CPU copies of the uploaded bone arrays, or null. */
    public float[] skinBoneIndices;
    public float[] skinBoneWeights;
    private int skinBoneCount;

    public final float[] localMin = {Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY};
    public final float[] localMax = {Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY};
    // Thread-local: parallel collect/refresh workers expand boxes for shared templates concurrently.
    private static final ThreadLocal<Vector3> corner = ThreadLocal.withInitial(Vector3::new);
    static final VertexLayout LAYOUT = VertexLayout.POSITION_NORMAL_UV_COLOR;
    static final int STRIDE_FLOATS = LAYOUT.strideFloats();
    static final int COLOR_OFFSET = LAYOUT.offsetOf("color");

    public MeshGpu(float[] interleaved, short[] indices) {
        this(interleaved, indices, false);
    }

    public MeshGpu(float[] interleaved, short[] indices, boolean dynamic) {
        drawStamp = drawClock;
        this.verts = interleaved;
        this.indices = indices;
        indexCount = indices.length;
        for (int i = 0; i + 2 < interleaved.length; i += STRIDE_FLOATS) {
            localMin[0] = Math.min(localMin[0], interleaved[i]);
            localMin[1] = Math.min(localMin[1], interleaved[i + 1]);
            localMin[2] = Math.min(localMin[2], interleaved[i + 2]);
            localMax[0] = Math.max(localMax[0], interleaved[i]);
            localMax[1] = Math.max(localMax[1], interleaved[i + 1]);
            localMax[2] = Math.max(localMax[2], interleaved[i + 2]);
        }
        FloatBuffer fb = ByteBuffer.allocateDirect(interleaved.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        fb.put(interleaved).flip();
        scratch = fb;
        vertexBytes = interleaved.length * 4;
        ShortBuffer sb = ByteBuffer.allocateDirect(indices.length * 2).order(ByteOrder.nativeOrder()).asShortBuffer();
        sb.put(indices).flip();

        IntBuffer ids = BufferUtils.newIntBuffer(1);
        Gdx.gl30.glGenVertexArrays(1, ids);
        vao = ids.get(0);
        ids.clear();
        Gdx.gl.glGenBuffers(1, ids);
        vbo = ids.get(0);
        ids.clear();
        Gdx.gl.glGenBuffers(1, ids);
        ebo = ids.get(0);

        Gdx.gl30.glBindVertexArray(vao);
        Gdx.gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, vbo);
        int usage = dynamic ? GL20.GL_DYNAMIC_DRAW : GL20.GL_STATIC_DRAW;
        Gdx.gl.glBufferData(GL20.GL_ARRAY_BUFFER, vertexBytes, fb, usage);
        Gdx.gl.glBindBuffer(GL20.GL_ELEMENT_ARRAY_BUFFER, ebo);
        Gdx.gl.glBufferData(GL20.GL_ELEMENT_ARRAY_BUFFER, indices.length * 2, sb, GL20.GL_STATIC_DRAW);

        int stride = STRIDE_FLOATS * 4;
        Gdx.gl.glEnableVertexAttribArray(0);
        Gdx.gl.glVertexAttribPointer(0, LAYOUT.componentsOf("position"), GL20.GL_FLOAT, false, stride,
            LAYOUT.offsetOf("position") * 4);
        Gdx.gl.glEnableVertexAttribArray(1);
        Gdx.gl.glVertexAttribPointer(1, LAYOUT.componentsOf("normal"), GL20.GL_FLOAT, false, stride,
            LAYOUT.offsetOf("normal") * 4);
        Gdx.gl.glEnableVertexAttribArray(2);
        Gdx.gl.glVertexAttribPointer(2, LAYOUT.componentsOf("uv"), GL20.GL_FLOAT, false, stride,
            LAYOUT.offsetOf("uv") * 4);
        Gdx.gl.glEnableVertexAttribArray(3);
        Gdx.gl.glVertexAttribPointer(3, LAYOUT.componentsOf("color"), GL20.GL_FLOAT, false, stride,
            LAYOUT.offsetOf("color") * 4);

        Gdx.gl30.glBindVertexArray(0);
        Gdx.gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, 0);
        Gdx.gl.glBindBuffer(GL20.GL_ELEMENT_ARRAY_BUFFER, 0);
    }

    /**
     * OpenMW {@code ModVertexAlphaVisitor} Atmosphere: cylinder verts alternate
     * {@code (i % 2) ? 0 : 1} so the bottom row fades at the horizon.
     */
    public void applyAtmosphereVertexAlpha() {
        int n = vertexBytes / (STRIDE_FLOATS * 4);
        for (int i = 0; i < n; i++) {
            int o = i * STRIDE_FLOATS;
            scratch.put(o + COLOR_OFFSET, 0f);
            scratch.put(o + COLOR_OFFSET + 1, 0f);
            scratch.put(o + COLOR_OFFSET + 2, 0f);
            scratch.put(o + COLOR_OFFSET + 3, (i % 2) != 0 ? 0f : 1f);
        }
        scratch.position(0);
        scratch.limit(n * STRIDE_FLOATS);
        Gdx.gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, vbo);
        Gdx.gl.glBufferSubData(GL20.GL_ARRAY_BUFFER, 0, vertexBytes, scratch);
        Gdx.gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, 0);
    }

    /**
     * OpenMW {@code ModVertexAlphaVisitor} Clouds: 65-vert cylinder, bottom row
     * alpha 0, second row {@code 0.25098}, the rest 1.
     */
    public void applyCloudsVertexAlpha() {
        int n = vertexBytes / (STRIDE_FLOATS * 4);
        for (int i = 0; i < n; i++) {
            float alpha = 1f;
            if (i >= 49 && i <= 64) {
                alpha = 0f;
            } else if (i >= 33 && i <= 48) {
                alpha = 0.25098f;
            }
            int o = i * STRIDE_FLOATS;
            scratch.put(o + COLOR_OFFSET, 0f);
            scratch.put(o + COLOR_OFFSET + 1, 0f);
            scratch.put(o + COLOR_OFFSET + 2, 0f);
            scratch.put(o + COLOR_OFFSET + 3, alpha);
        }
        scratch.position(0);
        scratch.limit(n * STRIDE_FLOATS);
        Gdx.gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, vbo);
        Gdx.gl.glBufferSubData(GL20.GL_ARRAY_BUFFER, 0, vertexBytes, scratch);
        Gdx.gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, 0);
    }

    /**
     * OpenMW {@code ModVertexAlphaVisitor} Stars: keep vertices whose original
     * colour.x is 1, fade the rest.
     */
    public void applyStarsVertexAlpha() {
        int n = vertexBytes / (STRIDE_FLOATS * 4);
        for (int i = 0; i < n; i++) {
            int o = i * STRIDE_FLOATS;
            float alpha = scratch.get(o + COLOR_OFFSET) == 1f ? 1f : 0f;
            scratch.put(o + COLOR_OFFSET, 0f);
            scratch.put(o + COLOR_OFFSET + 1, 0f);
            scratch.put(o + COLOR_OFFSET + 2, 0f);
            scratch.put(o + COLOR_OFFSET + 3, alpha);
        }
        scratch.position(0);
        scratch.limit(n * STRIDE_FLOATS);
        Gdx.gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, vbo);
        Gdx.gl.glBufferSubData(GL20.GL_ARRAY_BUFFER, 0, vertexBytes, scratch);
        Gdx.gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, 0);
    }

    public void updateVertices(float[] interleaved) {
        scratch.clear();
        scratch.put(interleaved).flip();
        Gdx.gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, vbo);
        Gdx.gl.glBufferSubData(GL20.GL_ARRAY_BUFFER, 0, vertexBytes, scratch);
        Gdx.gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, 0);
        localMin[0] = localMin[1] = localMin[2] = Float.POSITIVE_INFINITY;
        localMax[0] = localMax[1] = localMax[2] = Float.NEGATIVE_INFINITY;
        for (int i = 0; i + 2 < interleaved.length; i += STRIDE_FLOATS) {
            localMin[0] = Math.min(localMin[0], interleaved[i]);
            localMin[1] = Math.min(localMin[1], interleaved[i + 1]);
            localMin[2] = Math.min(localMin[2], interleaved[i + 2]);
            localMax[0] = Math.max(localMax[0], interleaved[i]);
            localMax[1] = Math.max(localMax[1], interleaved[i + 1]);
            localMax[2] = Math.max(localMax[2], interleaved[i + 2]);
        }
    }

    /** True when bone buffers are uploaded and the GPU skinning path may draw this mesh. */
    public boolean hasSkinBones() {
        return boneBuffer != 0 && boneWeightBuffer != 0;
    }

    /** Bones in the attached skin (0 when never attached); over-cap skins report their true count. */
    public int boneCount() {
        return skinBoneCount;
    }

    /**
     * Pure attach gate (headless-testable): bone buffers are uploaded only
     * for 1..64-bone skins whose arrays hold four floats per vertex.
     */
    static boolean skinBuffersAllowed(int boneCount, int vertexCount,
            float[] boneIndices, float[] boneWeights) {
        return boneCount >= 1 && boneCount <= MAX_SKIN_BONES && vertexCount > 0
            && boneIndices != null && boneWeights != null
            && boneIndices.length == vertexCount * 4 && boneWeights.length == vertexCount * 4;
    }

    /**
     * Uploads bone index/weight VBOs at locations 5 and 6 (vec4 float,
     * 16-byte stride) into this mesh's VAO. Float indices keep one
     * attribute format across skinned and rigid meshes; the interleaved
     * vertex buffer (locations 0-3) is not touched, so meshes without skin
     * bones keep a bit-identical layout. Call at build time, before the
     * first draw. Returns false — leaving the CPU path in charge — for
     * null weights, skins over {@link #MAX_SKIN_BONES} bones, or arrays
     * that do not hold four floats per vertex.
     */
    public boolean setSkinBones(SkinWeights weights) {
        if (weights == null) {
            skinBoneCount = 0;
            return false;
        }
        skinBoneCount = weights.boneCount;
        int vertexCount = verts.length / STRIDE_FLOATS;
        if (!skinBuffersAllowed(weights.boneCount, vertexCount,
                weights.boneIndices, weights.boneWeights)) {
            skinWeights = null;
            skinBoneIndices = null;
            skinBoneWeights = null;
            return false;
        }
        deleteSkinBuffers();
        IntBuffer ids = BufferUtils.newIntBuffer(1);
        Gdx.gl.glGenBuffers(1, ids);
        boneBuffer = ids.get(0);
        ids.clear();
        Gdx.gl.glGenBuffers(1, ids);
        boneWeightBuffer = ids.get(0);

        FloatBuffer indexBuf = ByteBuffer.allocateDirect(weights.boneIndices.length * 4)
            .order(ByteOrder.nativeOrder()).asFloatBuffer();
        indexBuf.put(weights.boneIndices).flip();
        FloatBuffer weightBuf = ByteBuffer.allocateDirect(weights.boneWeights.length * 4)
            .order(ByteOrder.nativeOrder()).asFloatBuffer();
        weightBuf.put(weights.boneWeights).flip();

        Gdx.gl30.glBindVertexArray(vao);
        Gdx.gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, boneBuffer);
        Gdx.gl.glBufferData(GL20.GL_ARRAY_BUFFER, weights.boneIndices.length * 4,
            indexBuf, GL20.GL_STATIC_DRAW);
        Gdx.gl.glEnableVertexAttribArray(BONE_ATTRIB_LOCATION);
        Gdx.gl.glVertexAttribPointer(BONE_ATTRIB_LOCATION, 4, GL20.GL_FLOAT, false, 16, 0);
        Gdx.gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, boneWeightBuffer);
        Gdx.gl.glBufferData(GL20.GL_ARRAY_BUFFER, weights.boneWeights.length * 4,
            weightBuf, GL20.GL_STATIC_DRAW);
        Gdx.gl.glEnableVertexAttribArray(WEIGHT_ATTRIB_LOCATION);
        Gdx.gl.glVertexAttribPointer(WEIGHT_ATTRIB_LOCATION, 4, GL20.GL_FLOAT, false, 16, 0);
        Gdx.gl30.glBindVertexArray(0);
        Gdx.gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, 0);

        skinWeights = weights;
        skinBoneIndices = weights.boneIndices;
        skinBoneWeights = weights.boneWeights;
        return true;
    }

    private void deleteSkinBuffers() {
        if (boneBuffer == 0 && boneWeightBuffer == 0) {
            return;
        }
        IntBuffer ids = BufferUtils.newIntBuffer(1);
        if (boneBuffer != 0) {
            ids.put(0, boneBuffer);
            Gdx.gl.glDeleteBuffers(1, ids);
            boneBuffer = 0;
        }
        if (boneWeightBuffer != 0) {
            ids.put(0, boneWeightBuffer);
            Gdx.gl.glDeleteBuffers(1, ids);
            boneWeightBuffer = 0;
        }
    }

    /**
     * Per-placement dynamic copy for morph containers (batch next23
     * slice 4): own vertex buffer (template verts copied), shared
     * index buffer and morph target arrays (read-only after build).
     * Caller disposes.
     */
    public MeshGpu dynamicCopy() {
        MeshGpu copy = new MeshGpu(java.util.Arrays.copyOf(verts, verts.length), indices, true);
        copy.baseTex = baseTex;
        copy.baseTex2 = baseTex2;
        copy.baseWrapS = baseWrapS;
        copy.baseWrapT = baseWrapT;
        copy.darkTex = darkTex;
        copy.darkWrapS = darkWrapS;
        copy.darkWrapT = darkWrapT;
        copy.detailTex = detailTex;
        copy.detailWrapS = detailWrapS;
        copy.detailWrapT = detailWrapT;
        copy.glowTex = glowTex;
        copy.glowWrapS = glowWrapS;
        copy.glowWrapT = glowWrapT;
        copy.useDark = useDark;
        copy.useDetail = useDetail;
        copy.useGlow = useGlow;
        System.arraycopy(ambient, 0, copy.ambient, 0, 3);
        System.arraycopy(diffuse, 0, copy.diffuse, 0, 3);
        System.arraycopy(emissive, 0, copy.emissive, 0, 3);
        copy.matAlpha = matAlpha;
        copy.colorMode = colorMode;
        copy.alphaBlend = alphaBlend;
        copy.alphaTest = alphaTest;
        copy.groundcover = groundcover;
        copy.useBlendMap = useBlendMap;
        copy.blendMapTex = blendMapTex;
        copy.landLayerTex = landLayerTex;
        copy.landWeight0 = landWeight0;
        copy.landWeight1 = landWeight1;
        copy.blendMapWrapS = blendMapWrapS;
        copy.blendMapWrapT = blendMapWrapT;
        copy.uvScale = uvScale;
        copy.noSorter = noSorter;
        copy.blendSrc = blendSrc;
        copy.blendDst = blendDst;
        copy.alphaFunc = alphaFunc;
        copy.alphaRef = alphaRef;
        copy.depthTest = depthTest;
        copy.depthWrite = depthWrite;
        copy.depthFunc = depthFunc;
        copy.cull = cull;
        copy.primitive = primitive;
        copy.textureId = textureId;
        copy.morphTargets = morphTargets;
        copy.morphKeyFrames = morphKeyFrames;
        copy.morphRelative = morphRelative;
        copy.flipTex = flipTex;
        copy.flip = flip;
        copy.flipInterp = flipInterp;
        if (skinWeights != null) {
            copy.setSkinBones(skinWeights);
        } else {
            copy.skinBoneCount = skinBoneCount;
        }
        return copy;
    }

    public void expandWorldAabb(Matrix4 world, BoundingBox box) {
        if (localMin[0] > localMax[0]) {
            return;
        }
        Vector3 c = corner.get();
        for (int x = 0; x < 2; x++) {
            for (int y = 0; y < 2; y++) {
                for (int z = 0; z < 2; z++) {
                    c.set(
                        x == 0 ? localMin[0] : localMax[0],
                        y == 0 ? localMin[1] : localMax[1],
                        z == 0 ? localMin[2] : localMax[2]);
                    c.mul(world);
                    box.ext(c);
                }
            }
        }
    }

    public void dispose() {
        IntBuffer ids = BufferUtils.newIntBuffer(1);
        ids.put(0, vao);
        Gdx.gl30.glDeleteVertexArrays(1, ids);
        ids.put(0, vbo);
        Gdx.gl.glDeleteBuffers(1, ids);
        ids.put(0, ebo);
        Gdx.gl.glDeleteBuffers(1, ids);
        deleteSkinBuffers();
    }
}
