package io.github.jvmmw.render;

/**
 * Pure reflection-collection gate for groundcover (no GL), so the
 * decision is testable headless. {@link ForwardRenderer}'s collect walk
 * is the only caller site (integrator seam): it must skip a mesh in the
 * mirrored reflection pass exactly when this returns true.
 *
 * <p>Upstream parity (@ f4bec41): groundcover chunks carry only
 * {@code Mask_Groundcover} (groundcover.cpp:457, getNodeMask
 * groundcover.cpp:466-469), and the reflection camera's cull mask
 * (water.cpp:351, calcNodeMask water.cpp:383-399) adds that mask only
 * at reflection detail 5; the default detail is 2
 * (settings-default.cfg:674), so upstream groundcover does not reflect
 * by default. At the default this predicate reproduces today's
 * collect walk exactly (alpha bucket and every far chunk skipped);
 * raising the detail to 5 admits groundcover carriers and merged
 * groundcover only. Static far chunks stay skipped at every detail —
 * upstream tiers {@code Mask_Static} in from detail 2
 * (water.cpp:390-391), but this codebase's far chunks are the
 * merged-statics perf bucket; tiering them is a separate decision.
 * The alpha bucket (pass 2) likewise stays out at every detail.
 */
public final class GrassReflectionRules {
    /** Highest reflection detail (upstream clamps to [0, 5]). */
    public static final int MAX_REFLECTION_DETAIL = 5;
    /** Detail at which groundcover enters the reflection mask. */
    public static final int GROUNDCOVER_REFLECTION_DETAIL = 5;
    /** Upstream default reflection detail (settings-default.cfg:674 @ f4bec41). */
    public static final int DEFAULT_REFLECTION_DETAIL = 2;

    private GrassReflectionRules() {
    }

    /** Reflection detail clamped to [0, {@link #MAX_REFLECTION_DETAIL}]. */
    public static int clampReflectionDetail(int detail) {
        return Math.max(0, Math.min(MAX_REFLECTION_DETAIL, detail));
    }

    /**
     * True when the reflection collect walk must skip this mesh:
     * alpha-bucket meshes (pass 2) always; groundcover below
     * {@link #GROUNDCOVER_REFLECTION_DETAIL}; other far chunks always.
     * Terrain and plain opaque meshes always collect.
     */
    public static boolean shouldSkipInReflection(boolean farChunk, boolean groundcover,
            int meshPass, int reflectionDetail) {
        if (meshPass == 2) {
            return true;
        }
        if (groundcover) {
            return clampReflectionDetail(reflectionDetail) < GROUNDCOVER_REFLECTION_DETAIL;
        }
        return farChunk;
    }
}
