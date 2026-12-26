package io.github.jvmmw.render;

import io.github.jvmmw.nif.NiAvObject;
import io.github.jvmmw.nif.NiNode;
import io.github.jvmmw.nif.NiStringExtraData;
import io.github.jvmmw.nif.NiSwitchNode;
import io.github.jvmmw.nif.NiTriBasedGeom;
import io.github.jvmmw.nif.NiTriShapeData;
import io.github.jvmmw.nif.NifCollisionRouting;
import io.github.jvmmw.nif.NifCollisionRouting.VisualCollision;
import io.github.jvmmw.nif.NifCollisionRules;
import io.github.jvmmw.nif.NifFile;
import io.github.jvmmw.nif.NifRecord;
import io.github.jvmmw.resource.TexturePaths;

import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Triangle collision for one .nif, in that file’s root space. Shared by every
 * placement of the same mesh. Body routing follows upstream
 * {@code NifCollisionRouting} (@ f4bec41): NC files (VisualCollision
 * DEFAULT) keep no normal triangles, NCC and empty-RootCollisionNode
 * files (CAMERA) keep theirs flagged for camera-only bodies, and
 * AvoidNode subtrees collect into {@link #avoidTris} instead of
 * {@link #tris}. If the file has a collision node with children, only
 * those triangles are used; otherwise the visible mesh is the collider.
 */
public final class CollisionMesh {
    static final CollisionMesh EMPTY = new CollisionMesh(new float[0]);

    private static final Map<String, CollisionMesh> interned = new ConcurrentHashMap<>();

    /** Packed xyz triples, three verts per triangle. */
    public final float[] tris;
    /**
     * AvoidNode-subtree triangles (upstream mAvoidCollisionShape's
     * soup, bulletnifloader.cpp:311-325 @ f4bec41). Empty when the
     * file has no AvoidNode geometry. Never cooked as a normal body.
     */
    public final float[] avoidTris;
    /** Upstream VisualCollisionType routing for {@link #tris}. */
    public final VisualCollision visualCollision;
    public final float[] localMin = {Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY};
    public final float[] localMax = {Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY};

    private CollisionMesh(float[] tris) {
        this(tris, new float[0], VisualCollision.NONE);
    }

    private CollisionMesh(float[] tris, float[] avoidTris, VisualCollision visualCollision) {
        this.tris = tris;
        this.avoidTris = avoidTris;
        this.visualCollision = visualCollision;
        for (int i = 0; i + 2 < tris.length; i += 3) {
            localMin[0] = Math.min(localMin[0], tris[i]);
            localMin[1] = Math.min(localMin[1], tris[i + 1]);
            localMin[2] = Math.min(localMin[2], tris[i + 2]);
            localMax[0] = Math.max(localMax[0], tris[i]);
            localMax[1] = Math.max(localMax[1], tris[i + 1]);
            localMax[2] = Math.max(localMax[2], tris[i + 2]);
        }
    }

    public boolean isEmpty() {
        return tris.length < 9;
    }

    /** Whether any AvoidNode geometry was collected. */
    public boolean hasAvoid() {
        return avoidTris.length >= 9;
    }

    /** Worker path: the file is already parsed. No GL. */
    public static void offer(String model, NifFile nif) {
        if (model == null || model.isEmpty() || nif == null) {
            return;
        }
        String vfs = TexturePaths.normalizeMeshPath(model);
        interned.computeIfAbsent(vfs, k -> build(nif));
    }

    public static CollisionMesh intern(String model) {
        String vfs = TexturePaths.normalizeMeshPath(model);
        return interned.computeIfAbsent(vfs, k -> {
            try {
                return build(GpuCache.nifFile(k));
            } catch (Exception ignored) {
                return EMPTY;
            }
        });
    }

    static CollisionMesh build(NifFile nif) {
        VisualCollision routing = NifCollisionRouting.resolveVisualCollision(nif);
        NiNode col = findRootCollision(nif);
        boolean autogen = col == null || col.children.isEmpty();
        boolean markers = rootHasMrk(nif);
        List<Float> out = new ArrayList<>();
        List<Float> avoidOut = new ArrayList<>();
        Matrix4 id = new Matrix4();
        for (int idx : nif.roots) {
            NifRecord rec = nif.get(idx);
            if (rec instanceof NiAvObject av) {
                walk(nif, av, id, autogen, false, false, markers, routing, out, avoidOut);
            }
        }
        // DEFAULT (NC): upstream still builds the shape but registers
        // it VisualOnly, which no standard query mask includes
        // (physicssystem.cpp:427-428, camera.cpp:53-55 @ f4bec41), so
        // the normal channel stays empty here; avoid geometry, which
        // upstream collects regardless, is kept below.
        float[] tris = new float[0];
        if (routing != VisualCollision.DEFAULT && out.size() >= 9) {
            tris = new float[out.size()];
            for (int i = 0; i < out.size(); i++) {
                tris[i] = out.get(i);
            }
        }
        float[] avoidTris = new float[0];
        if (avoidOut.size() >= 9) {
            avoidTris = new float[avoidOut.size()];
            for (int i = 0; i < avoidOut.size(); i++) {
                avoidTris[i] = avoidOut.get(i);
            }
        }
        if (tris.length < 9 && avoidTris.length < 9) {
            return EMPTY;
        }
        return new CollisionMesh(tris, avoidTris, routing);
    }

    private static boolean rootHasMrk(NifFile nif) {
        for (int idx : nif.roots) {
            NifRecord rec = nif.get(idx);
            int extra = rec instanceof NiAvObject av ? av.extra : rec != null ? rec.extra : -1;
            while (extra >= 0) {
                NifRecord e = nif.get(extra);
                if (e instanceof NiStringExtraData str && "MRK".equals(str.data)) {
                    return true;
                }
                extra = e != null ? e.extra : -1;
            }
        }
        return false;
    }

    private static NiNode findRootCollision(NifFile nif) {
        for (int idx : nif.roots) {
            NifRecord rec = nif.get(idx);
            if (!(rec instanceof NiNode root)) {
                continue;
            }
            for (int childIdx : root.children) {
                NifRecord child = nif.get(childIdx);
                if (child instanceof NiNode n && NifCollisionRouting.isRootCollisionNode(n)) {
                    return n;
                }
            }
        }
        return null;
    }

    private static void walk(NifFile nif, NiAvObject av, Matrix4 parent, boolean autogen, boolean inCol,
        boolean inAvoid, boolean markers, VisualCollision routing, List<Float> out, List<Float> avoidOut) {
        // bulletnifloader.cpp:195 @ f4bec41: an inactive
        // NiCollisionSwitch contributes no shapes (rendering keeps
        // the subtree; only its collision is off).
        if (!NifCollisionRules.collisionSwitchActive(av)) {
            return;
        }
        // bulletnifloader.cpp:237-239 @ f4bec41: AvoidNode marks its
        // subtree avoid (sticky down); geometry still collects, into
        // the avoid channel instead of the normal one (:311-325).
        boolean avoidHere = inAvoid || NifCollisionRouting.isAvoidNode(av);
        Matrix4 world = new Matrix4(parent);
        av.transform.toMatrix(TMP_M);
        world.mul(TMP_M);
        boolean rcn = NifCollisionRouting.isRootCollisionNode(av);
        boolean colHere = inCol || (rcn && !autogen);
        // bulletnifloader.cpp:216-230 @ f4bec41: a RootCollisionNode
        // met while autogenerating prunes only when the file already
        // routes Camera (empty root collision node, or NCC);
        // otherwise it is treated as a plain node and walked through.
        if (rcn && autogen && routing == VisualCollision.CAMERA) {
            return;
        }
        if ((autogen || colHere) && av instanceof NiTriBasedGeom geom && geom.skin < 0
            && !skipDrawable(geom, markers, colHere)) {
            addTris(nif, geom, world, avoidHere ? avoidOut : out);
        }
        if (av instanceof NiNode group) {
            // OpenMW components/nifosg/nifloader.cpp:535 @ f4bec41: a switch
            // node shows only its initial child, so only that child's
            // collision shapes exist.
            if (av instanceof NiSwitchNode sw) {
                if (!group.children.isEmpty()) {
                    // Upstream bullet loader takes the first child for both
                    // NiSwitchNode and NiFltAnimationNode (bulletnifloader.cpp:262-263 @ f4bec41).
                    int pick = av instanceof io.github.jvmmw.nif.NiFltAnimationNode ? 0
                        : Math.max(0, Math.min(sw.initialIndex, group.children.size() - 1));
                    NifRecord rec = nif.get(group.children.get(pick));
                    if (rec instanceof NiAvObject child) {
                        walk(nif, child, world, autogen, colHere, avoidHere, markers, routing, out, avoidOut);
                    }
                }
            } else {
                for (int childIdx : group.children) {
                    NifRecord rec = nif.get(childIdx);
                    if (rec instanceof NiAvObject child) {
                        walk(nif, child, world, autogen, colHere, avoidHere, markers, routing, out, avoidOut);
                    }
                }
            }
        }
    }

    private static boolean skipDrawable(NiTriBasedGeom geom, boolean markers, boolean inCol) {
        if (!inCol && geom.skipMeshes) {
            return true;
        }
        String name = geom.name == null ? "" : geom.name;
        if (name.regionMatches(true, 0, "shadow", 0, 6) || name.regionMatches(true, 0, "tri shadow", 0, 10)) {
            return true;
        }
        return markers && name.regionMatches(true, 0, "tri editormarker", 0, 16);
    }

    private static void addTris(NifFile nif, NiTriBasedGeom geom, Matrix4 world, List<Float> out) {
        NifRecord dataRec = nif.get(geom.data);
        if (!(dataRec instanceof NiTriShapeData data) || data.vertices.length < 9 || data.triangles.length < 3) {
            return;
        }
        short[] idx = data.triangles;
        float[] v = data.vertices;
        for (int i = 0; i + 2 < idx.length; i += 3) {
            emit(v, idx[i] & 0xffff, world, out);
            emit(v, idx[i + 1] & 0xffff, world, out);
            emit(v, idx[i + 2] & 0xffff, world, out);
        }
    }

    private static void emit(float[] v, int i, Matrix4 world, List<Float> out) {
        int o = i * 3;
        if (o + 2 >= v.length) {
            return;
        }
        TMP_V.set(v[o], v[o + 1], v[o + 2]).mul(world);
        out.add(TMP_V.x);
        out.add(TMP_V.y);
        out.add(TMP_V.z);
    }

    private static final Matrix4 TMP_M = new Matrix4();
    private static final Vector3 TMP_V = new Vector3();

    /** One interned mesh at a placed instance. Bullet, F7, and Recast share this. */
    public static final class Pending {
        final CollisionMesh mesh;
        final SceneNode node;
        final int gridX;
        final int gridY;
        final boolean live;
        /**
         * Batch-next20 slice 2: placing ref, threaded through as the
         * recast owner token (AssetPrep.snapshot). Null on legacy
         * construction paths.
         */
        final io.github.jvmmw.esm.CellRef ref;

        public Pending(CollisionMesh mesh, SceneNode node) {
            this(mesh, node, 0, 0, false);
        }

        public Pending(CollisionMesh mesh, SceneNode node, int gridX, int gridY) {
            this(mesh, node, gridX, gridY, false);
        }

        public Pending(CollisionMesh mesh, SceneNode node, int gridX, int gridY, boolean live) {
            this(mesh, node, gridX, gridY, live, null);
        }

        public Pending(CollisionMesh mesh, SceneNode node, int gridX, int gridY, boolean live,
                io.github.jvmmw.esm.CellRef ref) {
            this.mesh = mesh;
            this.node = node;
            this.gridX = gridX;
            this.gridY = gridY;
            this.live = live;
            this.ref = ref;
        }
    }
}
