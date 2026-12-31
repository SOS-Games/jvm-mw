package io.github.jvmmw.render;

import com.badlogic.gdx.math.Matrix4;
import io.github.jvmmw.nif.SkinWeights;

import java.util.Map;

/**
 * Pure combining rules for GPU skinning uniforms: decides per tick
 * whether a mesh may take the GPU path and bakes final bone matrices
 * into a flat column-major array.
 *
 * <p>Layout contract (consumed by the shader worker): slot {@code b}
 * holds bone {@code b} in {@code NiSkinInstance.bones} order as 16
 * column-major floats (LibGDX {@link Matrix4#val} order), value
 * {@code skinT * (boneWorld * invBind)} — see
 * {@link SkinWeights#finalBoneMatrix}. Slots at or past the skin's bone
 * count hold identity. The array holds {@link #MAX_BONES} slots.
 *
 * <p>Missing-bone rule: {@code Skinning.apply} skips a bone absent from
 * the pose map, so its weight contributes nothing and the vertex
 * shrinks toward the skin origin. A uniform slot cannot reproduce that
 * per-vertex skip, so {@link #canGpuSkin} refuses the GPU path for the
 * whole mesh that tick (CPU fallback in the caller) whenever any named
 * bone is missing from the pose map. Bones with a null name key
 * (missing record at extraction) are not counted: extraction assigns
 * them no weights and the CPU path skips them too, so parity holds.
 */
public final class SkinBoneRules {
    /** Uniform bone slots; mirrors {@link MeshGpu#MAX_SKIN_BONES}. */
    public static final int MAX_BONES = MeshGpu.MAX_SKIN_BONES;
    /** Floats per bone matrix, column-major. */
    public static final int FLOATS_PER_BONE = 16;
    /** Total floats in a full bone uniform array (64 * 16). */
    public static final int MAX_FLOATS = MAX_BONES * FLOATS_PER_BONE;

    private static final Matrix4 SCRATCH = new Matrix4();

    private SkinBoneRules() {
    }

    /**
     * Named bones with no usable world in {@code boneWorld} this tick
     * (absent key or null value). Returns -1 when {@code weights} is null.
     */
    public static int missingBones(SkinWeights weights, Map<String, Matrix4> boneWorld) {
        if (weights == null) {
            return -1;
        }
        int missing = 0;
        for (int b = 0; b < weights.boneCount; b++) {
            String key = weights.boneNameKey(b);
            if (key == null) {
                continue;
            }
            if (boneWorld == null || boneWorld.get(key) == null) {
                missing++;
            }
        }
        return missing;
    }

    /**
     * True when this tick's pose may be fed to the GPU for this skin:
     * 1..{@link #MAX_BONES} bones and no named bone missing from the pose
     * map. Anything else takes the CPU path this tick.
     */
    public static boolean canGpuSkin(SkinWeights weights, Map<String, Matrix4> boneWorld) {
        return weights != null
            && weights.boneCount >= 1
            && weights.boneCount <= MAX_BONES
            && missingBones(weights, boneWorld) == 0;
    }

    /**
     * Bakes final bone matrices for {@code weights} into {@code out16}
     * (at least {@link #MAX_FLOATS} floats): slots below the bone count
     * get {@code skinT * (boneWorld * invBind)} in column-major order,
     * trailing slots get identity. Returns the bone count written.
     *
     * <p>Callers gate on {@link #canGpuSkin}; a named bone absent from
     * the map would bake to the bind pose ({@code skinT * invBind}),
     * which does not match the CPU skip. Throws
     * {@link IllegalArgumentException} for null arguments, a short
     * output array, or a skin over {@link #MAX_BONES} bones.
     */
    public static int bake(SkinWeights weights, Map<String, Matrix4> boneWorld, float[] out16) {
        return bake(weights, boneWorld, out16, null);
    }

    /** Bake with per-bone inverse-bind overrides (FP rebase); null array = standard. */
    public static int bake(SkinWeights weights, Map<String, Matrix4> boneWorld, float[] out16,
            Matrix4 pre, Matrix4[] invBindOverride) {
        return bake(weights, boneWorld, out16, pre, invBindOverride, null);
    }

    /** Bake with FP overrides and/or TP inverse-bind repairs; null arrays = standard. */
    public static int bake(SkinWeights weights, Map<String, Matrix4> boneWorld, float[] out16,
            Matrix4 pre, Matrix4[] invBindOverride, Matrix4[] invBindRepair) {
        if (weights == null || out16 == null || out16.length < MAX_FLOATS) {
            throw new IllegalArgumentException("weights and out16[" + MAX_FLOATS + "] required");
        }
        if (weights.boneCount > MAX_BONES) {
            throw new IllegalArgumentException(
                "boneCount " + weights.boneCount + " over cap " + MAX_BONES);
        }
        for (int b = 0; b < weights.boneCount; b++) {
            String key = weights.boneNameKey(b);
            Matrix4 world = key != null && boneWorld != null ? boneWorld.get(key) : null;
            weights.finalBoneMatrix(b, world, SCRATCH, pre, invBindOverride, invBindRepair);
            System.arraycopy(SCRATCH.val, 0, out16, b * FLOATS_PER_BONE, FLOATS_PER_BONE);
        }
        for (int b = weights.boneCount; b < MAX_BONES; b++) {
            int o = b * FLOATS_PER_BONE;
            for (int i = 0; i < FLOATS_PER_BONE; i++) {
                out16[o + i] = i == 0 || i == 5 || i == 10 || i == 15 ? 1f : 0f;
            }
        }
        return weights.boneCount;
    }

    /** Bake with an optional skin-to-skeleton pre-matrix applied left of skinT. */
    public static int bake(SkinWeights weights, Map<String, Matrix4> boneWorld, float[] out16,
            Matrix4 pre) {
        if (weights == null || out16 == null || out16.length < MAX_FLOATS) {
            throw new IllegalArgumentException("weights and out16[" + MAX_FLOATS + "] required");
        }
        if (weights.boneCount > MAX_BONES) {
            throw new IllegalArgumentException(
                "boneCount " + weights.boneCount + " over cap " + MAX_BONES);
        }
        for (int b = 0; b < weights.boneCount; b++) {
            String key = weights.boneNameKey(b);
            Matrix4 world = key != null && boneWorld != null ? boneWorld.get(key) : null;
            weights.finalBoneMatrix(b, world, SCRATCH, pre);
            System.arraycopy(SCRATCH.val, 0, out16, b * FLOATS_PER_BONE, FLOATS_PER_BONE);
        }
        for (int b = weights.boneCount; b < MAX_BONES; b++) {
            int o = b * FLOATS_PER_BONE;
            for (int i = 0; i < FLOATS_PER_BONE; i++) {
                out16[o + i] = i == 0 || i == 5 || i == 10 || i == 15 ? 1f : 0f;
            }
        }
        return weights.boneCount;
    }
}
