package io.github.jvmmw.render;

import io.github.jvmmw.debug.PerfTrace;
import io.github.jvmmw.esm.LandRecord;

import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.physics.bullet.Bullet;
import com.badlogic.gdx.physics.bullet.collision.ClosestConvexResultCallback;
import com.badlogic.gdx.physics.bullet.collision.ClosestRayResultCallback;
import com.badlogic.gdx.physics.bullet.collision.ContactResultCallback;
import com.badlogic.gdx.physics.bullet.collision.btBvhTriangleMeshShape;
import com.badlogic.gdx.physics.bullet.collision.btCapsuleShape;
import com.badlogic.gdx.physics.bullet.collision.btCollisionDispatcher;
import com.badlogic.gdx.physics.bullet.collision.btCollisionObject;
import com.badlogic.gdx.physics.bullet.collision.btCollisionObjectWrapper;
import com.badlogic.gdx.physics.bullet.collision.btCollisionWorld;
import com.badlogic.gdx.physics.bullet.collision.btDbvtBroadphase;
import com.badlogic.gdx.physics.bullet.collision.btDefaultCollisionConfiguration;
import com.badlogic.gdx.physics.bullet.collision.btManifoldPoint;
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
 * move. WASD sweeps a capsule (not a rigid body) against World and
 * HeightMap. NPC feet snap with a down hit on the same world. Swung doors
 * and takeable items follow their SceneNode; trees stay baked at load pose.
 * Chair HUD has no world.
 */
public final class BulletWorld {
    static final int WORLD = 1;
    static final int HEIGHT_MAP = 1 << 3;
    static final int ACTOR = 1 << 2;
    static final int PROJECTILE = 1 << 4;

    public static final float EYE_HEIGHT = 96f;
    public static final float HEIGHT = 128f;
    private static final float HALF_H = HEIGHT * 0.5f;
    public static final float RADIUS = 30f;
    public static final float STEP_UP = 34f;
    public static final float STEP_DOWN = 62f;
    public static final float GROUND_OFFSET = 1f;
    public static final float GRAVITY = 627f;
    public static final float MARGIN = 0.2f;
    private static final float MAX_SLOPE_COS = (float) Math.cos(Math.toRadians(46));
    private static final int PLAYER_MASK = WORLD | HEIGHT_MAP;

    private static final float STEP = LandRecord.CELL_SIZE / (float) (LandRecord.SIZE - 1);
    private static final float RAY_DOWN = 8192f;

    private static boolean natives;
    private static btDefaultCollisionConfiguration config;
    private static btCollisionDispatcher dispatcher;
    private static btDbvtBroadphase broadphase;
    private static btCollisionWorld world;
    private static int landBodies;
    private static int worldBodies;
    private static final List<btCollisionObject> bodies = new ArrayList<>();
    private static final List<btBvhTriangleMeshShape> landShapes = new ArrayList<>();
    private static final List<btTriangleIndexVertexArray> landMeshes = new ArrayList<>();
    private static final List<btBvhTriangleMeshShape> objectShapes = new ArrayList<>();
    private static final List<btTriangleIndexVertexArray> objectMeshes = new ArrayList<>();
    private static final List<btIndexedMesh> landIndexed = new ArrayList<>();
    private static final Map<SceneNode, Live> byNode = new IdentityHashMap<>();
    private static final Map<ShapeKey, SharedShape> sharedShapes = new HashMap<>();
    private static final Set<Long> readyCells = new HashSet<>();
    private static boolean interiorReady;
    private static final Vector3 hit = new Vector3();
    private static final Vector3 rayFrom = new Vector3();
    private static final Vector3 rayTo = new Vector3();
    private static final Vector3 va = new Vector3();
    private static final Vector3 vb = new Vector3();
    private static final Vector3 vc = new Vector3();
    private static final Vector3 from = new Vector3();
    private static final Vector3 to = new Vector3();
    private static final Vector3 n = new Vector3();
    private static final Matrix4 tmpMat = new Matrix4();
    private static final Quaternion tmpQ = new Quaternion();
    private static final Vector3 tmpT = new Vector3();
    private static final Vector3 tmpS = new Vector3();
    private static final Vector3 ones = new Vector3(1f, 1f, 1f);
    private static final Matrix4 fromMat = new Matrix4();
    private static final Matrix4 toMat = new Matrix4();
    private static final float[] slid = new float[3];
    private static final Hit best = new Hit();

    private static btCapsuleShape capsule;
    private static btCollisionObject probe;
    private static ClosestConvexResultCallback sweepCb;
    private static DeepestContact contactCb;
    private static ClosestRayResultCallback rayCb;

    public static boolean onGround;
    public static float floorY = Float.NaN;
    public static float ceilY = Float.NaN;
    private static float vy;

    private BulletWorld() {
    }

    /** Load natives once. Viewer only — not the headless CLI. */
    public static void initNatives() {
        if (natives) {
            return;
        }
        Bullet.init();
        natives = true;
        float cyl = HEIGHT - 2f * RADIUS;
        capsule = new btCapsuleShape(RADIUS, Math.max(0.01f, cyl));
        probe = new btCollisionObject();
        probe.setCollisionShape(capsule);
        probe.setCollisionFlags(btCollisionObject.CollisionFlags.CF_NO_CONTACT_RESPONSE);
        sweepCb = new ClosestConvexResultCallback(from, to);
        sweepCb.setCollisionFilterGroup(ACTOR);
        sweepCb.setCollisionFilterMask(PLAYER_MASK);
        contactCb = new DeepestContact();
        contactCb.setCollisionFilterGroup(ACTOR);
        contactCb.setCollisionFilterMask(PLAYER_MASK);
        rayCb = new ClosestRayResultCallback(rayFrom, rayTo);
        rayCb.setCollisionFilterGroup(ACTOR);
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
        config = new btDefaultCollisionConfiguration();
        dispatcher = new btCollisionDispatcher(config);
        broadphase = new btDbvtBroadphase();
        world = new btCollisionWorld(dispatcher, broadphase, config);
        world.setForceUpdateAllAabbs(false);
        onGround = false;
        floorY = Float.NaN;
        ceilY = Float.NaN;
        vy = 0f;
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
        if (world != null) {
            world.dispose();
            world = null;
        }
        if (dispatcher != null) {
            dispatcher.dispose();
            dispatcher = null;
        }
        if (broadphase != null) {
            broadphase.dispose();
            broadphase = null;
        }
        if (config != null) {
            config.dispose();
            config = null;
        }
    }

    /** Player capsule. Viewer shutdown only. */
    public static void disposeInterned() {
        if (sweepCb != null) {
            sweepCb.dispose();
            sweepCb = null;
        }
        if (contactCb != null) {
            contactCb.dispose();
            contactCb = null;
        }
        if (rayCb != null) {
            rayCb.dispose();
            rayCb = null;
        }
        if (probe != null) {
            probe.dispose();
            probe = null;
        }
        if (capsule != null) {
            capsule.dispose();
            capsule = null;
        }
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

    /** HeightMap hit Y under the camera, or NaN. */
    public static float floorY(float glX, float glY, float glZ) {
        return rayDown(glX, glY, glZ, HEIGHT_MAP);
    }

    /** World + HeightMap hit Y under the camera, or NaN. */
    public static float hitY(float glX, float glY, float glZ) {
        return rayDown(glX, glY, glZ, PLAYER_MASK);
    }

    /** Land or kit bodies for the current cell. Empty during Chair and while a cell is still placing. */
    public static boolean hasPhysics() {
        return world != null && !bodies.isEmpty();
    }

    public static void markReady(int gridX, int gridY) {
        readyCells.add(gridKey(gridX, gridY));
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
        return readyCells.contains(gridKey(LandRecord.cellGrid(tesX), LandRecord.cellGrid(tesY)));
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
        world.addCollisionObject(staged.obj, staged.group, ACTOR | PROJECTILE);
        world.updateSingleAabb(staged.obj);
        bodies.add(staged.obj);
        if (staged.land) {
            landShapes.add(staged.shape);
            landMeshes.add(staged.mesh);
            if (staged.indexed != null) {
                landIndexed.add(staged.indexed);
            }
            landBodies++;
        } else {
            if (staged.ownsShape) {
                objectShapes.add(staged.shape);
                objectMeshes.add(staged.mesh);
            }
            worldBodies++;
        }
        if (staged.node != null) {
            byNode.put(staged.node, new Live(staged.obj, staged.shape, staged.mesh, staged.follow));
        }
    }

    public static void syncFollowers() {
        if (world == null || byNode.isEmpty()) {
            return;
        }
        for (Map.Entry<SceneNode, Live> e : byNode.entrySet()) {
            Live live = e.getValue();
            if (!live.follow) {
                continue;
            }
            followPose(e.getKey(), live);
            world.updateSingleAabb(live.obj);
        }
    }

    public static boolean hitsPlayer(SceneNode node, float eyeX, float eyeY, float eyeZ) {
        Live live = node == null ? null : byNode.get(node);
        if (live == null || world == null || probe == null || contactCb == null) {
            return false;
        }
        fromMat.setToTranslation(eyeX, eyeY - EYE_HEIGHT + HALF_H, eyeZ);
        probe.setWorldTransform(fromMat);
        contactCb.reset();
        world.contactPairTest(probe, live.obj, contactCb);
        return contactCb.ok;
    }

    public static void remove(SceneNode node) {
        if (node == null) {
            return;
        }
        Live live = byNode.remove(node);
        if (live == null) {
            return;
        }
        if (world != null) {
            world.removeCollisionObject(live.obj);
        }
        bodies.remove(live.obj);
        objectShapes.remove(live.shape);
        objectMeshes.remove(live.mesh);
        live.obj.dispose();
        live.shape.dispose();
        live.mesh.dispose();
        worldBodies = Math.max(0, worldBodies - 1);
    }

    public static void disposeStaged(Staged staged) {
        if (staged == null) {
            return;
        }
        staged.obj.dispose();
        if (staged.ownsShape) {
            staged.shape.dispose();
            staged.mesh.dispose();
        }
        if (staged.indexed != null) {
            staged.indexed.dispose();
        }
    }

    public static final class Staged {
        final btCollisionObject obj;
        final btBvhTriangleMeshShape shape;
        final btTriangleIndexVertexArray mesh;
        final int group;
        final boolean land;
        final SceneNode node;
        final boolean follow;
        final btIndexedMesh indexed;
        /** False when the shape is shared by every copy of this mesh. Do not dispose it with the body. */
        final boolean ownsShape;

        Staged(btCollisionObject obj, btBvhTriangleMeshShape shape, btTriangleIndexVertexArray mesh, int group,
            boolean land) {
            this(obj, shape, mesh, group, land, null, false, null, true);
        }

        Staged(btCollisionObject obj, btBvhTriangleMeshShape shape, btTriangleIndexVertexArray mesh, int group,
            boolean land, SceneNode node, boolean follow) {
            this(obj, shape, mesh, group, land, node, follow, null, true);
        }

        Staged(btCollisionObject obj, btBvhTriangleMeshShape shape, btTriangleIndexVertexArray mesh, int group,
            boolean land, SceneNode node, boolean follow, btIndexedMesh indexed) {
            this(obj, shape, mesh, group, land, node, follow, indexed, true);
        }

        Staged(btCollisionObject obj, btBvhTriangleMeshShape shape, btTriangleIndexVertexArray mesh, int group,
            boolean land, SceneNode node, boolean follow, btIndexedMesh indexed, boolean ownsShape) {
            this.obj = obj;
            this.shape = shape;
            this.mesh = mesh;
            this.group = group;
            this.land = land;
            this.node = node;
            this.follow = follow;
            this.indexed = indexed;
            this.ownsShape = ownsShape;
        }
    }

    private static final class Live {
        final btCollisionObject obj;
        final btBvhTriangleMeshShape shape;
        final btTriangleIndexVertexArray mesh;
        final boolean follow;

        Live(btCollisionObject obj, btBvhTriangleMeshShape shape, btTriangleIndexVertexArray mesh, boolean follow) {
            this.obj = obj;
            this.shape = shape;
            this.mesh = mesh;
            this.follow = follow;
        }
    }

    public static void snapSpawn(Vector3 eye, boolean interior) {
        if (!hasPhysics()) {
            return;
        }
        vy = 0f;
        float origin = eye.y - EYE_HEIGHT;
        float feet = origin;
        if (interior) {
            sweepDown(eye.x, origin + 8f, eye.z, STEP_DOWN + 96f);
            if (best.ok && best.walkable && best.y <= origin + 8f) {
                feet = best.y + GROUND_OFFSET;
            }
        } else {
            sweepDown(eye.x, origin + 256f, eye.z, 512f);
            if (best.ok && best.walkable) {
                feet = best.y + GROUND_OFFSET;
            }
        }
        sweepUp(eye.x, feet, eye.z, 8f);
        if (best.ok && feet + HEIGHT > best.y - MARGIN) {
            feet = best.y - HEIGHT - MARGIN;
        }
        eye.y = feet + EYE_HEIGHT;
        refreshDebug(eye.x, feet, eye.z);
    }

    /**
     * Player camera walk: split WASD, slide along walls, step onto docks, stick
     * to a walkable floor, fall if there is none. Space and look-dolly stop at
     * roofs and dock undersides. The capsule is not added as a body.
     */
    public static void move(Vector3 eye, float dx, float dy, float dz, float dt) {
        if (!hasPhysics()) {
            vy = 0f;
            return;
        }
        float x = eye.x;
        float z = eye.z;
        float feet = eye.y - EYE_HEIGHT;
        float horiz = (float) Math.hypot(dx, dz);
        int parts = Math.max(1, (int) (horiz / 16f) + 1);
        float sdx = dx / parts;
        float sdz = dz / parts;
        for (int i = 0; i < parts; i++) {
            slide(x, feet, z, sdx, sdz);
            x = slid[0];
            feet = slid[1];
            z = slid[2];
        }
        if (dy != 0f) {
            feet = sweepY(x, feet, z, dy);
        }
        sweepDown(x, feet + 2f, z, STEP_DOWN + 4f);
        boolean floorHere = best.ok && best.walkable && best.y <= feet + 2f
            && feet - best.y <= STEP_DOWN;
        if (floorHere && dy <= 0f) {
            feet = best.y + GROUND_OFFSET;
            onGround = true;
            vy = 0f;
        } else {
            onGround = false;
            if (dy <= 0f) {
                vy -= GRAVITY * dt;
                if (vy > 0f) {
                    vy = 0f;
                }
                feet = sweepY(x, feet, z, vy * dt);
                sweepDown(x, feet + 2f, z, STEP_DOWN + 4f);
                if (best.ok && best.walkable && feet - best.y <= GROUND_OFFSET + 4f) {
                    feet = best.y + GROUND_OFFSET;
                    onGround = true;
                    vy = 0f;
                }
            } else {
                vy = 0f;
            }
        }
        sweepUp(x, feet, z, STEP_UP + 8f);
        if (best.ok && feet + HEIGHT > best.y - MARGIN) {
            feet = best.y - HEIGHT - MARGIN;
            if (vy > 0f) {
                vy = 0f;
            }
        }
        depenetrate(x, feet, z);
        x = best.px;
        feet = best.py;
        z = best.pz;
        eye.set(x, feet + EYE_HEIGHT, z);
        refreshDebug(x, feet, z);
    }

    private static void slide(float x, float feet, float z, float dx, float dz) {
        if (dx == 0f && dz == 0f) {
            setSlid(x, feet, z);
            return;
        }
        float landAt = rayDown(x + dx, feet + 512f, z + dz, HEIGHT_MAP);
        if (!Float.isNaN(landAt) && landAt > feet + STEP_UP + GROUND_OFFSET + 4f) {
            setSlid(x, feet, z);
            return;
        }
        sweepPose(x, feet, z, x + dx, feet, z + dz);
        if (!best.ok) {
            setSlid(x + dx, feet, z + dz);
            return;
        }
        float hitFrac = best.fraction;
        float hitNx = best.nx;
        float hitNy = best.ny;
        float hitNz = best.nz;
        float up = STEP_UP;
        sweepUp(x, feet, z, STEP_UP);
        if (best.ok) {
            up = Math.max(0f, best.y - (feet + HEIGHT) - MARGIN);
        }
        if (up > MARGIN) {
            sweepPose(x, feet + up, z, x + dx, feet + up, z + dz);
            if (!best.ok) {
                sweepDown(x + dx, feet + up + 2f, z + dz, up + STEP_DOWN);
                if (best.ok && best.walkable) {
                    setSlid(x + dx, best.y + GROUND_OFFSET, z + dz);
                } else {
                    setSlid(x + dx, feet + up, z + dz);
                }
                return;
            }
        }
        applyFraction(x, feet, z, dx, dz, hitFrac);
        if (hitNy > MAX_SLOPE_COS || hitNy < -0.5f) {
            return;
        }
        float px = hitNx;
        float pz = hitNz;
        float plen = (float) Math.hypot(px, pz);
        if (plen < 1e-4f) {
            return;
        }
        px /= plen;
        pz /= plen;
        // Leftover step after the hit. The normal points out of the wall, so a
        // negative dot is still pushing in. Drop that part and keep the slide.
        float remain = Math.max(0f, 1f - hitFrac);
        dx *= remain;
        dz *= remain;
        float keep = dx * px + dz * pz;
        if (keep < 0f) {
            dx -= px * keep;
            dz -= pz * keep;
        }
        if (Math.abs(dx) < 1e-4f && Math.abs(dz) < 1e-4f) {
            return;
        }
        float sx = slid[0];
        float sz = slid[2];
        sweepPose(sx, feet, sz, sx + dx, feet, sz + dz);
        if (best.ok && best.fraction <= 0.001f) {
            // Already touching, so the sweep starts in the contact and stops.
            // Step off the wall and try the along-wall move again.
            sx += px * 2f;
            sz += pz * 2f;
            sweepPose(sx, feet, sz, sx + dx, feet, sz + dz);
        }
        if (!best.ok) {
            setSlid(sx + dx, feet, sz + dz);
            return;
        }
        applyFraction(sx, feet, sz, dx, dz, best.fraction);
    }

    private static void applyFraction(float x, float feet, float z, float dx, float dz, float fraction) {
        float dist = (float) Math.hypot(dx, dz);
        float travel = fraction * dist - MARGIN;
        if (travel < 0f) {
            travel = 0f;
        }
        float s = dist > 1e-4f ? travel / dist : 0f;
        setSlid(x + dx * s, feet, z + dz * s);
    }

    private static void setSlid(float x, float feet, float z) {
        slid[0] = x;
        slid[1] = feet;
        slid[2] = z;
    }

    private static float sweepY(float x, float feet, float z, float dy) {
        if (dy == 0f) {
            return feet;
        }
        if (dy > 0f) {
            sweepUp(x, feet, z, Math.abs(dy) + 4f);
            if (best.ok) {
                return Math.min(feet + dy, best.y - HEIGHT - MARGIN);
            }
            return feet + dy;
        }
        sweepDown(x, feet + 2f, z, Math.abs(dy) + 4f);
        if (best.ok && best.walkable) {
            return Math.max(feet + dy, best.y + GROUND_OFFSET);
        }
        if (fits(x, feet + dy, z)) {
            return feet + dy;
        }
        return feet;
    }

    private static boolean fits(float x, float feet, float z) {
        if (!deepest(x, feet, z)) {
            return true;
        }
        if (best.walkable || best.ny < -0.5f) {
            return true;
        }
        return best.depth < MARGIN * 4f;
    }

    private static void depenetrate(float x, float feet, float z) {
        best.px = x;
        best.py = feet;
        best.pz = z;
        for (int i = 0; i < 8; i++) {
            if (!deepest(best.px, best.py, best.pz) || (best.walkable && best.depth < RADIUS * 0.25f)) {
                return;
            }
            if (best.walkable) {
                best.py = Math.max(best.py, best.y + GROUND_OFFSET);
                continue;
            }
            best.px += best.nx * (best.depth + MARGIN);
            best.pz += best.nz * (best.depth + MARGIN);
        }
    }

    private static void refreshDebug(float x, float feet, float z) {
        sweepDown(x, feet + 2f, z, STEP_DOWN + 8f);
        floorY = best.ok ? best.y : Float.NaN;
        onGround = best.ok && best.walkable && feet - best.y <= STEP_DOWN;
        sweepUp(x, feet, z, 256f);
        ceilY = best.ok ? best.y : Float.NaN;
    }

    private static void sweepDown(float x, float fromFeet, float z, float maxDist) {
        sweepPose(x, fromFeet, z, x, fromFeet - maxDist, z);
    }

    private static void sweepUp(float x, float feet, float z, float maxDist) {
        sweepPose(x, feet, z, x, feet + maxDist, z);
    }

    private static void sweepPose(float x0, float feet0, float z0, float x1, float feet1, float z1) {
        best.clear();
        if (world == null || capsule == null) {
            return;
        }
        from.set(x0, feet0 + HALF_H, z0);
        to.set(x1, feet1 + HALF_H, z1);
        if (from.epsilonEquals(to, 1e-4f)) {
            return;
        }
        fromMat.setToTranslation(from);
        toMat.setToTranslation(to);
        sweepCb.setRayFromWorld(from);
        sweepCb.setConvexToWorld(to);
        sweepCb.setClosestHitFraction(1f);
        sweepCb.setHitCollisionObject(null);
        sweepCb.setCollisionFilterGroup(ACTOR);
        sweepCb.setCollisionFilterMask(PLAYER_MASK);
        world.convexSweepTest(capsule, fromMat, toMat, sweepCb);
        if (!sweepCb.hasHit()) {
            return;
        }
        sweepCb.getHitPointWorld(hit);
        sweepCb.getHitNormalWorld(n);
        best.ok = true;
        best.fraction = sweepCb.getClosestHitFraction();
        best.y = hit.y;
        best.nx = n.x;
        best.ny = n.y;
        best.nz = n.z;
        best.walkable = n.y > MAX_SLOPE_COS;
    }

    private static boolean deepest(float x, float feet, float z) {
        best.clear();
        if (world == null || probe == null) {
            return false;
        }
        fromMat.setToTranslation(x, feet + HALF_H, z);
        probe.setWorldTransform(fromMat);
        contactCb.reset();
        world.contactTest(probe, contactCb);
        if (!contactCb.ok) {
            return false;
        }
        best.ok = true;
        best.depth = contactCb.depth;
        best.y = contactCb.y;
        best.nx = contactCb.nx;
        best.ny = contactCb.ny;
        best.nz = contactCb.nz;
        best.walkable = contactCb.walkable;
        return true;
    }

    private static float rayDown(float glX, float glY, float glZ, int mask) {
        if (world == null || bodies.isEmpty() || rayCb == null) {
            return Float.NaN;
        }
        rayFrom.set(glX, glY, glZ);
        rayTo.set(glX, glY - RAY_DOWN, glZ);
        rayCb.setCollisionObject(null);
        rayCb.setClosestHitFraction(1f);
        rayCb.setRayFromWorld(rayFrom);
        rayCb.setRayToWorld(rayTo);
        rayCb.setCollisionFilterGroup(ACTOR);
        rayCb.setCollisionFilterMask(mask);
        world.rayTest(rayFrom, rayTo, rayCb);
        if (!rayCb.hasHit()) {
            return Float.NaN;
        }
        rayCb.getHitPointWorld(hit);
        return hit.y;
    }

    /**
     * True when land or a static mesh sits strictly between the two points.
     * Water uses this so a view full of ground does not redraw the world into the reflection maps.
     */
    public static boolean blockedSegment(float x0, float y0, float z0, float x1, float y1, float z1) {
        if (world == null || bodies.isEmpty() || rayCb == null) {
            return false;
        }
        rayFrom.set(x0, y0, z0);
        rayTo.set(x1, y1, z1);
        rayCb.setCollisionObject(null);
        rayCb.setClosestHitFraction(1f);
        rayCb.setRayFromWorld(rayFrom);
        rayCb.setRayToWorld(rayTo);
        rayCb.setCollisionFilterGroup(ACTOR);
        rayCb.setCollisionFilterMask(PLAYER_MASK);
        world.rayTest(rayFrom, rayTo, rayCb);
        return rayCb.hasHit() && rayCb.getClosestHitFraction() < 0.97f;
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
        return new Staged(obj, shape, mesh, HEIGHT_MAP, true, null, false, indexed);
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

    private static Staged cookObjectMeshBody(CollisionMesh.Pending pnd) {
        float[] tris = pnd.mesh.tris;
        if (tris.length < 9) {
            return null;
        }
        if (!pnd.live) {
            pnd.node.world.getTranslation(tmpT);
            pnd.node.world.getRotation(tmpQ, true);
            pnd.node.world.getScale(tmpS);
            SharedShape shared = sharedShape(pnd.mesh, tmpS);
            btCollisionObject obj = new btCollisionObject();
            obj.setCollisionShape(shared.shape);
            obj.setCollisionFlags(btCollisionObject.CollisionFlags.CF_STATIC_OBJECT);
            tmpMat.set(tmpT, tmpQ, ones);
            obj.setWorldTransform(tmpMat);
            return new Staged(obj, shared.shape, shared.mesh, WORLD, false, pnd.node, false, null, false);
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
        return new Staged(obj, shape, mesh, WORLD, false, pnd.node, true);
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

    private static void followPose(SceneNode node, Live live) {
        followPose(node, live.obj, live.shape);
    }

    private static void followPose(SceneNode node, btCollisionObject obj, btBvhTriangleMeshShape shape) {
        node.world.getTranslation(tmpT);
        node.world.getRotation(tmpQ, true);
        node.world.getScale(tmpS);
        shape.setLocalScaling(tmpS);
        tmpMat.set(tmpT, tmpQ, ones);
        obj.setWorldTransform(tmpMat);
    }

    private static void disposeBodies() {
        if (world != null) {
            for (btCollisionObject obj : bodies) {
                world.removeCollisionObject(obj);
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
        bodies.clear();
        landShapes.clear();
        landMeshes.clear();
        landIndexed.clear();
        objectShapes.clear();
        objectMeshes.clear();
        byNode.clear();
        landBodies = 0;
        worldBodies = 0;
        readyCells.clear();
        interiorReady = false;
    }

    private static final class DeepestContact extends ContactResultCallback {
        boolean ok;
        float depth;
        float y;
        float nx;
        float ny = 1f;
        float nz;
        boolean walkable;
        private final Vector3 normal = new Vector3();
        private final Vector3 point = new Vector3();

        void reset() {
            ok = false;
            depth = 0f;
            y = 0f;
            nx = 0f;
            ny = 1f;
            nz = 0f;
            walkable = false;
        }

        @Override
        public float addSingleResult(btManifoldPoint cp, btCollisionObjectWrapper colObj0Wrap, int partId0, int index0,
            btCollisionObjectWrapper colObj1Wrap, int partId1, int index1) {
            float dist = cp.getDistance();
            if (dist >= 0f) {
                return 1f;
            }
            float d = -dist;
            if (ok && d <= depth) {
                return 1f;
            }
            cp.getNormalWorldOnB(normal);
            cp.getPositionWorldOnB(point);
            ok = true;
            depth = d;
            y = point.y;
            nx = normal.x;
            ny = normal.y;
            nz = normal.z;
            walkable = normal.y > MAX_SLOPE_COS;
            return d;
        }
    }

    private static final class Hit {
        boolean ok;
        boolean walkable;
        float depth;
        float fraction;
        float y;
        float nx;
        float ny = 1f;
        float nz;
        float px;
        float py;
        float pz;

        void clear() {
            ok = false;
            walkable = false;
            depth = 0f;
            fraction = 1f;
            y = 0f;
            nx = 0f;
            ny = 1f;
            nz = 0f;
        }
    }
}
