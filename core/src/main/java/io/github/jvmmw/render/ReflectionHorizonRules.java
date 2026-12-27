package io.github.jvmmw.render;

/**
 * Pure horizon-culling predicate for the water-mirror (reflection)
 * pass (docs/fps-improvement.md lever 5), so the decision is testable
 * headless. {@link ForwardRenderer#frustumCulled} is the only caller
 * site (integrator seam): with {@code DebugVars.reflectionHorizon}
 * off it must not call this at all, reproducing the pre-lever walk
 * exactly (horizon culling was main-view only).
 *
 * <p>Why the real eye and real box decide the mirrored test: the
 * mirror renders the whole scene reflected over the water plane
 * (eye, targets, and the terrain solid all map through
 * {@code y -> 2*HEIGHT - y}), and reflection through a plane is an
 * isometry preserving segments, so a mirrored sight line meets the
 * mirrored terrain solid exactly when the real sight line meets the
 * real solid. The margins cancel the same way: mirrored blocking
 * {@code terrain' < sightY' - margin} unfolds to the real
 * {@code terrain > sightY + margin}. So un-mirroring the cull box
 * and testing the real eye against real terrain heights decides
 * mirrored visibility. Testing the mirrored eye-to-box-top line
 * against real heights instead would be wrong (covered in tests).
 *
 * <p>Point selection mirrors {@code ForwardRenderer.horizonBlockedMesh}
 * (nearest top-face point first, then the four top corners and the
 * top center, AND). No debounce/latch state is touched here: the
 * main view's 12-frame hysteresis keeps its own bookkeeping, and
 * the reflection pass culls only past the same +384 block margin
 * the main view uses for a fresh block.
 */
public final class ReflectionHorizonRules {
    /** Block margin of the main-view horizon test (fresh-block band). */
    public static final float BLOCK_MARGIN = 384f;

    private ReflectionHorizonRules() {
    }

    /** Reflect a Y coordinate over the water plane. Its own inverse. */
    public static float mirrorY(float y, float waterHeight) {
        return 2f * waterHeight - y;
    }

    /**
     * True when terrain rises more than {@code margin} over every
     * top-face sight line from the eye to this (real) box. A null
     * lighting or an absent grid never blocks (fail-open).
     */
    public static boolean allTopPointsBlocked(CellLighting lighting,
            float eyeX, float eyeY, float eyeZ,
            float minX, float minY, float minZ,
            float maxX, float maxY, float maxZ,
            float margin) {
        if (lighting == null || lighting.horizonHeights == null) {
            return false;
        }
        float topY = maxY;
        float tx = Math.max(minX, Math.min(eyeX, maxX));
        float tz = Math.max(minZ, Math.min(eyeZ, maxZ));
        if (!lighting.horizonBlocked(eyeX, eyeY, eyeZ, tx, topY, tz, margin)) {
            return false;
        }
        float cx = (minX + maxX) * 0.5f;
        float cz = (minZ + maxZ) * 0.5f;
        return lighting.horizonBlocked(eyeX, eyeY, eyeZ, minX, topY, minZ, margin)
            && lighting.horizonBlocked(eyeX, eyeY, eyeZ, minX, topY, maxZ, margin)
            && lighting.horizonBlocked(eyeX, eyeY, eyeZ, maxX, topY, minZ, margin)
            && lighting.horizonBlocked(eyeX, eyeY, eyeZ, maxX, topY, maxZ, margin)
            && lighting.horizonBlocked(eyeX, eyeY, eyeZ, cx, topY, cz, margin);
    }

    /**
     * Same decision for a box already mirrored over the water plane
     * (the reflection walk's cull box): un-mirror the Y bounds and
     * test the real eye against the real box. X/Z are unchanged by
     * the mirror. The eye must be the real camera position.
     */
    public static boolean mirroredBoxBlocked(CellLighting lighting,
            float eyeX, float eyeY, float eyeZ,
            float mirroredMinX, float mirroredMinY, float mirroredMinZ,
            float mirroredMaxX, float mirroredMaxY, float mirroredMaxZ,
            float waterHeight, float margin) {
        float realMinY = mirrorY(mirroredMaxY, waterHeight);
        float realMaxY = mirrorY(mirroredMinY, waterHeight);
        return allTopPointsBlocked(lighting, eyeX, eyeY, eyeZ,
            mirroredMinX, realMinY, mirroredMinZ,
            mirroredMaxX, realMaxY, mirroredMaxZ, margin);
    }
}
