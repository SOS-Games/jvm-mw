package io.github.jvmmw.nif;

/**
 * Pure upstream collider decisions over parsed NIF data, with no GL
 * or Bullet types, so the rules pin headless beside the parser.
 *
 * <p>{@link #resolveCollisionBox} mirrors the actor collision box
 * search in components/nifbullet/bulletnifloader.cpp:84-107 @ f4bec41:
 * roots are walked in order, only NiNode children recurse, and the
 * first node named "Bounding Box" (case-insensitive) stops the search
 * even when its bounds are invalid. A match is valid only as a box
 * bounding volume (node.hpp:24 BOX_BV=1 @ f4bec41) with every extent
 * &gt; 0; NaN fails that test, matching upstream. The result carries
 * clones of extents and center (resource/bulletshape.hpp:32-36 @
 * f4bec41), which upstream feeds the actor hull pick and offset in
 * apps/openmw/mwphysics/actor.cpp:28-29,70 @ f4bec41. Missing or
 * invalid data resolves to null (fail-open for callers' fallbacks).
 *
 * <p>{@link #collisionSwitchActive} mirrors the NiCollisionSwitch
 * gate in bulletnifloader.cpp:195 @ f4bec41: collision is active only
 * when Flag_ActiveCollision (0x0020, node.hpp:80 @ f4bec41) is set.
 * Every other record, and null, reads as active.
 */
public final class NifCollisionRules {

    /** Upstream node.hpp:24 BOX_BV @ f4bec41. */
    public static final int BOX_BV = 1;

    /** Upstream node.hpp:80 Flag_ActiveCollision @ f4bec41. */
    public static final int FLAG_ACTIVE_COLLISION = 0x0020;

    /** Upstream bulletshape.hpp:32-36 CollisionBox @ f4bec41. */
    public record CollisionBox(float[] extents, float[] center) {
    }

    private NifCollisionRules() {
    }

    /** First "Bounding Box" node's box, or null when absent or invalid. */
    public static CollisionBox resolveCollisionBox(NifFile nif) {
        if (nif == null) {
            return null;
        }
        CollisionBox[] out = new CollisionBox[1];
        for (int root : nif.roots) {
            if (findInto(nif, root, out)) {
                return out[0];
            }
        }
        return null;
    }

    private static boolean findInto(NifFile nif, int index, CollisionBox[] out) {
        NifRecord rec = nif.get(index);
        if (rec == null) {
            return false;
        }
        if (rec instanceof NiAvObject av && av.name != null
                && av.name.equalsIgnoreCase("Bounding Box")) {
            if (av.boundsType == BOX_BV && av.boxExtents[0] > 0f && av.boxExtents[1] > 0f
                    && av.boxExtents[2] > 0f) {
                out[0] = new CollisionBox(av.boxExtents.clone(), av.boxCenter.clone());
            }
            return true;
        }
        if (rec instanceof NiNode node) {
            for (int child : node.children) {
                if (child >= 0 && findInto(nif, child, out)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Whether {@code av}'s collision shapes exist upstream. Only a
     * NiCollisionSwitch with Flag_ActiveCollision clear is inactive.
     */
    public static boolean collisionSwitchActive(NiAvObject av) {
        return av == null || !"NiCollisionSwitch".equals(av.recordName)
            || (av.flags & FLAG_ACTIVE_COLLISION) != 0;
    }
}
