package io.github.jvmmw.render;

/**
 * Pure body-kind and re-pose decisions for collision bodies of placed
 * objects, actors, and projectiles.
 *
 * <p>Premise correction (verified @ f4bec41): upstream never gives a
 * placed object a kinematic body, Lua-driven or otherwise. Placed
 * objects are default (static) collision objects
 * (components/bullethelpers/collisionobject.hpp:12-19,
 * apps/openmw/mwphysics/object.cpp:28-33 @ f4bec41) teleported by
 * {@code setWorldTransform} when a move lands
 * (object.cpp:67-83 @ f4bec41). Only actor hulls
 * (apps/openmw/mwphysics/actor.cpp:99-103 @ f4bec41) and projectiles
 * (apps/openmw/mwphysics/projectile.cpp:27-29 @ f4bec41) carry
 * {@code CF_KINEMATIC_OBJECT}. Lua attaches to the motion drivers
 * (teleport and setScale in apps/openmw/mwlua/objectbindings.cpp:140-147,
 * 395-398 @ f4bec41), never to the body kind, and MWScript moves take
 * the same teleport path (apps/openmw/mwworld/worldimp.cpp:1123-1131
 * @ f4bec41). Animated placed objects re-pose compound child shapes
 * from live node matrices each physics step
 * (apps/openmw/mwphysics/physicssystem.cpp:698-711,
 * object.cpp:109-169 @ f4bec41); that re-pose is loader and step
 * logic with no scripting gate.
 *
 * <p>These rules therefore classify how a placed object's static
 * body is kept current, defaulting to the behavior and predicates
 * already shipped here: baked-at-load bodies stay baked, doors,
 * containers, takeables, and scripted refs follow by teleport
 * ({@code CellSceneBuilder.livePose}), and Lua-driven motion counts
 * only while the caller reports Lua enabled. Nothing here reads the
 * Lua sysprop or flips a default.
 */
public final class KinematicBodyRules {
    /** Which upstream body a decision is about. */
    public enum BodyKind {
        /** Placed cell object (statics, doors, containers, items, movers). */
        PLACED_OBJECT,
        /** Actor capsule hull body. */
        ACTOR_HULL,
        /** Flying projectile body. */
        PROJECTILE
    }

    /** How a placed object's static body tracks its node. */
    public enum Motion {
        /** Shared shape posed once at load; never re-posed. */
        BAKED_STATIC,
        /** Unique shape re-posed (teleported) with the node when it moves. */
        FOLLOW_TELEPORT,
        /**
         * Animated collision shapes: upstream re-poses compound child
         * shapes from live node matrices each step. The whole-body
         * teleport answer for script moves still applies on top.
         */
        ANIMATED_SHAPES
    }

    /**
     * Pose layout for {@link #needsRepose}: ten components
     * {@code [tx, ty, tz, qx, qy, qz, qw, sx, sy, sz]} decomposed from
     * the node's world matrix (GL axes, as posed by BulletWorld).
     */
    public static final int POSE_COMPONENTS = 10;

    private KinematicBodyRules() {
    }

    /**
     * True only for the two upstream kinematic bodies: actor hulls
     * (actor.cpp:99-103 @ f4bec41) and projectiles
     * (projectile.cpp:27-29 @ f4bec41). Placed objects, animated or
     * Lua-moved alike, stay static; a null kind fails open to static.
     */
    public static boolean isKinematicBody(BodyKind kind) {
        return kind == BodyKind.ACTOR_HULL || kind == BodyKind.PROJECTILE;
    }

    /**
     * Upstream animated-shape signal for one geometry
     * (components/nifbullet/bulletnifloader.cpp:21-26, 69, 198-214,
     * 279-280, 316-317 @ f4bec41): the mesh basename starts with
     * {@code x}/{@code X}, or an ancestor carries an active
     * NiKeyframe/NiPath/NiRoll controller — but skinned geometry is
     * never animated. A null or empty path with no controller fails
     * open to not animated.
     */
    public static boolean animatedShapeSignal(String meshPath, boolean hasMotionController,
            boolean skinnedGeometry) {
        if (skinnedGeometry) {
            return false;
        }
        if (hasMotionController) {
            return true;
        }
        return pathStartsWithX(meshPath);
    }

    private static boolean pathStartsWithX(String path) {
        if (path == null || path.isEmpty()) {
            return false;
        }
        int slash = Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\'));
        int at = slash + 1;
        return at < path.length() && (path.charAt(at) == 'x' || path.charAt(at) == 'X');
    }

    /**
     * Classify one placed object's body motion. Animated shapes win
     * first (upstream registers the object for per-step child re-pose
     * regardless of scripts, physicssystem.cpp:438-439 @ f4bec41);
     * then today's follow set — door/container record, takeable, or
     * an attached script on ref or record — plus Lua-driven motion
     * only while {@code luaEnabled}. With {@code animatedShape} false
     * and {@code luaEnabled} false this reproduces the shipped
     * {@code CellSceneBuilder.livePose} matrix exactly.
     */
    public static Motion motion(boolean doorOrContainer, boolean takeable, boolean scripted,
            boolean luaDriven, boolean luaEnabled, boolean animatedShape) {
        if (animatedShape) {
            return Motion.ANIMATED_SHAPES;
        }
        if (doorOrContainer || takeable || scripted || (luaDriven && luaEnabled)) {
            return Motion.FOLLOW_TELEPORT;
        }
        return Motion.BAKED_STATIC;
    }

    /**
     * True when a follow or animated body must be re-posed this pass:
     * the node's moved flag is set, or any pose component moved by
     * more than {@code epsilon} (strictly greater, matching the
     * change comparisons in object.cpp:156-166 @ f4bec41). Baked
     * bodies never re-pose. Unknown pose data fails open to re-pose
     * (null, short, or non-finite arrays) so a moving mesh is never
     * stranded at a stale pose; a non-finite or negative epsilon
     * counts as zero. A quaternion sign flip reads as change and
     * re-poses harmlessly to the same rotation.
     */
    public static boolean needsRepose(Motion motion, boolean nodeMoved,
            float[] previousPose, float[] currentPose, float epsilon) {
        if (motion == null || motion == Motion.BAKED_STATIC) {
            return false;
        }
        if (nodeMoved) {
            return true;
        }
        if (previousPose == null || currentPose == null
                || previousPose.length != POSE_COMPONENTS || currentPose.length != POSE_COMPONENTS) {
            return true;
        }
        float eps = Float.isFinite(epsilon) && epsilon > 0f ? epsilon : 0f;
        for (int i = 0; i < POSE_COMPONENTS; i++) {
            float before = previousPose[i];
            float now = currentPose[i];
            if (!Float.isFinite(before) || !Float.isFinite(now)) {
                return true;
            }
            if (Math.abs(now - before) > eps) {
                return true;
            }
        }
        return false;
    }
}
