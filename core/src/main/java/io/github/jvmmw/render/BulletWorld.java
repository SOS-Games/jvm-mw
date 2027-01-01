package io.github.jvmmw.render;

import io.github.jvmmw.actor.ActorHullRules;
import io.github.jvmmw.debug.PerfTrace;
import io.github.jvmmw.esm.LandRecord;
import io.github.sosgames.engine.physics.CharacterMotor;
import io.github.sosgames.engine.physics.CharacterSettings;
import io.github.sosgames.engine.physics.CollisionFilter;
import io.github.sosgames.engine.physics.PhysicsProbe;
import io.github.sosgames.engine.physics.PhysicsWorld;
import io.github.sosgames.engine.physics.SweepHit;

import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.physics.bullet.collision.btBoxShape;
import com.badlogic.gdx.physics.bullet.collision.btBvhTriangleMeshShape;
import com.badlogic.gdx.physics.bullet.collision.btCollisionObject;
import com.badlogic.gdx.physics.bullet.collision.btCollisionShape;
import com.badlogic.gdx.physics.bullet.collision.btCompoundShape;
import com.badlogic.gdx.physics.bullet.collision.btCylinderShape;
import com.badlogic.gdx.physics.bullet.collision.btSphereShape;
import com.badlogic.gdx.physics.bullet.collision.btCollisionWorld;
import com.badlogic.gdx.physics.bullet.collision.btIndexedMesh;
import com.badlogic.gdx.physics.bullet.collision.btTriangleIndexVertexArray;
import com.badlogic.gdx.physics.bullet.collision.btTriangleMesh;

import com.badlogic.gdx.utils.BufferUtils;

import java.nio.FloatBuffer;
import java.nio.ShortBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * JNI Bullet collision world for the loaded cell. Land is one mesh per TES
 * tile. A static mesh is cooked once per shape and scale, then each copy
 * only gets a transform. Doors and loose items stay unique because they
 * move. WASD asks the engine character motor to sweep a capsule against
 * World and HeightMap. The step, slope, and gravity numbers are passed in.
 * Land and NIF shapes are cooked here. NPC feet snap with a down hit
 * on the same world. Swung doors
 * and takeable items follow their SceneNode; trees stay baked at load pose.
 * Chair HUD has no world.
 */
public final class BulletWorld {
    static final int WORLD = 1;
    static final int HEIGHT_MAP = 1 << 3;
    static final int ACTOR = 1 << 2;
    static final int PROJECTILE = 1 << 4;
    static final int CAMERA = 1 << 6;
    static final int VISUAL = 1 << 7;

    public static final float EYE_HEIGHT = 96f;
    public static final float HEIGHT = 128f;
    private static final float HALF_H = HEIGHT * 0.5f;
    public static final float RADIUS = 30f;
    public static final float STEP_UP = 34f;
    public static final float STEP_DOWN = 62f;
    public static final float GROUND_OFFSET = 1f;
    public static final float GRAVITY = 627f;
    public static final float MARGIN = 0.2f;
    /** Longest single sweep. A slower frame is split so it cannot tunnel. */
    private static final float SLICE = 16f;
    private static final float MAX_SLICE_DT = 1f / 30f;
    /** OpenMW Constants::sMaxSlope (movementsolver.hpp:30-34, constants.hpp:44 @ f4bec41). */
    private static final float MAX_SLOPE_DEGREES = 46f;
    private static final float GROUND_RAY_LIFT = 512f;
    private static final float CEILING_PROBE = 256f;
    private static final int PLAYER_MASK = WORLD | HEIGHT_MAP;
    /** Actor hulls answer the player capsule and projectiles, first-person rays aside. */
    private static final int HULL_MASK = ACTOR | PROJECTILE;
    /** Mirrors PhysicsWorld DISABLE_DEACTIVATION for kinematic hull objects. */
    private static final int DISABLE_DEACTIVATION = 4;
    /**
     * Follower re-pose tolerance passed to
     * {@link KinematicBodyRules#needsRepose}. Zero is deliberate:
     * upstream compares exactly (child scale {@code !=} and
     * {@code !(transform == childTransform)} per animated child,
     * object.cpp:156-166 @ f4bec41, over btTransform's exact
     * operator==), so any nonzero whole-body delta reposes here too
     * and a slow mover (door swing, lift) can never strand inside a
     * tolerance band. The Java difference from upstream is scope,
     * not tolerance: one decomposed whole-body pose (translation,
     * quaternion, scale) instead of per-child local transforms, plus
     * the node's moved flag as a short-circuit.
     */
    static final float REPOSE_EPSILON = 0f;

    private static final float STEP = LandRecord.CELL_SIZE / (float) (LandRecord.SIZE - 1);
    private static final float RAY_DOWN = 8192f;

    private static boolean natives;
    private static PhysicsWorld physics;
    private static btSphereShape projectileShape;
    private static final SweepHit projectileHit = new SweepHit();
    private static CharacterMotor motor;
    private static CharacterSettings character;
    private static btCollisionWorld world;
    private static int landBodies;
    private static int worldBodies;
    private static final List<btCollisionObject> bodies = new ArrayList<>();
    private static final List<btBvhTriangleMeshShape> landShapes = new ArrayList<>();
    private static final List<btTriangleIndexVertexArray> landMeshes = new ArrayList<>();
    private static final List<btBvhTriangleMeshShape> objectShapes = new ArrayList<>();
    private static final List<btTriangleIndexVertexArray> objectMeshes = new ArrayList<>();
    private static final List<btIndexedMesh> landIndexed = new ArrayList<>();
    private static final List<Long> landTiles = new ArrayList<>();
    private static final List<btCollisionObject> landObjs = new ArrayList<>();
    private static final Map<SceneNode, Live> byNode = new IdentityHashMap<>();
    private static final Map<SceneNode, HullBody> hulls = new IdentityHashMap<>();
    private static final Map<ShapeKey, SharedShape> sharedShapes = new HashMap<>();
    private static final Set<Long> readyCells = new HashSet<>();
    private static boolean interiorReady;
    private static final Vector3 va = new Vector3();
    private static final Vector3 vb = new Vector3();
    private static final Vector3 vc = new Vector3();
    private static final Matrix4 tmpMat = new Matrix4();
    private static final Quaternion tmpQ = new Quaternion();
    private static final Vector3 tmpT = new Vector3();
    private static final Vector3 tmpS = new Vector3();
    private static final Vector3 ones = new Vector3(1f, 1f, 1f);
    /** Scratch for the current follower pose in syncFollowers. Main thread only, like tmpT/tmpQ/tmpS. */
    private static final float[] poseScratch = new float[KinematicBodyRules.POSE_COMPONENTS];

    public static boolean onGround;
    public static float floorY = Float.NaN;
    public static float ceilY = Float.NaN;

    private BulletWorld() {
    }

    /** Load natives once. Viewer only — not the headless CLI. */
    public static void initNatives() {
        if (natives) {
            return;
        }
        PhysicsWorld.initNatives(RADIUS, HEIGHT);
        natives = true;
        // The motor mask alone gains ACTOR, so the player capsule sweeps
        // against actor hull bodies. PLAYER_MASK itself is unchanged:
        // floor rays (hitY/floorY) and LOS casts keep ignoring ACTOR
        // bodies, so NPC placement on the floor raycast cannot stand
        // an actor on another actor's hull.
        character = new CharacterSettings(HEIGHT, RADIUS, EYE_HEIGHT, STEP_UP, STEP_DOWN, GROUND_OFFSET, GRAVITY,
            MARGIN, SLICE, MAX_SLICE_DT, MAX_SLOPE_DEGREES, RAY_DOWN, GROUND_RAY_LIFT, CEILING_PROBE, ACTOR,
            PLAYER_MASK | ACTOR, HEIGHT_MAP);
        motor = new CharacterMotor(character);
        projectileShape = new btSphereShape(4f);
    }

    /** Same moments as a cell graph swap: interior load and walk-grid swap. */
    public static void rebuild() {
        PerfTrace.begin("bullet.rebuild");
        try {
            rebuildBody();
        } finally {
            PerfTrace.end();
        }
    }

    private static void rebuildBody() {
        if (!natives) {
            return;
        }
        disposeWorld();
        physics = new PhysicsWorld();
        physics.setRayFilter(new CollisionFilter(ACTOR, PLAYER_MASK));
        world = physics.collisionWorld();
        motor.bind(physics);
        PhysicsProbe.bind(physics);
        onGround = false;
        floorY = Float.NaN;
        ceilY = Float.NaN;
        motor.setVertical(0f);
        readyCells.clear();
        interiorReady = false;
    }

    /** One HeightMap body per loaded TES land tile. Interior passes an empty list. */
    public static void addLand(List<LandRecord> lands) {
        if (world == null || lands == null || lands.isEmpty()) {
            return;
        }
        for (LandRecord land : lands) {
            addLandMesh(land);
        }
    }

    /**
     * One static World body from world-space triangles (nine floats each).
     * Both windings are cooked, same as a placed NIF hull. Headless tests use this.
     */
    public static void addWorldTris(float[] xyz) {
        if (world == null || xyz == null || xyz.length < 9) {
            return;
        }
        btTriangleMesh mesh = new btTriangleMesh();
        for (int i = 0; i + 8 < xyz.length; i += 9) {
            va.set(xyz[i], xyz[i + 1], xyz[i + 2]);
            vb.set(xyz[i + 3], xyz[i + 4], xyz[i + 5]);
            vc.set(xyz[i + 6], xyz[i + 7], xyz[i + 8]);
            mesh.addTriangle(va, vb, vc, true);
            mesh.addTriangle(va, vc, vb, true);
        }
        if (mesh.getNumTriangles() == 0) {
            mesh.dispose();
            return;
        }
        btBvhTriangleMeshShape shape = new btBvhTriangleMeshShape(mesh, true, true);
        btCollisionObject obj = new btCollisionObject();
        obj.setCollisionShape(shape);
        obj.setCollisionFlags(btCollisionObject.CollisionFlags.CF_STATIC_OBJECT);
        tmpMat.idt();
        obj.setWorldTransform(tmpMat);
        adopt(new Staged(obj, shape, mesh, WORLD, false, null, false));
    }

    /** One World body. Empty NC meshes are skipped. */
    public static void addObject(CollisionMesh.Pending pnd) {
        if (world == null || pnd == null || pnd.mesh == null || pnd.mesh.isEmpty() || pnd.node == null) {
            return;
        }
        addObjectMesh(pnd);
    }

    /** One World body per pending placement. Empty NC meshes are skipped. */
    public static void addObjects(List<CollisionMesh.Pending> pending) {
        if (world == null || pending == null) {
            return;
        }
        for (CollisionMesh.Pending pnd : pending) {
            if (pnd.mesh == null || pnd.mesh.isEmpty() || pnd.node == null) {
                continue;
            }
            addObjectMesh(pnd);
        }
    }

    public static void disposeWorld() {
        disposeBodies();
        if (motor != null) {
            motor.bind(null);
        }
        if (physics != null) {
            physics.dispose();
            physics = null;
        }
        world = null;
        PhysicsProbe.bind(null);
    }

    /** Player capsule. Viewer shutdown only. */
    public static void disposeInterned() {
        if (projectileShape != null) {
            projectileShape.dispose();
            projectileShape = null;
        }
        PhysicsWorld.releaseNatives();
        motor = null;
        character = null;
        natives = false;
    }

    public static boolean alive() {
        return world != null;
    }

    public static int bodyCount() {
        return world == null ? 0 : world.getNumCollisionObjects();
    }

    public static int landCount() {
        return landBodies;
    }

    public static int worldCount() {
        return worldBodies;
    }

    /** Why the player capsule's last move stopped short. Empty when nothing blocked it. */
    public static String blockReason() {
        return motor == null ? "" : motor.blockReason();
    }

    /** Sticky reason for the last blocked move since the world was bound. */
    public static String lastBlockReason() {
        return motor == null ? "" : motor.lastBlockReason();
    }

    /** Horizontal velocity of the last player move, GL units per second. */
    public static float lastVx;
    public static float lastVz;

    private static int gateBlocks;

    /** Called when the ready-at gate zeroes a move before the motor sees it. */
    public static void noteGateBlock() {
        gateBlocks++;
    }

    /** Gate blocks since the last F3 dump read. */
    public static int takeGateBlocks() {
        int n = gateBlocks;
        gateBlocks = 0;
        return n;
    }

    /** HeightMap hit Y under the camera, or NaN. */
    public static float floorY(float glX, float glY, float glZ) {
        if (physics == null || bodies.isEmpty()) {
            return Float.NaN;
        }
        return physics.rayDown(glX, glY, glZ, RAY_DOWN, ACTOR, HEIGHT_MAP);
    }

    /** World + HeightMap hit Y under the camera, or NaN. */
    public static float hitY(float glX, float glY, float glZ) {
        if (physics == null || bodies.isEmpty()) {
            return Float.NaN;
        }
        return physics.rayDown(glX, glY, glZ, RAY_DOWN, ACTOR, PLAYER_MASK);
    }

    /**
     * World + HeightMap hit TES z on a downward ray at
     * {@code (tesX, tesY)} cast from {@code fromZ}, or NaN.
     * TES seam over {@link #hitY} (GL is (x, z, -y), as in
     * {@link #readyAtGl}), for column tests like precip
     * occlusion; non-finite input fails open to NaN.
     */
    public static float rayDownTes(float tesX, float tesY, float fromZ) {
        if (!Float.isFinite(tesX) || !Float.isFinite(tesY) || !Float.isFinite(fromZ)) {
            return Float.NaN;
        }
        return hitY(tesX, fromZ, -tesY);
    }

    /** Land or kit bodies for the current cell. Empty during Chair and while a cell is still placing. */
    public static boolean hasPhysics() {
        return world != null && !bodies.isEmpty();
    }

    private static String lastReady = "";

    public static void markReady(int gridX, int gridY) {
        readyCells.add(gridKey(gridX, gridY));
        lastReady = gridX + "," + gridY;
    }

    /** Last tile marked ready, debug readout. */
    public static String lastReady() {
        return lastReady;
    }

    /**
     * This exact tile counts as ready: its land body is live in Bullet. Marks alone
     * proved losable (a swap could drop one after cooking), which walled the tile
     * off forever; the body either is there or it is not.
     */
    public static boolean readyAtGrid(int gridX, int gridY) {
        return landTiles.contains(gridKey(gridX, gridY));
    }

    /** How many tiles currently count as ready. Debug readout. */
    public static int readyCount() {
        return readyCells.size();
    }

    public static void markInteriorReady() {
        interiorReady = true;
    }

    /** TES cell under this point has HeightMap / kit in Bullet. */
    public static boolean readyAt(float tesX, float tesY) {
        if (world == null) {
            return false;
        }
        if (interiorReady) {
            return true;
        }
        return readyAtGrid(LandRecord.cellGrid(tesX), LandRecord.cellGrid(tesY));
    }

    public static boolean readyAtGl(float glX, float glZ) {
        return readyAt(glX, -glZ);
    }

    private static long gridKey(int gx, int gy) {
        return ((long) gx << 32) ^ (gy & 0xffffffffL);
    }

    public static Staged cookLand(LandRecord land) {
        if (land == null) {
            return null;
        }
        return cookLandMesh(land);
    }

    public static Staged cookObject(CollisionMesh.Pending pnd) {
        if (pnd == null || pnd.mesh == null || pnd.mesh.isEmpty() || pnd.node == null) {
            return null;
        }
        return cookObjectMesh(pnd);
    }

    public static void adopt(Staged staged) {
        if (world == null || staged == null) {
            return;
        }
        physics.addObject(staged.obj, staged.group, ACTOR | PROJECTILE);
        world.updateSingleAabb(staged.obj);
        bodies.add(staged.obj);
        if (staged.land) {
            landShapes.add((btBvhTriangleMeshShape) staged.shape);
            landMeshes.add(staged.mesh);
            landTiles.add(staged.tileKey);
            landObjs.add(staged.obj);
            if (staged.indexed != null) {
                landIndexed.add(staged.indexed);
            }
            landBodies++;
        } else {
            if (staged.ownsShape && staged.compoundChildren == null) {
                objectShapes.add((btBvhTriangleMeshShape) staged.shape);
                objectMeshes.add(staged.mesh);
            }
            worldBodies++;
        }
        if (staged.node != null) {
            byNode.put(staged.node, new Live(staged.obj, staged.shape, staged.mesh, staged.follow,
                staged.ownsShape, staged.motion, staged.prevPose, staged.compoundChildren,
                staged.compoundMeshes, staged.animatedChildren, staged.animatedRecordIndices,
                staged.animatedNodes, staged.animatedLoadPoses, staged.animatedChildPoses));
        }
    }

    /**
     * Re-pose followers whose pose actually changed. On the frame
     * path CellSceneBuilder.refreshMoved has already refreshed world
     * matrices and cleared node.moved (CellSceneBuilder.java:956-981)
     * before calling this, so the moved flag reads false there and
     * the pose delta against the cook-seeded cache decides; the
     * scripted-move path (CellSceneBuilder.applyScriptedMove) calls
     * this with moved still set and reposes immediately, mirroring
     * upstream's pending-flag whole-body teleport on commit
     * (object.cpp:67-83 @ f4bec41). Parked followers skip both the
     * re-pose and the AABB update. Any doubt (unknown motion with a
     * follow flag, contradictory motion/follow, missing or
     * non-finite cached pose) fails open to the old always-repose.
     *
     * <p>Compound bodies additionally re-pose their animated
     * children every pass, root moved or not, mirroring upstream's
     * per-step animateCollisionShapes (physicssystem.cpp:698-711
     * @ f4bec41): each resolved child takes
     * {@code updateChildTransform} only when its exact delta changed
     * (object.cpp:162-166), and the AABB updates only when the body
     * or a child actually moved. Unresolved children keep the
     * whole-body behavior above.
     */
    public static void syncFollowers() {
        if (world == null || byNode.isEmpty()) {
            return;
        }
        for (Map.Entry<SceneNode, Live> e : byNode.entrySet()) {
            syncEntry(e.getKey(), e.getValue());
        }
    }

    /**
     * Sync only this node's follower. Scripted moves call this per
     * move (upstream teleports in the same call); the full
     * {@link #syncFollowers()} scan per move made frames with many
     * moving scripted refs (119 SignRotate signs) cost a full
     * 2,500-body pass each.
     */
    public static void syncOne(SceneNode node) {
        if (world == null || node == null) {
            return;
        }
        Live live = byNode.get(node);
        if (live != null) {
            syncEntry(node, live);
        }
    }

    private static void syncEntry(SceneNode node, Live live) {
        KinematicBodyRules.Motion effective = live.motion != null
            ? live.motion : motionForFollow(live.follow);
        if (effective == KinematicBodyRules.Motion.BAKED_STATIC && !live.follow) {
            return;
        }
        // Unchanged-world shortcut: identical matrix values decompose
        // to the identical pose, so needsRepose would answer false.
        // Skipping the decompose for ~2.5k static followers per frame
        // saves the bulk of the sync scan. (BAKED_STATIC+follow
        // reposes unconditionally in shouldRepose, so it stays out.)
        if (effective != KinematicBodyRules.Motion.BAKED_STATIC && !node.moved
                && live.prevWorld != null) {
            boolean same = true;
            float[] wv = node.world.val;
            for (int i = 0; i < 16; i++) {
                if (live.prevWorld[i] != wv[i]) {
                    same = false;
                    break;
                }
            }
            if (same) {
                if (reposeAnimatedChildren(node, live)) {
                    world.updateSingleAabb(live.obj);
                }
                return;
            }
        }
        if (live.prevWorld == null) {
            live.prevWorld = new float[16];
        }
        System.arraycopy(node.world.val, 0, live.prevWorld, 0, 16);
        packPose(poseScratch, node.world);
        boolean reposed = shouldRepose(live.motion, live.follow, node.moved,
            live.prevPose, poseScratch);
        if (reposed) {
            followPose(node, live);
            if (live.prevPose == null || live.prevPose.length != KinematicBodyRules.POSE_COMPONENTS) {
                live.prevPose = poseScratch.clone();
            } else {
                System.arraycopy(poseScratch, 0, live.prevPose, 0, KinematicBodyRules.POSE_COMPONENTS);
            }
        }
        boolean childrenMoved = reposeAnimatedChildren(node, live);
        if (reposed || childrenMoved) {
            world.updateSingleAabb(live.obj);
        }
    }

    /**
     * Solid hull body for one actor at GL feet {@code (glX, feetY, glZ)}:
     * the cylinder or box from {@link ActorHullRules}. One body per
     * node, created here and moved in place on later calls, so a
     * re-stick or a per-frame sync never duplicates it. Changed
     * dimensions swap the shape on the same object. Bodies live in
     * the ACTOR group with the {@link #HULL_MASK}: the player motor
     * mask includes ACTOR (see {@link #initNatives}) and projectiles
     * sweep ACTOR, but floor raycasts and LOS use masks without
     * ACTOR, so placement by raycast is unaffected. Removal runs
     * through {@link #removeActorHull}, {@link #remove(SceneNode)},
     * and world disposal on cell unload.
     */
    public static void putActorHull(SceneNode node, ActorHullRules.Hull hull,
                                    float glX, float feetY, float glZ) {
        if (node == null || hull == null || world == null || physics == null) {
            return;
        }
        if (!hullFinite(glX) || !hullFinite(feetY) || !hullFinite(glZ)) {
            return;
        }
        HullBody live = hulls.get(node);
        if (live == null) {
            btCollisionShape shape = hullShape(hull);
            btCollisionObject obj = new btCollisionObject();
            obj.setCollisionShape(shape);
            obj.setCollisionFlags(btCollisionObject.CollisionFlags.CF_KINEMATIC_OBJECT);
            obj.setActivationState(DISABLE_DEACTIVATION);
            live = new HullBody(obj, shape, hull);
            hulls.put(node, live);
            physics.addObject(obj, ACTOR, HULL_MASK);
        } else if (!sameHullDims(live.hull, hull)) {
            btCollisionShape shape = hullShape(hull);
            live.obj.setCollisionShape(shape);
            live.shape.dispose();
            live.shape = shape;
            live.hull = hull;
        }
        hullPose(live, glX, feetY, glZ);
        world.updateSingleAabb(live.obj);
    }

    /** Move an existing hull body. No-op when the node has none. */
    public static void syncActorHull(SceneNode node, float glX, float feetY, float glZ) {
        if (node == null || world == null) {
            return;
        }
        HullBody live = hulls.get(node);
        if (live == null) {
            return;
        }
        if (!hullFinite(glX) || !hullFinite(feetY) || !hullFinite(glZ)) {
            return;
        }
        hullPose(live, glX, feetY, glZ);
        world.updateSingleAabb(live.obj);
    }

    /** Drop one actor's hull body. Safe when absent, like {@link #remove(SceneNode)}. */
    public static void removeActorHull(SceneNode node) {
        if (node == null) {
            return;
        }
        HullBody live = hulls.remove(node);
        if (live == null) {
            return;
        }
        if (physics != null) {
            physics.removeObject(live.obj);
        }
        live.obj.dispose();
        live.shape.dispose();
    }

    public static boolean hasActorHull(SceneNode node) {
        return node != null && hulls.containsKey(node);
    }

    /** Live actor hull bodies. Debug readout. */
    public static int actorHullCount() {
        return hulls.size();
    }

    private static void clearActorHulls() {
        if (hulls.isEmpty()) {
            return;
        }
        for (HullBody live : hulls.values()) {
            if (physics != null) {
                physics.removeObject(live.obj);
            }
            live.obj.dispose();
            live.shape.dispose();
        }
        hulls.clear();
    }

    private static btCollisionShape hullShape(ActorHullRules.Hull hull) {
        if (hull.shape() == ActorHullRules.Shape.CYLINDER) {
            return new btCylinderShape(new Vector3(hull.radius(), hull.halfZ(), hull.radius()));
        }
        return new btBoxShape(new Vector3(hull.halfX(), hull.halfZ(), hull.halfY()));
    }

    private static void hullPose(HullBody live, float glX, float feetY, float glZ) {
        // Bounding Box center offset (Batch AM): TES centerX along glX,
        // TES centerY flipped onto GL z (hull bodies never yaw today).
        tmpMat.setToTranslation(glX + live.hull.centerX(), feetY + live.hull.halfZ(),
            glZ - live.hull.centerY());
        live.obj.setWorldTransform(tmpMat);
    }

    private static boolean sameHullDims(ActorHullRules.Hull a, ActorHullRules.Hull b) {
        return a.shape() == b.shape()
            && Math.abs(a.halfX() - b.halfX()) <= 0.01f
            && Math.abs(a.halfY() - b.halfY()) <= 0.01f
            && Math.abs(a.halfZ() - b.halfZ()) <= 0.01f
            && Math.abs(a.centerX() - b.centerX()) <= 0.01f
            && Math.abs(a.centerY() - b.centerY()) <= 0.01f;
    }

    private static boolean hullFinite(float value) {
        return !Float.isNaN(value) && !Float.isInfinite(value);
    }

    private static final class HullBody {
        final btCollisionObject obj;
        btCollisionShape shape;
        ActorHullRules.Hull hull;

        HullBody(btCollisionObject obj, btCollisionShape shape, ActorHullRules.Hull hull) {
            this.obj = obj;
            this.shape = shape;
            this.hull = hull;
        }
    }

    /**
     * Player standing-on test for script-platform carry (batch next26):
     * motor grounded on exactly this node's live body. Terrain (id 0)
     * never matches a node. Upstream standing-on is set only by a
     * successful ground test (movementsolver.cpp:386-395 @ f4bec41).
     */
    public static boolean playerStandingOn(SceneNode groundNode) {
        if (motor == null || physics == null || groundNode == null || !motor.onGround()) {
            return false;
        }
        Live live = byNode.get(groundNode);
        return live != null && live.obj != null && physics.object(motor.groundId()) == live.obj;
    }

    /** True when the placed root carries an animated-compound follower set (doors, platforms). */
    public static boolean hasAnimatedChildren(SceneNode node) {
        Live live = node == null ? null : byNode.get(node);
        return live != null && live.animatedChildren != null;
    }

    public static boolean hitsPlayer(SceneNode node, float eyeX, float eyeY, float eyeZ) {
        Live live = node == null ? null : byNode.get(node);
        if (live == null || physics == null) {
            return false;
        }
        float centerY = eyeY - EYE_HEIGHT + HALF_H;
        if (motor == null || motor.capsule() == null) {
            return false;
        }
        return physics.contactPair(live.obj, eyeX, centerY, eyeZ, ACTOR, PLAYER_MASK, character.maxSlopeCos(),
            motor.capsule());
    }

    public static void remove(SceneNode node) {
        if (node == null) {
            return;
        }
        Live live = byNode.remove(node);
        if (live == null) {
            removeActorHull(node);
            return;
        }
        if (physics != null) {
            physics.removeObject(live.obj);
        }
        bodies.remove(live.obj);
        objectShapes.remove(live.shape);
        objectMeshes.remove(live.mesh);
        live.obj.dispose();
        if (live.ownsShape) {
            disposeCooked(live.shape, live.mesh, live.compoundChildren, live.compoundMeshes);
        }
        worldBodies = Math.max(0, worldBodies - 1);
        removeActorHull(node);
    }

    /** Remove the land bodies of one TES tile. Object bodies go through {@link #remove(SceneNode)}. */
    public static void removeLandTile(int gridX, int gridY) {
        long key = gridKey(gridX, gridY);
        for (int i = landTiles.size() - 1; i >= 0; i--) {
            if (landTiles.get(i) != key) {
                continue;
            }
            btCollisionObject obj = landObjs.remove(i);
            btBvhTriangleMeshShape shape = landShapes.remove(i);
            btTriangleIndexVertexArray mesh = landMeshes.remove(i);
            landTiles.remove(i);
            btIndexedMesh indexed = i < landIndexed.size() ? landIndexed.remove(i) : null;
            if (physics != null) {
                physics.removeObject(obj);
            }
            bodies.remove(obj);
            obj.dispose();
            shape.dispose();
            mesh.dispose();
            if (indexed != null) {
                indexed.dispose();
            }
            landBodies = Math.max(0, landBodies - 1);
        }
    }

    /** Forget ready marks for tiles leaving the active grid. Their bodies are removed separately. */
    public static void forgetTiles(Set<Long> tileKeys) {
        readyCells.removeAll(tileKeys);
    }

    public static void disposeStaged(Staged staged) {
        if (staged == null) {
            return;
        }
        staged.obj.dispose();
        if (staged.ownsShape) {
            disposeCooked(staged.shape, staged.mesh, staged.compoundChildren, staged.compoundMeshes);
        }
        if (staged.indexed != null) {
            staged.indexed.dispose();
        }
    }

    public static final class Staged {
        final btCollisionObject obj;
        final btCollisionShape shape;
        final btTriangleIndexVertexArray mesh;
        /** Compound child shapes for animated meshes (one per retained slice), or null for flat/land bodies. Owned with the body when {@link #ownsShape}. */
        final btBvhTriangleMeshShape[] compoundChildren;
        /** Per-child triangle meshes backing {@link #compoundChildren}, parallel, or null. */
        final btTriangleMesh[] compoundMeshes;
        /** Compound child indices flagged animated, re-posed per step by syncFollowers. Null unless compound. */
        final int[] animatedChildren;
        /** Geometry record index parallel to {@link #animatedChildren}. Null unless compound. */
        final int[] animatedRecordIndices;
        /** Live geometry node parallel to {@link #animatedChildren}; null entries unresolved (whole-body only). */
        final SceneNode[] animatedNodes;
        /** Baked load pose (16 floats, Matrix4.val layout) parallel to {@link #animatedChildren}; null entries unresolved. */
        final float[][] animatedLoadPoses;
        /** Last applied child transform vals parallel to {@link #animatedChildren}, identity at cook; exact-change gate. */
        final float[][] animatedChildPoses;
        final int group;
        final boolean land;
        final SceneNode node;
        final boolean follow;
        final btIndexedMesh indexed;
        /** False when the shape is shared by every copy of this mesh. Do not dispose it with the body. */
        final boolean ownsShape;
        /** TES tile this body belongs to, or {@code Long.MIN_VALUE} when untagged. */
        final long tileKey;
        /** How this body's pose tracks its node. Null only on legacy paths; see motionForFollow. */
        final KinematicBodyRules.Motion motion;
        /** Cook-time pose cache seed (ten components), or null when unseeded. Copied into Live at adopt. */
        final float[] prevPose;

        Staged(btCollisionObject obj, btBvhTriangleMeshShape shape, btTriangleIndexVertexArray mesh, int group,
            boolean land) {
            this(obj, shape, mesh, group, land, null, false, null, Long.MIN_VALUE, true);
        }

        Staged(btCollisionObject obj, btBvhTriangleMeshShape shape, btTriangleIndexVertexArray mesh, int group,
            boolean land, SceneNode node, boolean follow) {
            this(obj, shape, mesh, group, land, node, follow, null, Long.MIN_VALUE, true);
        }

        Staged(btCollisionObject obj, btBvhTriangleMeshShape shape, btTriangleIndexVertexArray mesh, int group,
            boolean land, SceneNode node, boolean follow, btIndexedMesh indexed) {
            this(obj, shape, mesh, group, land, node, follow, indexed, Long.MIN_VALUE, true);
        }

        Staged(btCollisionObject obj, btBvhTriangleMeshShape shape, btTriangleIndexVertexArray mesh, int group,
            boolean land, SceneNode node, boolean follow, btIndexedMesh indexed, long tileKey, boolean ownsShape) {
            this(obj, shape, mesh, group, land, node, follow, indexed, tileKey, ownsShape,
                motionForFollow(follow), null, null, null, null, null, null, null, null);
        }

        Staged(btCollisionObject obj, btCollisionShape shape, btTriangleIndexVertexArray mesh, int group,
            boolean land, SceneNode node, boolean follow, btIndexedMesh indexed, long tileKey, boolean ownsShape,
            KinematicBodyRules.Motion motion, float[] prevPose,
            btBvhTriangleMeshShape[] compoundChildren, btTriangleMesh[] compoundMeshes,
            int[] animatedChildren, int[] animatedRecordIndices,
            SceneNode[] animatedNodes, float[][] animatedLoadPoses, float[][] animatedChildPoses) {
            this.obj = obj;
            this.shape = shape;
            this.mesh = mesh;
            this.compoundChildren = compoundChildren;
            this.compoundMeshes = compoundMeshes;
            this.animatedChildren = animatedChildren;
            this.animatedRecordIndices = animatedRecordIndices;
            this.animatedNodes = animatedNodes;
            this.animatedLoadPoses = animatedLoadPoses;
            this.animatedChildPoses = animatedChildPoses;
            this.group = group;
            this.land = land;
            this.node = node;
            this.follow = follow;
            this.indexed = indexed;
            this.tileKey = tileKey;
            this.ownsShape = ownsShape;
            this.motion = motion;
            this.prevPose = prevPose;
        }
    }

    private static final class Live {
        final btCollisionObject obj;
        final btCollisionShape shape;
        final btTriangleIndexVertexArray mesh;
        /** Compound child shapes when this body was cooked as a compound, else null. Owned with the body when {@link #ownsShape}. */
        final btBvhTriangleMeshShape[] compoundChildren;
        /** Per-child triangle meshes backing {@link #compoundChildren}, parallel, or null. */
        final btTriangleMesh[] compoundMeshes;
        /** Compound child indices flagged animated at cook, re-posed per step. Null unless compound. */
        final int[] animatedChildren;
        /** Geometry record index parallel to {@link #animatedChildren}. Null unless compound. */
        final int[] animatedRecordIndices;
        /** Live geometry node parallel to {@link #animatedChildren}; null entries unresolved. */
        final SceneNode[] animatedNodes;
        /** Baked load pose (16 floats, Matrix4.val layout) parallel to {@link #animatedChildren}; null entries unresolved. */
        final float[][] animatedLoadPoses;
        /** Last applied child transform vals parallel to {@link #animatedChildren}; mutated by the per-step re-pose. */
        final float[][] animatedChildPoses;
        final boolean follow;
        /** False for shapes shared by every copy of a mesh. Removing this body must not dispose them. */
        final boolean ownsShape;
        /** How this body tracks its node; null means derive from follow (see motionForFollow). */
        final KinematicBodyRules.Motion motion;
        /**
         * Last re-posed pose, ten components as in
         * {@link KinematicBodyRules#POSE_COMPONENTS}, seeded at cook.
         * Null or malformed fails open to re-pose and is rebuilt on
         * the next re-pose. Owned by this Live (cloned at adopt).
         */
        float[] prevPose;

        /** Last world-matrix values seen by syncEntry (16 floats); null until first sync. */
        float[] prevWorld;

        Live(btCollisionObject obj, btCollisionShape shape, btTriangleIndexVertexArray mesh, boolean follow,
            boolean ownsShape, KinematicBodyRules.Motion motion, float[] prevPose,
            btBvhTriangleMeshShape[] compoundChildren, btTriangleMesh[] compoundMeshes,
            int[] animatedChildren, int[] animatedRecordIndices,
            SceneNode[] animatedNodes, float[][] animatedLoadPoses, float[][] animatedChildPoses) {
            this.obj = obj;
            this.shape = shape;
            this.mesh = mesh;
            this.compoundChildren = compoundChildren;
            this.compoundMeshes = compoundMeshes;
            this.animatedChildren = animatedChildren;
            this.animatedRecordIndices = animatedRecordIndices;
            this.animatedNodes = animatedNodes;
            this.animatedLoadPoses = animatedLoadPoses;
            this.animatedChildPoses = animatedChildPoses;
            this.follow = follow;
            this.ownsShape = ownsShape;
            this.motion = motion;
            this.prevPose = prevPose != null && prevPose.length == KinematicBodyRules.POSE_COMPONENTS
                ? prevPose.clone() : null;
        }
    }

    /**
     * Down-sweep probe mirroring {@link #snapSpawn}: true when a
     * walkable floor lies within the snap reach below the eye's feet.
     * Used to skip arrival spawns that hang over a void in the data.
     */
    public static boolean probeFloorAt(Vector3 eye, boolean interior) {
        if (!hasPhysics()) {
            return false;
        }
        float origin = eye.y - EYE_HEIGHT;
        SweepHit best = motor.hit();
        if (interior) {
            motor.sweepDown(eye.x, origin + 8f, eye.z, STEP_DOWN + 96f);
            return best.ok && best.walkable && best.y <= origin + 8f;
        }
        motor.sweepDown(eye.x, origin + 256f, eye.z, 512f);
        return best.ok && best.walkable;
    }

    public static void snapSpawn(Vector3 eye, boolean interior) {
        if (!hasPhysics()) {
            return;
        }
        motor.setVertical(0f);
        float origin = eye.y - EYE_HEIGHT;
        float feet = origin;
        SweepHit best = motor.hit();
        if (interior) {
            motor.sweepDown(eye.x, origin + 8f, eye.z, STEP_DOWN + 96f);
            if (best.ok && best.walkable && best.y <= origin + 8f) {
                feet = best.y + GROUND_OFFSET;
            }
        } else {
            motor.sweepDown(eye.x, origin + 256f, eye.z, 512f);
            if (best.ok && best.walkable) {
                feet = best.y + GROUND_OFFSET;
            }
        }
        motor.sweepUp(eye.x, feet, eye.z, 8f);
        if (best.ok && feet + HEIGHT > best.y - MARGIN) {
            feet = best.y - HEIGHT - MARGIN;
        }
        eye.y = feet + EYE_HEIGHT;
        copyMotor(eye.x, feet, eye.z);
    }

    /**
     * Player camera walk. The engine motor sweeps, steps, and slides.
     * The capsule is not added as a body.
     */
    public static void move(Vector3 eye, float dx, float dy, float dz, float dt) {
        move(eye, dx, dy, dz, dt, 1f);
    }

    /** Move with a gravity multiplier (0 while swimming; batch next24 slice 1). */
    public static void move(Vector3 eye, float dx, float dy, float dz, float dt, float gravityScale) {
        if (!hasPhysics()) {
            if (motor != null) {
                motor.setVertical(0f);
            }
            return;
        }
        motor.settings().setGravityScale(gravityScale);
        motor.move(eye, dx, dy, dz, dt);
        lastVx = motor.lastVx();
        lastVz = motor.lastVz();
        onGround = motor.onGround();
        floorY = motor.floorY();
        ceilY = motor.ceilY();
    }

    private static void copyMotor(float x, float feet, float z) {
        motor.refresh(x, feet, z);
        onGround = motor.onGround();
        floorY = motor.floorY();
        ceilY = motor.ceilY();
    }

    /**
     * True when land or a static mesh sits strictly between the two points.
     * The crosshair uses this so a wall hides an NPC's name.
     */
    public static boolean blockedSegment(float x0, float y0, float z0, float x1, float y1, float z1) {
        if (physics == null || bodies.isEmpty()) {
            return false;
        }
        return physics.blocked(x0, y0, z0, x1, y1, z1, ACTOR, PLAYER_MASK);
    }

    /** Camera pull-in query: world plus camera-only bodies, no actors
     *  (camera.cpp:53-55 @ f4bec41: mask (Default&~Actor)|CameraOnly). */
    public static boolean cameraSegment(float x0, float y0, float z0,
            float x1, float y1, float z1) {
        if (physics == null || bodies.isEmpty()) {
            return false;
        }
        return physics.blocked(x0, y0, z0, x1, y1, z1, ACTOR, PLAYER_MASK | CAMERA);
    }

    private static final Vector3 aabbMin = new Vector3();
    private static final Vector3 aabbMax = new Vector3();
    private static final Matrix4 aabbMat = new Matrix4();

    /**
     * TEMP wall hunt for the F3 dump: the node bodies whose AABB comes
     * closest to the standing capsule axis, nearest first. Clearance is
     * AABB distance minus the capsule radius; an exclamation mark means
     * the capsule contact test says that body is actually touching.
     * The offset is the AABB centre relative to the player, in GL units.
     */
    public static String nearBodiesSummary(float glX, float glZ, float feetY, float eyeY) {
        if (world == null || byNode.isEmpty()) {
            return "-";
        }
        float top = feetY + HEIGHT;
        float[] clear = new float[6];
        SceneNode[] nodes = new SceneNode[6];
        float[] cenX = new float[6];
        float[] cenZ = new float[6];
        int n = 0;
        for (Map.Entry<SceneNode, Live> e : byNode.entrySet()) {
            Live live = e.getValue();
            live.obj.getWorldTransform(aabbMat);
            live.shape.getAabb(aabbMat, aabbMin, aabbMax);
            float dx = glX < aabbMin.x ? aabbMin.x - glX : glX > aabbMax.x ? glX - aabbMax.x : 0f;
            float dz = glZ < aabbMin.z ? aabbMin.z - glZ : glZ > aabbMax.z ? glZ - aabbMax.z : 0f;
            float dy = top < aabbMin.y ? aabbMin.y - top : feetY > aabbMax.y ? feetY - aabbMax.y : 0f;
            float c = (float) Math.sqrt(dx * dx + dy * dy + dz * dz) - RADIUS;
            int at;
            if (n < 6) {
                at = n;
            } else {
                at = 0;
                for (int i = 1; i < 6; i++) {
                    if (clear[i] > clear[at]) {
                        at = i;
                    }
                }
                if (c >= clear[at]) {
                    continue;
                }
            }
            clear[at] = c;
            nodes[at] = e.getKey();
            cenX[at] = (aabbMin.x + aabbMax.x) * 0.5f - glX;
            cenZ[at] = (aabbMin.z + aabbMax.z) * 0.5f - glZ;
            n++;
        }
        int kept = Math.min(n, 6);
        for (int i = 0; i < kept; i++) {
            for (int j = i + 1; j < kept; j++) {
                if (clear[j] < clear[i]) {
                    float fc = clear[i];
                    clear[i] = clear[j];
                    clear[j] = fc;
                    SceneNode sn = nodes[i];
                    nodes[i] = nodes[j];
                    nodes[j] = sn;
                    float fx = cenX[i];
                    cenX[i] = cenX[j];
                    cenX[j] = fx;
                    float fz = cenZ[i];
                    cenZ[i] = cenZ[j];
                    cenZ[j] = fz;
                }
            }
        }
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < kept; i++) {
            if (out.length() > 0) {
                out.append(' ');
            }
            SceneNode node = nodes[i];
            out.append(node != null && node.name != null && !node.name.isEmpty() ? node.name : "?")
                .append(" c").append((int) clear[i])
                .append(" r(").append((int) cenX[i]).append(',').append((int) cenZ[i]).append(')');
            if (node != null && clear[i] < 80f && hitsPlayer(node, glX, eyeY, glZ)) {
                out.append('!');
            }
        }
        return out.length() == 0 ? "-" : out.toString();
    }

    private static final String[] DIR_NAMES = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};
    /** GL (x, z) per name. North is -z, matching the walk probe's compass. */
    private static final float[][] DIR_GL = {
        {0f, -1f}, {0.7071f, -0.7071f}, {1f, 0f}, {0.7071f, 0.7071f},
        {0f, 1f}, {-0.7071f, 0.7071f}, {-1f, 0f}, {-0.7071f, -0.7071f}
    };
    private static final float[] DIR_LENS = {46f, 110f, 240f};

    /**
     * TEMP wall hunt for the F3 dump: segment casts from the capsule axis
     * at height y in eight directions. The number is the shortest cast
     * that hit something (46 is just past the capsule surface); a dash
     * means clear to 240.
     */
    public static String dirBlockSummary(float glX, float glZ, float y) {
        if (physics == null) {
            return "-";
        }
        StringBuilder out = new StringBuilder();
        for (int d = 0; d < 8; d++) {
            if (d > 0) {
                out.append(' ');
            }
            out.append(DIR_NAMES[d]);
            String mark = "-";
            for (float len : DIR_LENS) {
                float ex = glX + DIR_GL[d][0] * len;
                float ez = glZ + DIR_GL[d][1] * len;
                if (blockedSegment(glX, y, glZ, ex, y, ez)) {
                    mark = Integer.toString((int) len);
                    break;
                }
            }
            out.append(mark);
        }
        return out.toString();
    }

    /**
     * Closest fraction where a small sphere swept from one point to another
     * meets world geometry, or -1 when the path is clear. One shared shape
     * and hit scratch, so projectile steps allocate nothing.
     */
    public static float projectileSweep(float x0, float y0, float z0, float x1, float y1, float z1) {
        if (physics == null || bodies.isEmpty() || projectileShape == null) {
            return -1f;
        }
        physics.sweepCenters(x0, y0, z0, x1, y1, z1, PROJECTILE, WORLD | HEIGHT_MAP | ACTOR, 0f,
            projectileShape, 0, 0f, projectileHit);
        return projectileHit.ok ? projectileHit.fraction : -1f;
    }

    private static void addLandMesh(LandRecord land) {
        Staged staged = cookLandMesh(land);
        if (staged != null) {
            adopt(staged);
        }
    }

    private static Staged cookLandMesh(LandRecord land) {
        PerfTrace.begin("load.cook");
        PerfTrace.detail("land " + land.gridX + "," + land.gridY);
        try {
            return cookLandMeshBody(land);
        } finally {
            PerfTrace.end();
        }
    }

    private static Staged cookLandMeshBody(LandRecord land) {
        int n = LandRecord.SIZE;
        int vertCount = n * n;
        int quads = (n - 1) * (n - 1);
        FloatBuffer verts = BufferUtils.newFloatBuffer(vertCount * 3);
        ShortBuffer indices = BufferUtils.newShortBuffer(quads * 6);
        float originX = land.gridX * (float) LandRecord.CELL_SIZE;
        float originY = land.gridY * (float) LandRecord.CELL_SIZE;
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                float tesX = originX + x * STEP;
                float tesY = originY + y * STEP;
                verts.put(tesX);
                verts.put(land.height(x, y));
                verts.put(-tesY);
            }
        }
        verts.flip();
        for (int y = 0; y < n - 1; y++) {
            for (int x = 0; x < n - 1; x++) {
                int i00 = y * n + x;
                int i10 = i00 + 1;
                int i01 = i00 + n;
                int i11 = i01 + 1;
                indices.put((short) i00);
                indices.put((short) i10);
                indices.put((short) i01);
                indices.put((short) i10);
                indices.put((short) i11);
                indices.put((short) i01);
            }
        }
        indices.flip();
        // One upload. A JNI call per triangle was the ~70ms hitch on each land tile.
        Object keep = new Object[] { verts, indices };
        btIndexedMesh indexed = new btIndexedMesh();
        indexed.set(keep, verts, 12, vertCount, 0, indices, 0, quads * 6);
        btTriangleIndexVertexArray mesh = new btTriangleIndexVertexArray();
        mesh.addIndexedMesh(indexed);
        btBvhTriangleMeshShape shape = new btBvhTriangleMeshShape(mesh, true, true);
        btCollisionObject obj = new btCollisionObject();
        obj.setCollisionShape(shape);
        obj.setCollisionFlags(btCollisionObject.CollisionFlags.CF_STATIC_OBJECT);
        tmpMat.idt();
        obj.setWorldTransform(tmpMat);
        return new Staged(obj, shape, mesh, HEIGHT_MAP, true, null, false, indexed,
            gridKey(land.gridX, land.gridY), true);
    }

    private static void addObjectMesh(CollisionMesh.Pending pnd) {
        Staged staged = cookObjectMesh(pnd);
        if (staged != null) {
            adopt(staged);
        }
    }

    private static Staged cookObjectMesh(CollisionMesh.Pending pnd) {
        PerfTrace.begin("load.cook");
        if (pnd.node != null && pnd.node.name != null) {
            PerfTrace.detail(pnd.node.name);
        }
        try {
            return cookObjectMeshBody(pnd);
        } finally {
            PerfTrace.end();
        }
    }

    /** Body group by visual collision type (physicssystem.cpp:423-433 @ f4bec41). */
    private static int groupFor(CollisionMesh mesh) {
        return switch (mesh.visualCollision) {
            case CAMERA -> CAMERA;
            case DEFAULT -> VISUAL;
            case NONE -> WORLD;
        };
    }

    /**
     * Recompute {@code node.world} from its ancestors before a cook
     * or debug snapshot reads it. Streaming places nodes and cooks
     * bodies in the same pump window, before the render-prep
     * updateWorld pass, so a fresh node's world can still be
     * identity: baked-static bodies then freeze at the wrong pose
     * (syncFollowers never reposes them) and the collider overlay
     * snapshots stretched triangles.
     */
    static void refreshWorld(SceneNode node) {
        if (node == null) {
            return;
        }
        // Compose only this node's ancestor chain (no subtree walk:
        // SceneNode.updateWorld recurses into every child, and the
        // chain top is the root, so delegating to it per cook made
        // loading quadratic in scene size).
        java.util.List<SceneNode> chain = new java.util.ArrayList<>();
        for (SceneNode n = node; n != null; n = n.parent) {
            chain.add(n);
        }
        Matrix4 w = new Matrix4();
        for (int i = chain.size() - 1; i >= 0; i--) {
            SceneNode n = chain.get(i);
            n.world.set(w).mul(n.local);
            w.set(n.world);
        }
    }

    private static Staged cookObjectMeshBody(CollisionMesh.Pending pnd) {
        refreshWorld(pnd.node);
        float[] tris = pnd.mesh.tris;
        if (tris.length < 9) {
            return null;
        }
        boolean animated = pnd.mesh.hasAnimatedGeometry();
        CollisionMesh.GeometrySlice[] slices = animated ? compoundSlices(tris, pnd.mesh.geometries) : null;
        if (slices != null) {
            Staged compound = tryCookCompound(pnd, tris, slices);
            if (compound != null) {
                return compound;
            }
            // Fail open: fall through to the flat unique cook below.
        }
        if (useSharedShape(pnd.live, animated)) {
            pnd.node.world.getTranslation(tmpT);
            pnd.node.world.getRotation(tmpQ, true);
            pnd.node.world.getScale(tmpS);
            SharedShape shared = sharedShape(pnd.mesh, tmpS);
            btCollisionObject obj = new btCollisionObject();
            obj.setCollisionShape(shared.shape);
            obj.setCollisionFlags(btCollisionObject.CollisionFlags.CF_STATIC_OBJECT);
            tmpMat.set(tmpT, tmpQ, ones);
            obj.setWorldTransform(tmpMat);
            return new Staged(obj, shared.shape, shared.mesh, groupFor(pnd.mesh), false, pnd.node, false, null,
                gridKey(pnd.gridX, pnd.gridY), false, KinematicBodyRules.Motion.BAKED_STATIC,
                poseArray(pnd.node.world), null, null, null, null, null, null, null);
        }
        btTriangleMesh mesh = new btTriangleMesh();
        for (int i = 0; i + 8 < tris.length; i += 9) {
            va.set(tris[i], tris[i + 1], tris[i + 2]);
            vb.set(tris[i + 3], tris[i + 4], tris[i + 5]);
            vc.set(tris[i + 6], tris[i + 7], tris[i + 8]);
            mesh.addTriangle(va, vb, vc, false);
            mesh.addTriangle(va, vc, vb, false);
        }
        if (mesh.getNumTriangles() == 0) {
            mesh.dispose();
            return null;
        }
        btBvhTriangleMeshShape shape = new btBvhTriangleMeshShape(mesh, true, true);
        btCollisionObject obj = new btCollisionObject();
        obj.setCollisionShape(shape);
        obj.setCollisionFlags(btCollisionObject.CollisionFlags.CF_STATIC_OBJECT);
        followPose(pnd.node, obj, shape);
        return new Staged(obj, shape, mesh, groupFor(pnd.mesh), false, pnd.node, true, null,
            gridKey(pnd.gridX, pnd.gridY), true,
            pnd.mesh.hasAnimatedGeometry() ? KinematicBodyRules.Motion.ANIMATED_SHAPES
                : KinematicBodyRules.Motion.FOLLOW_TELEPORT,
            poseArray(pnd.node.world), null, null, null, null, null, null, null);
    }

    /**
     * Cook one animated mesh as a compound with one child per retained
     * non-avoid slice (upstream bulletnifloader.cpp:311-325 @ f4bec41:
     * one addChildShape per geometry, animated children recorded by
     * record index at :316-317). Slice triangles are already baked in
     * mesh-root space (CollisionMesh.walk folds every ancestor and the
     * geometry's own transform into the emitted verts), so each child
     * takes the identity transform where upstream carries the composed
     * geometry transform (bulletnifloader.cpp:286-309 @ f4bec41) on
     * geometry-local verts. Returns null (disposing partial work) when
     * a slice cooks to no triangles, so the caller fails open to the
     * flat cook.
     */
    private static Staged tryCookCompound(CollisionMesh.Pending pnd, float[] tris,
            CollisionMesh.GeometrySlice[] slices) {
        btCompoundShape compound = new btCompoundShape();
        btBvhTriangleMeshShape[] children = new btBvhTriangleMeshShape[slices.length];
        btTriangleMesh[] meshes = new btTriangleMesh[slices.length];
        for (int i = 0; i < slices.length; i++) {
            CollisionMesh.GeometrySlice slice = slices[i];
            btTriangleMesh mesh = new btTriangleMesh();
            int end = slice.triOffset + slice.triLength;
            for (int t = slice.triOffset; t + 8 < end; t += 9) {
                va.set(tris[t], tris[t + 1], tris[t + 2]);
                vb.set(tris[t + 3], tris[t + 4], tris[t + 5]);
                vc.set(tris[t + 6], tris[t + 7], tris[t + 8]);
                mesh.addTriangle(va, vb, vc, false);
                mesh.addTriangle(va, vc, vb, false);
            }
            if (mesh.getNumTriangles() == 0) {
                mesh.dispose();
                disposeCooked(compound, null, children, meshes);
                return null;
            }
            meshes[i] = mesh;
            children[i] = new btBvhTriangleMeshShape(mesh, true, true);
            compound.addChildShape(compoundChildTransform(), children[i]);
        }
        compound.recalculateLocalAabb();
        btCollisionObject obj = new btCollisionObject();
        obj.setCollisionShape(compound);
        obj.setCollisionFlags(btCollisionObject.CollisionFlags.CF_STATIC_OBJECT);
        followPose(pnd.node, obj, compound);
        int[] animatedChildren = animatedChildIndices(slices);
        int[] animatedRecordIndices = animatedRecordIndices(slices, animatedChildren);
        return new Staged(obj, compound, null, groupFor(pnd.mesh), false, pnd.node, true, null,
            gridKey(pnd.gridX, pnd.gridY), true, KinematicBodyRules.Motion.ANIMATED_SHAPES,
            poseArray(pnd.node.world), children, meshes, animatedChildren,
            animatedRecordIndices,
            animatedNodesFor(pnd.animatedNodes, animatedRecordIndices),
            animatedLoadPosesFor(slices, animatedChildren),
            identityChildPoses(animatedChildren));
    }

    /** Dispose one body's owned shape resources: flat shape+mesh, or compound children then the compound. */
    private static void disposeCooked(btCollisionShape shape, btTriangleIndexVertexArray mesh,
            btBvhTriangleMeshShape[] children, btTriangleMesh[] meshes) {
        if (children != null) {
            for (int i = 0; i < children.length; i++) {
                if (children[i] != null) {
                    children[i].dispose();
                }
                if (meshes != null && meshes[i] != null) {
                    meshes[i].dispose();
                }
            }
        }
        if (shape != null) {
            shape.dispose();
        }
        if (children == null && mesh != null) {
            mesh.dispose();
        }
    }

    /** The shared-shape cache serves only baked-static bodies: animated meshes always cook unique. */
    static boolean useSharedShape(boolean live, boolean animated) {
        return !live && !animated;
    }

    /**
     * Retained non-avoid slices for compound cooking, in child order,
     * or null when slice data is missing or inconsistent (fail open
     * to the flat cook). Valid means: every non-avoid slice's
     * childIndex matches its filtered position, slices hold at least
     * one full triangle, triLength is a whole number of triangles,
     * and slices tile {@code tris} contiguously from 0 with no gap,
     * overlap, or trailing floats. Pure; no natives.
     */
    static CollisionMesh.GeometrySlice[] compoundSlices(float[] tris,
            CollisionMesh.GeometrySlice[] geometries) {
        if (tris == null || tris.length < 9 || geometries == null || geometries.length == 0) {
            return null;
        }
        List<CollisionMesh.GeometrySlice> out = new ArrayList<>();
        int expectOffset = 0;
        for (CollisionMesh.GeometrySlice slice : geometries) {
            if (slice == null || slice.avoid) {
                continue;
            }
            if (slice.childIndex != out.size() || slice.triLength < 9 || slice.triLength % 9 != 0
                    || slice.triOffset != expectOffset) {
                return null;
            }
            expectOffset += slice.triLength;
            if (expectOffset > tris.length) {
                return null;
            }
            out.add(slice);
        }
        if (out.isEmpty() || expectOffset != tris.length) {
            return null;
        }
        return out.toArray(new CollisionMesh.GeometrySlice[0]);
    }

    /** Compound child indices whose slice is animated. Null in, null out. */
    static int[] animatedChildIndices(CollisionMesh.GeometrySlice[] slices) {
        if (slices == null) {
            return null;
        }
        int count = 0;
        for (CollisionMesh.GeometrySlice slice : slices) {
            if (slice != null && slice.animated) {
                count++;
            }
        }
        int[] out = new int[count];
        int at = 0;
        for (int i = 0; i < slices.length; i++) {
            if (slices[i] != null && slices[i].animated) {
                out[at++] = i;
            }
        }
        return out;
    }

    /** Geometry record index per entry of {@code animatedChildren}. */
    static int[] animatedRecordIndices(CollisionMesh.GeometrySlice[] slices, int[] animatedChildren) {
        if (slices == null || animatedChildren == null) {
            return null;
        }
        int[] out = new int[animatedChildren.length];
        for (int i = 0; i < animatedChildren.length; i++) {
            out[i] = slices[animatedChildren[i]].recordIndex;
        }
        return out;
    }

    /**
     * Live geometry node per entry of {@code animatedRecordIndices},
     * or null entries where placement resolved none (whole-body
     * only for those children). Null indices in, null out.
     */
    static SceneNode[] animatedNodesFor(Map<Integer, SceneNode> byRecord,
            int[] animatedRecordIndices) {
        if (animatedRecordIndices == null) {
            return null;
        }
        SceneNode[] out = new SceneNode[animatedRecordIndices.length];
        if (byRecord != null) {
            for (int i = 0; i < animatedRecordIndices.length; i++) {
                out[i] = byRecord.get(animatedRecordIndices[i]);
            }
        }
        return out;
    }

    /**
     * Baked load pose per entry of {@code animatedChildren}, cloned
     * from the slices so later bake-array mutation cannot move the
     * retained pose. Null entries where a slice carries no load pose.
     */
    static float[][] animatedLoadPosesFor(CollisionMesh.GeometrySlice[] slices,
            int[] animatedChildren) {
        if (slices == null || animatedChildren == null) {
            return null;
        }
        float[][] out = new float[animatedChildren.length][];
        for (int i = 0; i < animatedChildren.length; i++) {
            CollisionMesh.GeometrySlice slice = slices[animatedChildren[i]];
            if (slice != null && slice.loadPose != null && slice.loadPose.length == 16) {
                out[i] = slice.loadPose.clone();
            }
        }
        return out;
    }

    /** Identity matrix in {@link Matrix4#val} layout (16 floats). */
    static float[] identityPose16() {
        float[] v = new float[16];
        v[0] = v[5] = v[10] = v[15] = 1f;
        return v;
    }

    /** One fresh identity child pose per animated child; the exact-change gate seed. */
    static float[][] identityChildPoses(int[] animatedChildren) {
        if (animatedChildren == null) {
            return null;
        }
        float[][] out = new float[animatedChildren.length][];
        for (int i = 0; i < out.length; i++) {
            out[i] = identityPose16();
        }
        return out;
    }

    /**
     * Exact equality over two 16-float poses, mirroring upstream's
     * {@code !(transform == childTransform)} gate (object.cpp:162
     * @ f4bec41, and {@link #REPOSE_EPSILON} zero whole-body). Null,
     * short, or unequal arrays read as changed.
     */
    static boolean samePose(float[] a, float[] b) {
        if (a == null || b == null || a.length != 16 || b.length != 16) {
            return false;
        }
        for (int i = 0; i < 16; i++) {
            if (a[i] != b[i]) {
                return false;
            }
        }
        return true;
    }

    /**
     * {@code node} world relative to the instance root:
     * inverse(root world) times node world, the analogue of
     * upstream's base-node-relative local-to-world path
     * (object.cpp:138,143 @ f4bec41). Fresh matrix, or null when
     * either node is missing or the root world is singular (fail
     * open to whole-body posing).
     */
    static Matrix4 relativePose(SceneNode root, SceneNode node) {
        if (root == null || node == null) {
            return null;
        }
        float[] inv = root.world.val.clone();
        if (!Matrix4.inv(inv)) {
            return null;
        }
        Matrix4 rel = new Matrix4().set(inv);
        rel.mul(node.world);
        return rel;
    }

    /**
     * Compound child delta for one animated child: live relative
     * pose times inverse baked load pose. Upstream stores the
     * relative pose itself under geometry-local verts
     * (object.cpp:143-151,162-166 @ f4bec41); here slice verts are
     * baked in mesh-root space under identity child transforms, so
     * the delta carries the motion since load. Relative scale rides
     * in the matrix; child shape local scaling stays one. Fresh
     * matrix, or null on missing or singular input (fail open).
     */
    static Matrix4 childDelta(Matrix4 liveRel, float[] loadPose) {
        if (liveRel == null || loadPose == null || loadPose.length != 16) {
            return null;
        }
        float[] inv = loadPose.clone();
        if (!Matrix4.inv(inv)) {
            return null;
        }
        Matrix4 delta = new Matrix4().set(liveRel.val);
        delta.mul(new Matrix4().set(inv));
        return delta;
    }

    /**
     * Per-step animated-child re-pose for one compound body
     * (object.cpp:109-169 @ f4bec41): apply each resolved child's
     * delta only when it differs exactly from the last applied
     * child pose. Returns true when any child transform changed, so
     * the caller refreshes the body AABB (physicssystem.cpp:700-705
     * @ f4bec41). Unresolved nodes, poses, or matrices skip their
     * child; non-compound bodies no-op.
     */
    private static boolean reposeAnimatedChildren(SceneNode root, Live live) {
        if (root == null || live.animatedChildren == null || live.animatedNodes == null
                || live.animatedLoadPoses == null || live.animatedChildPoses == null
                || !(live.shape instanceof btCompoundShape compound)) {
            return false;
        }
        int count = Math.min(live.animatedChildren.length,
            Math.min(live.animatedNodes.length,
                Math.min(live.animatedLoadPoses.length, live.animatedChildPoses.length)));
        boolean changed = false;
        for (int i = 0; i < count; i++) {
            SceneNode node = live.animatedNodes[i];
            float[] loadPose = live.animatedLoadPoses[i];
            if (node == null || loadPose == null) {
                continue;
            }
            Matrix4 delta = childDelta(relativePose(root, node), loadPose);
            if (delta == null || samePose(live.animatedChildPoses[i], delta.val)) {
                continue;
            }
            compound.updateChildTransform(live.animatedChildren[i], delta);
            live.animatedChildPoses[i] = delta.val.clone();
            changed = true;
        }
        return changed;
    }

    /**
     * Child transform for a freshly cooked slice: identity. Slice
     * verts are already baked into mesh-root space, unlike upstream's
     * geometry-local verts under a composed child transform
     * (bulletnifloader.cpp:286-309 @ f4bec41). Fresh instance per
     * child; reposeAnimatedChildren replaces resolved children from
     * live node matrices per step.
     */
    static Matrix4 compoundChildTransform() {
        return new Matrix4();
    }

    /** One local-space shape per mesh and scale. Main thread only. Kept for the whole process. */
    private static SharedShape sharedShape(CollisionMesh col, Vector3 scale) {
        ShapeKey key = new ShapeKey(col, scale);
        SharedShape hit = sharedShapes.get(key);
        if (hit != null) {
            return hit;
        }
        float[] src = col.tris;
        btTriangleMesh mesh = new btTriangleMesh();
        for (int i = 0; i + 8 < src.length; i += 9) {
            va.set(src[i], src[i + 1], src[i + 2]);
            vb.set(src[i + 3], src[i + 4], src[i + 5]);
            vc.set(src[i + 6], src[i + 7], src[i + 8]);
            mesh.addTriangle(va, vb, vc, false);
            mesh.addTriangle(va, vc, vb, false);
        }
        btBvhTriangleMeshShape shape = new btBvhTriangleMeshShape(mesh, true, true);
        shape.setLocalScaling(new Vector3(scale));
        SharedShape shared = new SharedShape(shape, mesh);
        sharedShapes.put(key, shared);
        return shared;
    }

    private static final class SharedShape {
        final btBvhTriangleMeshShape shape;
        final btTriangleMesh mesh;

        SharedShape(btBvhTriangleMeshShape shape, btTriangleMesh mesh) {
            this.shape = shape;
            this.mesh = mesh;
        }
    }

    private static final class ShapeKey {
        final CollisionMesh mesh;
        final int sx;
        final int sy;
        final int sz;

        ShapeKey(CollisionMesh mesh, Vector3 scale) {
            this.mesh = mesh;
            this.sx = Math.round(scale.x * 1000f);
            this.sy = Math.round(scale.y * 1000f);
            this.sz = Math.round(scale.z * 1000f);
        }

        @Override
        public boolean equals(Object other) {
            if (!(other instanceof ShapeKey key)) {
                return false;
            }
            return mesh == key.mesh && sx == key.sx && sy == key.sy && sz == key.sz;
        }

        @Override
        public int hashCode() {
            return System.identityHashCode(mesh) * 31 + sx * 17 + sy * 13 + sz;
        }
    }

    /**
     * Motion for a body whose classification was never threaded:
     * the shipped follow flag, unchanged (follow teleports, anything
     * else stays baked). Package-private and pure so the pose-cache
     * gate is testable without GL or Bullet natives.
     */
    static KinematicBodyRules.Motion motionForFollow(boolean follow) {
        return follow ? KinematicBodyRules.Motion.FOLLOW_TELEPORT : KinematicBodyRules.Motion.BAKED_STATIC;
    }

    /**
     * Pure re-pose gate for one follower. Unknown motion derives
     * from the follow flag exactly as shipped; baked bodies never
     * re-pose unless the follow flag contradicts the motion, which
     * fails open to today's always-repose. Follow and animated
     * bodies delegate to {@link KinematicBodyRules#needsRepose} with
     * {@link #REPOSE_EPSILON}, which itself fails open on missing,
     * short, or non-finite pose data.
     */
    static boolean shouldRepose(KinematicBodyRules.Motion motion, boolean follow, boolean nodeMoved,
            float[] previousPose, float[] currentPose) {
        KinematicBodyRules.Motion effective = motion != null ? motion : motionForFollow(follow);
        if (effective == KinematicBodyRules.Motion.BAKED_STATIC) {
            return follow;
        }
        return KinematicBodyRules.needsRepose(effective, nodeMoved, previousPose, currentPose,
            REPOSE_EPSILON);
    }

    /**
     * Decompose a world matrix into the ten-component pose layout of
     * {@link KinematicBodyRules#needsRepose}: translation, normalized
     * quaternion, scale (GL axes, as posed by followPose). No-op on a
     * null or short buffer, which needsRepose then treats as unknown
     * and fails open. Uses the shared tmpT/tmpQ/tmpS scratch like
     * followPose; main thread only.
     */
    static void packPose(float[] out, Matrix4 world) {
        if (out == null || out.length < KinematicBodyRules.POSE_COMPONENTS || world == null) {
            return;
        }
        world.getTranslation(tmpT);
        world.getRotation(tmpQ, true);
        world.getScale(tmpS);
        out[0] = tmpT.x;
        out[1] = tmpT.y;
        out[2] = tmpT.z;
        out[3] = tmpQ.x;
        out[4] = tmpQ.y;
        out[5] = tmpQ.z;
        out[6] = tmpQ.w;
        out[7] = tmpS.x;
        out[8] = tmpS.y;
        out[9] = tmpS.z;
    }

    /** Freshly allocated pose for a world matrix, for cook-time seeding. */
    static float[] poseArray(Matrix4 world) {
        float[] pose = new float[KinematicBodyRules.POSE_COMPONENTS];
        packPose(pose, world);
        return pose;
    }

    private static void followPose(SceneNode node, Live live) {
        followPose(node, live.obj, live.shape);
    }

    private static void followPose(SceneNode node, btCollisionObject obj, btCollisionShape shape) {
        node.world.getTranslation(tmpT);
        node.world.getRotation(tmpQ, true);
        node.world.getScale(tmpS);
        shape.setLocalScaling(tmpS);
        tmpMat.set(tmpT, tmpQ, ones);
        obj.setWorldTransform(tmpMat);
    }

    private static void disposeBodies() {
        clearActorHulls();
        if (physics != null) {
            for (btCollisionObject obj : bodies) {
                physics.removeObject(obj);
            }
        }
        for (btCollisionObject obj : bodies) {
            obj.dispose();
        }
        for (btBvhTriangleMeshShape shape : landShapes) {
            shape.dispose();
        }
        for (btTriangleIndexVertexArray mesh : landMeshes) {
            mesh.dispose();
        }
        for (btIndexedMesh indexed : landIndexed) {
            indexed.dispose();
        }
        for (btBvhTriangleMeshShape shape : objectShapes) {
            shape.dispose();
        }
        for (btTriangleIndexVertexArray mesh : objectMeshes) {
            mesh.dispose();
        }
        for (Live live : byNode.values()) {
            if (live.ownsShape && live.compoundChildren != null) {
                disposeCooked(live.shape, live.mesh, live.compoundChildren, live.compoundMeshes);
            }
        }
        bodies.clear();
        landShapes.clear();
        landMeshes.clear();
        landIndexed.clear();
        landTiles.clear();
        landObjs.clear();
        objectShapes.clear();
        objectMeshes.clear();
        byNode.clear();
        landBodies = 0;
        worldBodies = 0;
        readyCells.clear();
        interiorReady = false;
    }

}
