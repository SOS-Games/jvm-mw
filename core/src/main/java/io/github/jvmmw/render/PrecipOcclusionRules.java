package io.github.jvmmw.render;

/**
 * Pure spawn-time precipitation occlusion predicate: the CPU
 * equivalent of OpenMW's depth-map pass
 * (precipitationocclusion.cpp:123-152, sky.cpp:290,455-459,
 * 712-742 @ f4bec41). Upstream renders scene depth from an
 * ortho camera above the camera's precip range looking down
 * (precipitationocclusion.cpp:128-151 @ f4bec41) and hides a
 * particle wherever geometry is above it in that column. Here
 * the check runs per spawn against the terrain height and the
 * first downward-ray hit in the particle's column instead.
 */
public final class PrecipOcclusionRules {
    /** A layer must sit more than this above the particle to hide it. */
    public static final float EPS = 0.01f;

    private PrecipOcclusionRules() {
    }

    /**
     * True when finite terrain or ray-hit geometry sits above
     * {@code z} by more than {@link #EPS}. A non-finite layer
     * height (NaN = missing/no hit) never occludes, and a
     * non-finite {@code z} fails open (visible).
     */
    public static boolean occluded(float terrainHeight, float rayHitHeight, float z) {
        return above(terrainHeight, z) || above(rayHitHeight, z);
    }

    private static boolean above(float layerHeight, float z) {
        return Float.isFinite(layerHeight) && Float.isFinite(z) && layerHeight > z + EPS;
    }
}
