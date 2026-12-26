package io.github.jvmmw.actor;

/**
 * Pure pair decisions for actor-versus-actor hull collision: which
 * pairs block each other, and how one actor's step is clipped and
 * slid along another actor it runs into. Reads only
 * {@link ActorHullRules.Hull} dimensions and TES positions (x, y,
 * feet z); no Bullet bodies, cells, or stores.
 *
 * <p>Why this exists: the Java hull bodies are kinematic
 * (BulletWorld putActorHull), so Bullet never moves two hulls apart,
 * and NPC locomotion writes TES positions directly without sweeping
 * the hulls, so two NPCs walk through each other today. Upstream
 * has the same kinematic bodies (actor.cpp:99-103 @ f4bec41) but
 * every actor move is a convex sweep against the world including
 * other actors (trace.cpp:31-36 @ f4bec41 inherits the actor mask,
 * which includes the Actor group: actor.cpp:147-155,
 * collisiontype.hpp:11 @ f4bec41), and a hit slides the velocity
 * along the contact plane (movementsolver.cpp:219, 269-375
 * @ f4bec41: fraction stop, margin backoff, velocity rejection).
 * Actor hits never step up (movementsolver.cpp:247 @ f4bec41).
 * This class is the pure form of that sweep-and-slide for one pair
 * and one step; the caller applies pairs in turn, like upstream's
 * slide iterations bounded by sMaxIterations
 * (movementsolver.cpp:202 @ f4bec41).
 *
 * <p>Pair gate: NPC and creature hulls block each other (one shared
 * Actor group upstream, collisiontype.hpp:11 @ f4bec41). The player
 * never appears here: the player has no hull body and the Bullet
 * character motor already sweeps the player capsule against actor
 * bodies. A missing hull means no body to collide with; the caller
 * drops hulls for dead actors today (upstream keeps the external
 * body until the death animation finishes, actors.cpp:1704-1705
 * @ f4bec41, so the dead-actor timing stays a caller choice).
 * Anything unusable (null hull, player kind, bad extents,
 * non-finite positions) fails open: the move passes through, the
 * same idiom as {@link ActorHullRules#fromMesh} returning null.
 *
 * <p>Already-overlapping pairs also pass through. Upstream
 * deliberately ignores actor-versus-actor contacts when pushing an
 * actor out of penetration (movementsolver.cpp:51-52 @ f4bec41),
 * so interpenetrating actors are left to walk out instead of being
 * trapped by the slide. The step is assumed smaller than the
 * footprints (one locomotion step, sliced like the player motor's
 * sweeps); a step that tunnels clean through and out the far side
 * in one frame is not detected.
 */
public final class ActorHullPairRules {

    /**
     * Stop distance before the contact point (constants.hpp:19
     * sCollisionMargin @ f4bec41; matches BulletWorld MARGIN).
     */
    public static final float COLLISION_MARGIN = 0.2f;

    /** One resolved step destination in TES x/y. */
    public record ResolvedMove(float x, float y, boolean blocked, boolean slid) {
    }

    private static final int BISECT_STEPS = 24;
    private static final float MIN_TANGENT2 = 1e-6f;

    private ActorHullPairRules() {
    }

    /**
     * Whether two hulls can block each other at all, before
     * positions enter it. True only for usable NPC/creature hulls.
     */
    public static boolean pairCollides(ActorHullRules.Hull a, ActorHullRules.Hull b) {
        return usable(a) && usable(b)
            && a.kind() != ActorHullRules.Kind.PLAYER
            && b.kind() != ActorHullRules.Kind.PLAYER;
    }

    /**
     * Instantaneous overlap of two hulls at TES feet positions:
     * z ranges [feet, feet + height] must meet, and the footprints
     * (circle for a cylinder, axis-aligned box for a box, as the
     * Java hull bodies are placed) must strictly overlap. Exactly
     * touching is not overlapping. Unusable pairs and non-finite
     * positions never overlap.
     */
    public static boolean footprintsOverlap(ActorHullRules.Hull a, float aX, float aY, float aFeetZ,
                                            ActorHullRules.Hull b, float bX, float bY, float bFeetZ) {
        if (!pairCollides(a, b)) {
            return false;
        }
        if (!finite(aX) || !finite(aY) || !finite(aFeetZ) || !finite(bX) || !finite(bY) || !finite(bFeetZ)) {
            return false;
        }
        if (aFeetZ >= bFeetZ + b.height() || bFeetZ >= aFeetZ + a.height()) {
            return false;
        }
        boolean aCyl = a.shape() == ActorHullRules.Shape.CYLINDER;
        boolean bCyl = b.shape() == ActorHullRules.Shape.CYLINDER;
        if (aCyl && bCyl) {
            float r = a.radius() + b.radius();
            float dx = aX - bX;
            float dy = aY - bY;
            return dx * dx + dy * dy < r * r;
        }
        if (!aCyl && !bCyl) {
            return Math.abs(aX - bX) < a.halfX() + b.halfX()
                && Math.abs(aY - bY) < a.halfY() + b.halfY();
        }
        // One circle, one box: closest point on the box to the center.
        float cx = aCyl ? aX : bX;
        float cy = aCyl ? aY : bY;
        float r = aCyl ? a.radius() : b.radius();
        float bx = aCyl ? bX : aX;
        float by = aCyl ? bY : aY;
        ActorHullRules.Hull box = aCyl ? b : a;
        float qx = clamp(cx, bx - box.halfX(), bx + box.halfX());
        float qy = clamp(cy, by - box.halfY(), by + box.halfY());
        float dx = cx - qx;
        float dy = cy - qy;
        return dx * dx + dy * dy < r * r;
    }

    /**
     * Clip one step against one other actor the upstream way
     * (movementsolver.cpp:219, 288-297 @ f4bec41): advance to the
     * contact fraction, back off {@link #COLLISION_MARGIN} along the
     * step, then carry the rest of the step along the contact
     * surface (the velocity rejection, in position form). The
     * mover's feet z stays fixed for the step; the other actor is
     * still. Returns the intended destination unchanged
     * ({@code blocked} and {@code slid} false) when the pair does
     * not collide, the step is zero or non-finite, the hulls stand
     * at different heights, the destination stays clear, or the
     * mover already overlaps the other (see class note). A head-on
     * step reports {@code blocked} at the backed-off contact; a
     * step with tangential travel reports {@code slid}.
     */
    public static ResolvedMove resolveMove(ActorHullRules.Hull moverHull, float fromX, float fromY,
                                           float toX, float toY, float moverFeetZ,
                                           ActorHullRules.Hull otherHull, float otherX, float otherY,
                                           float otherFeetZ) {
        ResolvedMove through = new ResolvedMove(toX, toY, false, false);
        if (!pairCollides(moverHull, otherHull)) {
            return through;
        }
        if (!finite(fromX) || !finite(fromY) || !finite(otherX) || !finite(otherY)) {
            return through;
        }
        float mx = toX - fromX;
        float my = toY - fromY;
        float moveLen = (float) Math.hypot(mx, my);
        if (!(moveLen > 0f) || !finite(mx) || !finite(my)) {
            return through;
        }
        if (footprintsOverlap(moverHull, fromX, fromY, moverFeetZ,
                otherHull, otherX, otherY, otherFeetZ)) {
            return through;
        }
        if (!footprintsOverlap(moverHull, toX, toY, moverFeetZ,
                otherHull, otherX, otherY, otherFeetZ)) {
            return through;
        }
        // Earliest touch fraction by bisection on the overlap test:
        // lo stays clear, hi stays overlapping.
        float lo = 0f;
        float hi = 1f;
        for (int i = 0; i < BISECT_STEPS; i++) {
            float mid = (lo + hi) * 0.5f;
            if (footprintsOverlap(moverHull, fromX + mx * mid, fromY + my * mid, moverFeetZ,
                    otherHull, otherX, otherY, otherFeetZ)) {
                hi = mid;
            } else {
                lo = mid;
            }
        }
        float contactX = fromX + mx * lo;
        float contactY = fromY + my * lo;
        float backDist = Math.min(COLLISION_MARGIN, lo * moveLen);
        float dirX = mx / moveLen;
        float dirY = my / moveLen;
        float stopX = contactX - dirX * backDist;
        float stopY = contactY - dirY * backDist;

        float[] n = contactNormal(moverHull, contactX, contactY, otherHull, otherX, otherY);
        float remX = toX - contactX;
        float remY = toY - contactY;
        float dn = remX * n[0] + remY * n[1];
        float tanX = remX;
        float tanY = remY;
        if (dn < 0f) {
            tanX -= n[0] * dn;
            tanY -= n[1] * dn;
        }
        if (tanX * tanX + tanY * tanY <= MIN_TANGENT2) {
            return new ResolvedMove(stopX, stopY, true, false);
        }
        float candX = stopX + tanX;
        float candY = stopY + tanY;
        if (footprintsOverlap(moverHull, candX, candY, moverFeetZ,
                otherHull, otherX, otherY, otherFeetZ)) {
            return new ResolvedMove(stopX, stopY, true, false);
        }
        return new ResolvedMove(candX, candY, false, true);
    }

    /**
     * Unit contact normal at the touch point, pointing from the
     * other actor toward the mover. Box faces give axis normals;
     * circles give the center-line normal. Degenerate centers fall
     * back to +x so the slide stays deterministic.
     */
    private static float[] contactNormal(ActorHullRules.Hull mover, float mx, float my,
                                         ActorHullRules.Hull other, float ox, float oy) {
        boolean moverCyl = mover.shape() == ActorHullRules.Shape.CYLINDER;
        boolean otherCyl = other.shape() == ActorHullRules.Shape.CYLINDER;
        if (!moverCyl && !otherCyl) {
            float dx = mx - ox;
            float dy = my - oy;
            float penX = mover.halfX() + other.halfX() - Math.abs(dx);
            float penY = mover.halfY() + other.halfY() - Math.abs(dy);
            if (penX <= penY) {
                return new float[] {dx >= 0f ? 1f : -1f, 0f};
            }
            return new float[] {0f, dy >= 0f ? 1f : -1f};
        }
        if (moverCyl && otherCyl) {
            float[] n = awayFrom(mx - ox, my - oy);
            return n != null ? n : new float[] {1f, 0f};
        }
        if (moverCyl) {
            float qx = clamp(mx, ox - other.halfX(), ox + other.halfX());
            float qy = clamp(my, oy - other.halfY(), oy + other.halfY());
            float[] n = awayFrom(mx - qx, my - qy);
            if (n != null) {
                return n;
            }
            return boxAxisNormal(mover.radius(), mover.radius(), mx - ox, my - oy,
                other.halfX(), other.halfY());
        }
        float qx = clamp(ox, mx - mover.halfX(), mx + mover.halfX());
        float qy = clamp(oy, my - mover.halfY(), my + mover.halfY());
        float[] n = awayFrom(qx - ox, qy - oy);
        if (n != null) {
            return n;
        }
        return boxAxisNormal(mover.halfX(), mover.halfY(), mx - ox, my - oy,
            other.radius(), other.radius());
    }

    /** Least-penetration axis between two rectangles, for center-inside fallbacks. */
    private static float[] boxAxisNormal(float aHalfX, float aHalfY, float dx, float dy,
                                         float bHalfX, float bHalfY) {
        float penX = aHalfX + bHalfX - Math.abs(dx);
        float penY = aHalfY + bHalfY - Math.abs(dy);
        if (penX <= penY) {
            return new float[] {dx >= 0f ? 1f : -1f, 0f};
        }
        return new float[] {0f, dy >= 0f ? 1f : -1f};
    }

    private static float[] awayFrom(float dx, float dy) {
        float len = (float) Math.hypot(dx, dy);
        if (!(len > 0f)) {
            return null;
        }
        return new float[] {dx / len, dy / len};
    }

    private static boolean usable(ActorHullRules.Hull hull) {
        if (hull == null || hull.kind() == null || hull.shape() == null) {
            return false;
        }
        boolean footprint = hull.shape() == ActorHullRules.Shape.CYLINDER
            ? positive(hull.radius())
            : positive(hull.halfX()) && positive(hull.halfY());
        return footprint && positive(hull.height());
    }

    private static boolean positive(float value) {
        return value > 0f && finite(value);
    }

    private static boolean finite(float value) {
        return !Float.isNaN(value) && !Float.isInfinite(value);
    }

    private static float clamp(float value, float lo, float hi) {
        return Math.max(lo, Math.min(hi, value));
    }
}
