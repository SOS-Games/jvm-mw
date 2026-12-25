package io.github.jvmmw.render;

/**
 * Skip decisions for the two redraw passes, with no GL state. The
 * reflection pass re-draws the world into the water mirror and the
 * shadow pass re-draws casters into the sun depth map. Each decision
 * here is a proof: the pass or draw is skipped only when its output
 * provably cannot be sampled this frame. Anything uncertain fails
 * open and the caller draws as before.
 */
final class RedrawCull {

    private RedrawCull() {
    }

    /**
     * True when the reflection pass must run. The mirror is sampled
     * only by water fragments, so it is wasted when the scene has no
     * water, when the water plane misses the camera frustum, when the
     * eye is under the plane (the shader then samples refraction, not
     * the mirror), or when the surface is known to be hidden on
     * screen. {@code surfaceVisible} bundles the occlusion answer and
     * its short hold; while that answer is unknown or unsupported the
     * caller passes true and the mirror runs.
     */
    static boolean shouldRenderReflection(boolean hasWater, boolean planeInFrustum,
            boolean underwater, boolean surfaceVisible) {
        return hasWater && planeInFrustum && !underwater && surfaceVisible;
    }

    /**
     * True when a shadow caster draw can change the shadow depth.
     * A draw with no indices submits no triangles. A caster with no
     * usable box keeps drawing, matching the old always-draw path for
     * empty bounds. A valid box outside the shadow ortho volume is
     * clipped whole by the GPU, so its draw writes nothing.
     */
    static boolean casterKept(boolean boxValid, boolean overlapsShadowBox, int indexCount) {
        return indexCount > 0 && (!boxValid || overlapsShadowBox);
    }

    /**
     * True when the world AABB overlaps the shadow ortho box: the box
     * corners go through the light view matrix and the light-space
     * bounds must meet [-half, half] on x and y and [-far, -near] on
     * depth. Same corner math as the engine shadow-map box test;
     * RedrawCullTest pins the two together. A missing view keeps the
     * caster (fail open).
     */
    static boolean worldBoxInShadowView(float[] lightView16,
            float minX, float minY, float minZ, float maxX, float maxY, float maxZ,
            float half, float near, float far) {
        if (lightView16 == null || lightView16.length < 16) {
            return true;
        }
        float loX = Float.POSITIVE_INFINITY;
        float loY = Float.POSITIVE_INFINITY;
        float loZ = Float.POSITIVE_INFINITY;
        float hiX = Float.NEGATIVE_INFINITY;
        float hiY = Float.NEGATIVE_INFINITY;
        float hiZ = Float.NEGATIVE_INFINITY;
        for (int i = 0; i < 8; i++) {
            float x = (i & 1) == 0 ? minX : maxX;
            float y = (i & 2) == 0 ? minY : maxY;
            float z = (i & 4) == 0 ? minZ : maxZ;
            float tx = lightView16[0] * x + lightView16[4] * y + lightView16[8] * z + lightView16[12];
            float ty = lightView16[1] * x + lightView16[5] * y + lightView16[9] * z + lightView16[13];
            float tz = lightView16[2] * x + lightView16[6] * y + lightView16[10] * z + lightView16[14];
            if (tx < loX) {
                loX = tx;
            }
            if (ty < loY) {
                loY = ty;
            }
            if (tz < loZ) {
                loZ = tz;
            }
            if (tx > hiX) {
                hiX = tx;
            }
            if (ty > hiY) {
                hiY = ty;
            }
            if (tz > hiZ) {
                hiZ = tz;
            }
        }
        return hiX >= -half && loX <= half && hiY >= -half && loY <= half
            && hiZ >= -far && loZ <= -near;
    }
}
