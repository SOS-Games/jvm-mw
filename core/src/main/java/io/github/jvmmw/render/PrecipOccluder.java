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
 * step active flag). Upstream needs no retest cadence: its
 * depth pass re-renders every frame (sky.cpp:575 @ f4bec41)
 * and the shader discards per fragment (objects.frag:120,
 * lib/particle/occlusion.glsl:4-13 @ f4bec41), so a particle
 * vanishing under a roof mid-flight is hidden the same frame.
 * The CPU form instead retests live particles in the emitters
 * (see {@link #retestDue} and {@link Retester}): on entering a
 * new {@link #RETEST_CELL} column, or every
 * {@link #RETEST_INTERVAL_FRAMES} frames, at most
 * {@link #RETEST_BUDGET_PER_FRAME} retests per emitter per
 * frame, hiding particles found occluded. Hidden particles
 * keep falling (ageing and wrapping) exactly like upstream's
 * discarded-but-alive particles, so a later retest that finds
 * them uncovered shows the same particle again with no
 * respawn. With no occluder installed (the precipOcclusion
 * gate off) emitters skip the retest entirely and keep the
 * spawn-only path.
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

    /** XZ column size for the live-particle retest trigger, in TES units. */
    public static final float RETEST_CELL = 256f;
    /** Frames between forced retests of a live particle in an unchanged column. */
    public static final int RETEST_INTERVAL_FRAMES = 30;
    /** Max live-particle retests per emitter per frame (round-robin). */
    public static final int RETEST_BUDGET_PER_FRAME = 192;

    /** Packed XZ column of {@code (tesX, tesY)} at {@link #RETEST_CELL} resolution. */
    public static long cellKey(float tesX, float tesY) {
        long cx = (long) Math.floor(tesX / RETEST_CELL);
        long cy = (long) Math.floor(tesY / RETEST_CELL);
        return (cx << 32) | (cy & 0xffffffffL);
    }

    /**
     * True when a live particle stamped at {@code lastCell}/{@code lastFrame}
     * must be retested at {@code (tesX, tesY)} on {@code frame}: its column
     * changed, or {@link #RETEST_INTERVAL_FRAMES} frames passed in-column
     * (covers world changes under a stationary particle). Pure: the caller
     * stamps {@link #cellKey} and the frame after any retest, visible or
     * occluded, so a hidden particle is next due on its next column change
     * or interval elapse.
     */
    public static boolean retestDue(long lastCell, int lastFrame, float tesX, float tesY, int frame) {
        if (cellKey(tesX, tesY) != lastCell) {
            return true;
        }
        return frame - lastFrame >= RETEST_INTERVAL_FRAMES;
    }

    /**
     * Round-robin retest admission for one emitter: each frame examines
     * slots starting where the last frame stopped and admits at most
     * {@code budget} actual retests, so a camera teleport (every live
     * particle due at once) spreads the raycasts over several frames
     * instead of stalling one. One instance per emitter; state lives
     * with the emitter, not the (per-cell, per-frame swapped) occluder.
     */
    public static final class Retester {
        private final int budget;
        private int cursor;
        private int start;
        private int examined;
        private int admitted;
        private int slotCount;

        public Retester() {
            this(RETEST_BUDGET_PER_FRAME);
        }

        public Retester(int budget) {
            this.budget = budget > 0 ? budget : RETEST_BUDGET_PER_FRAME;
        }

        /** Starts a frame's sweep over {@code slotCount} slots at the round-robin cursor. */
        public void beginFrame(int slotCount) {
            this.slotCount = slotCount;
            this.start = slotCount > 0 ? Math.floorMod(cursor, slotCount) : 0;
            this.examined = 0;
            this.admitted = 0;
        }

        /** Next slot to consider this frame, or -1 when the sweep is done or the budget is spent. */
        public int nextCandidate() {
            if (slotCount <= 0 || examined >= slotCount || admitted >= budget) {
                return -1;
            }
            int slot = start + examined;
            if (slot >= slotCount) {
                slot -= slotCount;
            }
            examined++;
            return slot;
        }

        /** Records one performed retest against this frame's budget. */
        public void admit() {
            admitted++;
        }

        /** Ends the sweep; the next frame resumes after the last examined slot. */
        public void endFrame() {
            cursor = slotCount > 0 ? start + examined : 0;
        }

        /** Retests admitted so far this frame. */
        public int admitted() {
            return admitted;
        }

        /** Slots considered so far this frame. */
        public int examined() {
            return examined;
        }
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
