package io.github.jvmmw.render;

/**
 * Pure segment-versus-box math for projectile flight. A shot tests the
 * whole path it travels in one frame, so a fast arrow cannot tunnel
 * through an actor between steps. World geometry goes through the
 * Bullet sweep instead; this covers actor boxes, which have no bodies.
 * Nothing here touches Bullet or the screen.
 */
public final class ProjectileMath {
    /**
     * Path length a shot travels before it may hit its own shooter, in
     * TES units. The spawn point sits inside the shooter's box, so early
     * steps skip the shooter; anyone else can be hit from the first step.
     */
    public static final float OWNER_IGNORE_DISTANCE = 64f;

    private ProjectileMath() {
    }

    /**
     * Fraction along the segment from {@code (x0,y0,z0)} to
     * {@code (x1,y1,z1)} where it first enters the box, or -1 when the
     * segment misses. A segment starting inside the box gives 0. Lying
     * exactly on a face counts as contact.
     */
    public static float segmentAabbFraction(float x0, float y0, float z0, float x1, float y1, float z1,
                                            float minX, float minY, float minZ,
                                            float maxX, float maxY, float maxZ) {
        float tMin = 0f;
        float tMax = 1f;
        float d = x1 - x0;
        if (Math.abs(d) < 1e-12f) {
            if (x0 < minX || x0 > maxX) {
                return -1f;
            }
        } else {
            float inv = 1f / d;
            float t1 = (minX - x0) * inv;
            float t2 = (maxX - x0) * inv;
            if (t1 > t2) {
                float t = t1;
                t1 = t2;
                t2 = t;
            }
            tMin = Math.max(tMin, t1);
            tMax = Math.min(tMax, t2);
            if (tMin > tMax) {
                return -1f;
            }
        }
        d = y1 - y0;
        if (Math.abs(d) < 1e-12f) {
            if (y0 < minY || y0 > maxY) {
                return -1f;
            }
        } else {
            float inv = 1f / d;
            float t1 = (minY - y0) * inv;
            float t2 = (maxY - y0) * inv;
            if (t1 > t2) {
                float t = t1;
                t1 = t2;
                t2 = t;
            }
            tMin = Math.max(tMin, t1);
            tMax = Math.min(tMax, t2);
            if (tMin > tMax) {
                return -1f;
            }
        }
        d = z1 - z0;
        if (Math.abs(d) < 1e-12f) {
            if (z0 < minZ || z0 > maxZ) {
                return -1f;
            }
        } else {
            float inv = 1f / d;
            float t1 = (minZ - z0) * inv;
            float t2 = (maxZ - z0) * inv;
            if (t1 > t2) {
                float t = t1;
                t1 = t2;
                t2 = t;
            }
            tMin = Math.max(tMin, t1);
            tMax = Math.min(tMax, t2);
            if (tMin > tMax) {
                return -1f;
            }
        }
        return tMin;
    }

    /** Whether a shot at this travelled path length still skips its shooter. */
    public static boolean ownerSkipped(float pathLength) {
        return pathLength < OWNER_IGNORE_DISTANCE;
    }
}
