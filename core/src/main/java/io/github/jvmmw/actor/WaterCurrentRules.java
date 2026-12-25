package io.github.jvmmw.actor;

/**
 * Water-current composition for swimmers, pure and headless. This is
 * a seam, not a port: no upstream body defines a water current.
 * OpenMW swim velocity is the rotated actor movement alone
 * (movementsolver.cpp:161-166 @ f4bec41, below the swim level or
 * flying; :157-160 the inert float-up), the physics frame carries
 * only the scalar water level (physicssystem.cpp:662-668,889-895
 * @ f4bec41, mSwimLevel derived from it), and the world water
 * queries are level comparisons (worldimp.cpp:2100-2103,2124-2134
 * @ f4bec41). Cell data holds a water level and ambient lighting
 * only (loadcell.hpp:103-107,133-134 AMBIstruct plus mWater;
 * loadcell.cpp:140-163 @ f4bec41 INTV/WHGT level, AMBI ambient),
 * and a region holds weather chances, map color, and sounds
 * (loadregn.hpp:21-58 @ f4bec41) — no velocity field anywhere.
 * The closest environmental force upstream is the storm-wind
 * multiplier (movementsolver.cpp:178-185 @ f4bec41), which scales
 * velocity along its own direction in storms on land and water
 * alike; it is not a water current and is not adopted here.
 *
 * <p>So the current vector is caller-supplied and defaults to
 * {@link Current#ZERO}, which makes composition today's swim
 * velocity bit-exact. A future source (script, debug, or mod
 * data) supplies units-per-second components in the caller's
 * frame; at the JvmMwApp swim step that frame is GL (dx right,
 * dy up, dz toward viewer), as in {@link SwimBreathRules}. The
 * current composes only while swimming (the feet-level test,
 * worldimp.cpp:2100-2103 @ f4bec41); wading, land, levitation,
 * and debug travel read the swim velocity unchanged. Compose
 * before the surface clamp (movementsolver.cpp:208-214 @ f4bec41;
 * SwimRules.clampNextFeetZ in JvmMwApp) so a rising current is
 * still turned back at the swim level with the rest of the
 * velocity.</p>
 */
public final class WaterCurrentRules {

    private WaterCurrentRules() {
    }

    /**
     * A caller-supplied current sample in units per second, in the
     * caller's frame. Non-finite components sanitize to zero, one
     * axis at a time, so one bad axis never kills the others.
     */
    public record Current(float x, float y, float z) {
        /** No current: today's behavior everywhere. */
        public static final Current ZERO = new Current(0f, 0f, 0f);

        /** Sanitizing factory: a non-finite component reads as zero. */
        public static Current of(float x, float y, float z) {
            return new Current(sanitize(x), sanitize(y), sanitize(z));
        }
    }

    /** A composed swim velocity in units per second. */
    public record Velocity(float x, float y, float z) {
    }

    /** A composed per-frame displacement (velocity already scaled by dt). */
    public record Displacement(float dx, float dy, float dz) {
    }

    private static float sanitize(float v) {
        return Float.isFinite(v) ? v : 0f;
    }

    private static float step(float dt) {
        return dt > 0f && Float.isFinite(dt) ? dt : 0f;
    }

    /**
     * Swim velocity plus current, componentwise. Not swimming
     * returns the swim velocity exactly, whatever the current.
     * An idle swimmer (zero swim velocity) drifts at the current;
     * that drift is this seam's definition, since no upstream
     * body defines one.
     */
    public static Velocity composeVelocity(boolean swimming,
                                           float vx, float vy, float vz,
                                           float cx, float cy, float cz) {
        if (!swimming) {
            return new Velocity(vx, vy, vz);
        }
        return new Velocity(vx + sanitize(cx), vy + sanitize(cy), vz + sanitize(cz));
    }

    /** {@link #composeVelocity} with a sampled {@link Current}. */
    public static Velocity composeVelocity(boolean swimming, Velocity velocity, Current current) {
        Current c = current == null ? Current.ZERO : current;
        return composeVelocity(swimming, velocity.x(), velocity.y(), velocity.z(), c.x(), c.y(), c.z());
    }

    /**
     * Per-frame displacement plus current times dt — the shape the
     * JvmMwApp swim step consumes, where dx/dy/dz are already
     * dt-scaled (speed * dt). Two half steps equal one full step,
     * so the push is frame-rate independent. Not swimming, or a
     * non-positive/non-finite dt, returns the displacement exactly.
     */
    public static Displacement withCurrentDisplacement(boolean swimming,
                                                       float dx, float dy, float dz,
                                                       float cx, float cy, float cz,
                                                       float dt) {
        float s = step(dt);
        if (!swimming || s == 0f) {
            return new Displacement(dx, dy, dz);
        }
        return new Displacement(dx + sanitize(cx) * s,
            dy + sanitize(cy) * s,
            dz + sanitize(cz) * s);
    }

    /** {@link #withCurrentDisplacement} with a sampled {@link Current}. */
    public static Displacement withCurrentDisplacement(boolean swimming, Displacement displacement,
                                                       Current current, float dt) {
        Current c = current == null ? Current.ZERO : current;
        return withCurrentDisplacement(swimming,
            displacement.dx(), displacement.dy(), displacement.dz(), c.x(), c.y(), c.z(), dt);
    }
}
