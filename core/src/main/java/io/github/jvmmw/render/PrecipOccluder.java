package io.github.jvmmw.render;

import io.github.jvmmw.esm.LandRecord;

import java.util.List;
import java.util.Map;

/**
 * Spawn-time precipitation occluder in TES coordinates
 * (x, y, z-up), mirroring OpenMW's precip depth pass
 * (precipitationocclusion.cpp:123-152 @ f4bec41) with the
 * owner-chosen CPU substitute: instead of an ortho depth
 * render above the camera precip range
 * (precipitationocclusion.cpp:128-151 @ f4bec41), each spawn
 * is tested against the terrain height in its column and a
 * downward {@link BulletWorld} ray from {@code z + range}.
 * {@link PrecipOcclusionRules} decides; NaN/missing layers
 * never occlude and every failure fails open (visible), so
 * with no Bullet world and no lands this always returns
 * false. Interior gating stays the caller's (the emitters'
 * step active flag); particles already falling are not
 * retested when they drift under a roof — the documented
 * remainder of the spawn-time test.
 *
 * <p>Per-cell use: build from the cell's lands with
 * {@link #fromLands} at cell load and hand to the emitters
 * via their {@code setOccluder} setters.
 */
public final class PrecipOccluder {

    /** Terrain height at TES (x, y); NaN when unknown there. */
    @FunctionalInterface
    public interface HeightAt {
        float heightAt(float tesX, float tesY);
    }

    /** First hit TES z of a downward ray at (tesX, tesY) cast from fromZ; NaN when nothing is hit. */
    @FunctionalInterface
    public interface RayDown {
        float rayDown(float tesX, float tesY, float fromZ);
    }

    /** Default ray origin height above the particle (the BulletWorld ray reach). */
    public static final float DEFAULT_RANGE = 8192f;

    private final HeightAt heights;
    private final RayDown rays;
    private final float range;

    /** No terrain layer; the Bullet ray only (never occludes while no world is alive). */
    public PrecipOccluder() {
        this(null, BulletWorld::rayDownTes, DEFAULT_RANGE);
    }

    /** Terrain layer plus the Bullet ray. */
    public PrecipOccluder(HeightAt heights) {
        this(heights, BulletWorld::rayDownTes, DEFAULT_RANGE);
    }

    /** Both layers injected (tests, alternate worlds). */
    public PrecipOccluder(HeightAt heights, RayDown rays) {
        this(heights, rays, DEFAULT_RANGE);
    }

    public PrecipOccluder(HeightAt heights, RayDown rays, float range) {
        this.heights = heights;
        this.rays = rays;
        this.range = Float.isFinite(range) && range > 0f ? range : DEFAULT_RANGE;
    }

    /** Per-cell occluder over the cell's lands; the index is built once here. */
    public static PrecipOccluder fromLands(List<LandRecord> lands) {
        Map<Long, LandRecord> byGrid = LandMesh.indexLands(lands);
        return new PrecipOccluder((tesX, tesY) -> LandMesh.heightAtTes(byGrid, tesX, tesY));
    }

    /** Ray origin height above the particle this occluder casts from. */
    public float range() {
        return range;
    }

    /**
     * True when terrain or ray-hit geometry is above the spawn
     * at TES {@code (tesX, tesY, tesZ)}. Fails open (false) on
     * any missing data or supplier failure.
     */
    public boolean occluded(float tesX, float tesY, float tesZ) {
        try {
            float terrain = heights != null ? heights.heightAt(tesX, tesY) : Float.NaN;
            float ray = rays != null ? rays.rayDown(tesX, tesY, tesZ + range) : Float.NaN;
            return PrecipOcclusionRules.occluded(terrain, ray, tesZ);
        } catch (RuntimeException e) {
            return false;
        }
    }
}
