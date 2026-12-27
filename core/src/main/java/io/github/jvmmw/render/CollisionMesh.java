package io.github.jvmmw.render;

import io.github.jvmmw.nif.NiAvObject;
import io.github.jvmmw.nif.NiKeyframeController;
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
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
 *
 * <p>Each emitted geometry also retains a {@link GeometrySlice}
 * marking whether upstream would register it as an animated compound
 * child (x/X mesh basename or an active motion controller on the
 * walk path, skinned geometry excluded;
 * bulletnifloader.cpp:21-26,69,198-214,279-280,316-317 @ f4bec41,
 * via {@link KinematicBodyRules#animatedShapeSignal}). Each slice
 * also retains the geometry record name and the load-pose world
 * matrix that baked its verts, so BulletWorld can re-pose animated
 * compound children from live node matrices (object.cpp:109-169
 * @ f4bec41). Retention only: bodies are still baked from the flat
 * triangle arrays, so non-animated meshes bake byte-identically.
 *
 * <p>Skinned geometry follows upstream's animated reset
 * (bulletnifloader.cpp:279-280 @ f4bec41) but <em>not</em> an
 * exclusion: upstream still builds the shape and adds it to the
 * compound (bulletnifloader.cpp:282-284,311-325 @ f4bec41), using
 * NiSkinPartition true triangles/strips when partitioned and the
 * data triangles otherwise (node.cpp:289-304 @ f4bec41). The local
 * partition pointer is parsed but discarded
 * (NifFile.java:408, readSkinPartition retains raw tables without
 * derived true lists), so this slice retains skinned bind-pose
 * slices separately in {@link #skinnedGeometries} with triangles in
 * {@link #skinnedTris}/{@link #skinnedAvoidTris}, still excluded
 * from the static bake. Promoting them into {@link #tris} (with
 * partition-true connectivity) is the integrator seam.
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
    /**
     * Per-geometry slices in emit (walk) order, one per geometry
     * that emitted at least one float into {@link #tris} or
     * {@link #avoidTris}. Normal-channel slices are dropped when
     * {@code DEFAULT} routing drops {@code tris} itself.
     */
    public final GeometrySlice[] geometries;
    /**
     * Skinned-geometry bind-pose triangles in mesh-root space
     * (normal channel), retained separately from {@link #tris}:
     * upstream adds skinned shapes to its static compound
     * (bulletnifloader.cpp:282-284,311-318 @ f4bec41), but the
     * local partition-true connectivity is not yet retained, so
     * these stay out of the baked body. Empty when no skinned
     * geometry emitted or DEFAULT routing dropped the channel.
     */
    public final float[] skinnedTris;
    /** Avoid-channel counterpart of {@link #skinnedTris} (upstream mAvoidCollisionShape, :320-325). */
    public final float[] skinnedAvoidTris;
    /**
     * Per-geometry skinned slices in emit order, one per skinned
     * geometry that emitted into {@link #skinnedTris} or
     * {@link #skinnedAvoidTris}; every slice has {@code skinned}
     * set and {@code animated} false. Offsets index the skinned
     * channels, never {@link #tris}/{@link #avoidTris}.
     */
    public final GeometrySlice[] skinnedGeometries;
    /** True when any retained non-avoid slice is animated (upstream's mAnimatedShapes non-empty). */
    private final boolean hasAnimated;
    /** True when any skinned slice was retained in either channel. */
    private final boolean hasSkinned;
    public final float[] localMin = {Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY};
    public final float[] localMax = {Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY};

    private CollisionMesh(float[] tris) {
        this(tris, new float[0], VisualCollision.NONE, new GeometrySlice[0],
            new float[0], new float[0], new GeometrySlice[0]);
    }

    private CollisionMesh(float[] tris, float[] avoidTris, VisualCollision visualCollision,
            GeometrySlice[] geometries) {
        this(tris, avoidTris, visualCollision, geometries,
            new float[0], new float[0], new GeometrySlice[0]);
    }

    private CollisionMesh(float[] tris, float[] avoidTris, VisualCollision visualCollision,
            GeometrySlice[] geometries, float[] skinnedTris, float[] skinnedAvoidTris,
            GeometrySlice[] skinnedGeometries) {
        this.tris = tris;
        this.avoidTris = avoidTris;
        this.visualCollision = visualCollision;
        this.geometries = geometries;
        this.skinnedTris = skinnedTris;
        this.skinnedAvoidTris = skinnedAvoidTris;
        this.skinnedGeometries = skinnedGeometries;
        boolean animated = false;
        for (GeometrySlice slice : geometries) {
            animated |= slice.animated && !slice.avoid;
        }
        this.hasAnimated = animated;
        this.hasSkinned = skinnedGeometries.length > 0;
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

    /** Whether any retained normal-channel geometry is animated (upstream mAnimatedShapes). */
    public boolean hasAnimatedGeometry() {
        return hasAnimated;
    }

    /** Whether any skinned geometry was retained in {@link #skinnedGeometries}. */
    public boolean hasSkinnedGeometry() {
        return hasSkinned;
    }

    /** Worker path: the file is already parsed. No GL. */
    public static void offer(String model, NifFile nif) {
        if (model == null || model.isEmpty() || nif == null) {
            return;
        }
        String vfs = TexturePaths.normalizeMeshPath(model);
        interned.computeIfAbsent(vfs, k -> build(k, nif));
    }

    public static CollisionMesh intern(String model) {
        String vfs = TexturePaths.normalizeMeshPath(model);
        return interned.computeIfAbsent(vfs, k -> {
            try {
                return build(k, GpuCache.nifFile(k));
            } catch (Exception ignored) {
                return EMPTY;
            }
        });
    }

    static CollisionMesh build(NifFile nif) {
        return build(null, nif);
    }

    /**
     * {@code meshPath} is the normalized VFS path the caller interns
     * by ({@link #intern}/{@link #offer}); only its basename's first
     * letter feeds the animated signal (bulletnifloader.cpp:21-26,69
     * @ f4bec41). The path-less overload passes null, which fails
     * open to not animated unless a motion controller is present.
     */
    static CollisionMesh build(String meshPath, NifFile nif) {
        VisualCollision routing = NifCollisionRouting.resolveVisualCollision(nif);
        NiNode col = findRootCollision(nif);
        boolean autogen = col == null || col.children.isEmpty();
        boolean markers = rootHasMrk(nif);
        List<Float> out = new ArrayList<>();
        List<Float> avoidOut = new ArrayList<>();
        List<Float> skinnedOut = new ArrayList<>();
        List<Float> skinnedAvoidOut = new ArrayList<>();
        List<GeometrySlice> slices = new ArrayList<>();
        List<GeometrySlice> skinnedSlices = new ArrayList<>();
        int[] channelChildren = new int[4];
        Matrix4 id = new Matrix4();
        for (int idx : nif.roots) {
            NifRecord rec = nif.get(idx);
            if (rec instanceof NiAvObject av) {
                walk(nif, av, id, autogen, false, false, markers, routing, out, avoidOut,
                    skinnedOut, skinnedAvoidOut, meshPath, false, slices, skinnedSlices,
                    channelChildren);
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
        // Skinned retention mirrors the static channels: DEFAULT
        // routing drops the normal channel here too (the avoid
        // channel is kept regardless, as upstream collects it).
        float[] skinnedTris = new float[0];
        if (routing != VisualCollision.DEFAULT && skinnedOut.size() >= 9) {
            skinnedTris = new float[skinnedOut.size()];
            for (int i = 0; i < skinnedOut.size(); i++) {
                skinnedTris[i] = skinnedOut.get(i);
            }
        }
        float[] skinnedAvoidTris = new float[0];
        if (skinnedAvoidOut.size() >= 9) {
            skinnedAvoidTris = new float[skinnedAvoidOut.size()];
            for (int i = 0; i < skinnedAvoidOut.size(); i++) {
                skinnedAvoidTris[i] = skinnedAvoidOut.get(i);
            }
        }
        // The normal bake was dropped above (DEFAULT routing, or a
        // sub-triangle partial emit); its slices would point into a
        // discarded array, so retain avoid only. Same per channel
        // for the skinned retention arrays.
        if (tris.length == 0) {
            slices.removeIf(slice -> !slice.avoid);
        }
        if (skinnedTris.length == 0) {
            skinnedSlices.removeIf(slice -> !slice.avoid);
        }
        if (skinnedAvoidTris.length == 0) {
            skinnedSlices.removeIf(slice -> slice.avoid);
        }
        if (tris.length < 9 && avoidTris.length < 9
                && skinnedTris.length < 9 && skinnedAvoidTris.length < 9) {
            return EMPTY;
        }
        return new CollisionMesh(tris, avoidTris, routing,
            slices.toArray(new GeometrySlice[0]),
            skinnedTris, skinnedAvoidTris,
            skinnedSlices.toArray(new GeometrySlice[0]));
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
        boolean inAvoid, boolean markers, VisualCollision routing, List<Float> out, List<Float> avoidOut,
        List<Float> skinnedOut, List<Float> skinnedAvoidOut,
        String meshPath, boolean inAnimated, List<GeometrySlice> slices,
        List<GeometrySlice> skinnedSlices, int[] channelChildren) {
        // bulletnifloader.cpp:195 @ f4bec41: an inactive
        // NiCollisionSwitch contributes no shapes (rendering keeps
        // the subtree; only its collision is off).
        if (!NifCollisionRules.collisionSwitchActive(av)) {
            return;
        }
        // bulletnifloader.cpp:198-214 @ f4bec41: an active motion
        // controller on this node marks its subtree animated; the
        // mark travels down the by-value args copy only, so siblings
        // keep the parent's mark (and a skinned geometry resets its
        // own copy at :279-280; it still emits here, into the
        // retained skinned channels below).
        boolean animatedHere = inAnimated || hasMotionController(nif, av);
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
        if ((autogen || colHere) && av instanceof NiTriBasedGeom geom
            && !skipDrawable(geom, markers, colHere)) {
            boolean skinned = geom.skin >= 0;
            List<Float> target = skinned ? (avoidHere ? skinnedAvoidOut : skinnedOut)
                : (avoidHere ? avoidOut : out);
            int offset = target.size();
            addTris(nif, geom, world, target);
            int length = target.size() - offset;
            if (length > 0) {
                int channel = skinned ? (avoidHere ? 3 : 2) : (avoidHere ? 1 : 0);
                GeometrySlice slice = new GeometrySlice(geom.recordIndex,
                    KinematicBodyRules.animatedShapeSignal(meshPath, animatedHere, skinned),
                    avoidHere, channelChildren[channel]++, offset, length,
                    geom.name, world.val.clone(), skinned);
                (skinned ? skinnedSlices : slices).add(slice);
            }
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
                        walk(nif, child, world, autogen, colHere, avoidHere, markers, routing, out, avoidOut,
                            skinnedOut, skinnedAvoidOut, meshPath, animatedHere, slices, skinnedSlices,
                            channelChildren);
                    }
                }
            } else {
                for (int childIdx : group.children) {
                    NifRecord rec = nif.get(childIdx);
                    if (rec instanceof NiAvObject child) {
                        walk(nif, child, world, autogen, colHere, avoidHere, markers, routing, out, avoidOut,
                            skinnedOut, skinnedAvoidOut, meshPath, animatedHere, slices, skinnedSlices,
                            channelChildren);
                    }
                }
            }
        }
    }

    /** NiTimeController Flag_Active (components/nif/base.hpp:28,48 @ f4bec41). */
    private static final int CONTROLLER_FLAG_ACTIVE = 0x8;

    /**
     * Whether {@code av}'s controller chain carries a motion
     * controller (bulletnifloader.cpp:198-214 @ f4bec41:
     * NiKeyframe/NiPath/NiRoll, active only). The head link is the
     * retained ObjectNet controller index; the chain follows
     * NiKeyframeController.next and stops at any other retained
     * kind, mirroring NifParticleRules.bind. NiPath/NiRoll parse to
     * a stub whose read discards flags and next
     * (NifFile.skipTimeController), so for those types presence is
     * the only retained signal and the active bit cannot be
     * re-checked here.
     */
    private static boolean hasMotionController(NifFile nif, NiAvObject av) {
        int idx = av.controller;
        int guard = 0;
        while (idx >= 0 && guard++ <= nif.records.size()) {
            NifRecord rec = nif.get(idx);
            if (rec == null) {
                return false;
            }
            if (isActiveMotionController(rec)) {
                return true;
            }
            idx = rec instanceof NiKeyframeController kf ? kf.next : -1;
        }
        return false;
    }

    private static boolean isActiveMotionController(NifRecord rec) {
        if (rec instanceof NiKeyframeController kf) {
            return (kf.flags & CONTROLLER_FLAG_ACTIVE) != 0;
        }
        String name = rec.recordName;
        return "NiPathController".equals(name) || "NiRollController".equals(name);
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

    /**
     * One emitted geometry's slice of {@link #tris} (or
     * {@link #avoidTris} when {@link #avoid}). {@link #recordIndex}
     * and {@link #childIndex} mirror upstream's animated-shapes map
     * (geometry record index to compound child index,
     * bulletnifloader.cpp:316-318 @ f4bec41); {@link #triOffset} and
     * {@link #triLength} locate its floats in the channel array.
     * {@link #name} and {@link #loadPose} retain the geometry's
     * record name and baked load-pose world matrix for BulletWorld's
     * per-step child re-pose (object.cpp:109-169 @ f4bec41): the
     * child delta is live-relative times inverse load pose, because
     * slice verts are baked in mesh-root space instead of upstream's
     * geometry-local verts. Legacy slices built without them carry
     * nulls and fail open to whole-body posing.
     */
    public static final class GeometrySlice {
        /** Geometry record index in the source NIF. */
        public final int recordIndex;
        /** Upstream animated-shape signal for this geometry. */
        public final boolean animated;
        /** AvoidNode channel ({@link #avoidTris}) instead of the normal one. */
        public final boolean avoid;
        /** Index within its channel, in emit order (compound child index upstream). */
        public final int childIndex;
        /** Float offset into the channel array. */
        public final int triOffset;
        /** Floats emitted for this geometry. */
        public final int triLength;
        /** Geometry record name at bake, or null on legacy paths. */
        public final String name;
        /** Baked load-pose world matrix ({@link Matrix4#val} layout, 16 floats), or null on legacy paths. */
        public final float[] loadPose;
        /**
         * Skinned geometry (upstream mSkin non-empty,
         * bulletnifloader.cpp:279-280 @ f4bec41): slices live in
         * {@link CollisionMesh#skinnedGeometries} and their offsets
         * index {@link CollisionMesh#skinnedTris} (or
         * {@link CollisionMesh#skinnedAvoidTris} when {@link #avoid}),
         * never the static channels. {@link #animated} is always
         * false for these. False on all legacy constructions.
         */
        public final boolean skinned;

        GeometrySlice(int recordIndex, boolean animated, boolean avoid, int childIndex,
                int triOffset, int triLength) {
            this(recordIndex, animated, avoid, childIndex, triOffset, triLength, null, null, false);
        }

        GeometrySlice(int recordIndex, boolean animated, boolean avoid, int childIndex,
                int triOffset, int triLength, String name, float[] loadPose) {
            this(recordIndex, animated, avoid, childIndex, triOffset, triLength, name, loadPose, false);
        }

        GeometrySlice(int recordIndex, boolean animated, boolean avoid, int childIndex,
                int triOffset, int triLength, String name, float[] loadPose, boolean skinned) {
            this.recordIndex = recordIndex;
            this.animated = animated;
            this.avoid = avoid;
            this.childIndex = childIndex;
            this.triOffset = triOffset;
            this.triLength = triLength;
            this.name = name;
            this.loadPose = loadPose;
            this.skinned = skinned;
        }
    }

    /**
     * Resolve animated slices to live geometry nodes under one placed
     * instance root, keyed by geometry record index (upstream's
     * record-index to node-path resolution, object.cpp:121-143
     * @ f4bec41, retargeted at SceneNodes). SceneNode names are the
     * record names, so a slice resolves only when its name is carried
     * by exactly one node in the subtree; duplicates and missing
     * names stay unresolved and BulletWorld fails open to whole-body
     * posing for those children. Returns null when nothing resolves.
     * Reads names only; safe before the first world refresh.
     */
    static Map<Integer, SceneNode> resolveAnimatedNodes(SceneNode root,
            GeometrySlice[] geometries) {
        if (root == null || geometries == null) {
            return null;
        }
        boolean anyAnimated = false;
        for (GeometrySlice slice : geometries) {
            if (slice != null && slice.animated && !slice.avoid) {
                anyAnimated = true;
                break;
            }
        }
        if (!anyAnimated) {
            return null;
        }
        Map<String, SceneNode> unique = new HashMap<>();
        Set<String> ambiguous = new HashSet<>();
        collectByName(root, unique, ambiguous);
        Map<Integer, SceneNode> byIndex = new HashMap<>();
        Set<Integer> ambiguousIndex = new HashSet<>();
        collectByIndex(root, byIndex, ambiguousIndex);
        Map<Integer, SceneNode> out = new HashMap<>();
        for (GeometrySlice slice : geometries) {
            if (slice == null || !slice.animated || slice.avoid) {
                continue;
            }
            SceneNode node = ambiguousIndex.contains(slice.recordIndex) ? null
                : byIndex.get(slice.recordIndex);
            if (node == null && slice.name != null && !slice.name.isEmpty()
                    && !ambiguous.contains(slice.name)) {
                node = unique.get(slice.name);
            }
            if (node != null) {
                out.put(slice.recordIndex, node);
            }
        }
        return out.isEmpty() ? null : out;
    }

    private static void collectByIndex(SceneNode node, Map<Integer, SceneNode> unique,
            Set<Integer> ambiguous) {
        int idx = node.recordIndex;
        if (idx >= 0 && !ambiguous.contains(idx)) {
            if (unique.put(idx, node) != null) {
                unique.remove(idx);
                ambiguous.add(idx);
            }
        }
        for (int i = 0; i < node.children.size(); i++) {
            collectByIndex(node.children.get(i), unique, ambiguous);
        }
    }

    private static void collectByName(SceneNode node, Map<String, SceneNode> unique,
            Set<String> ambiguous) {
        String name = node.name;
        if (name != null && !name.isEmpty() && !ambiguous.contains(name)) {
            if (unique.put(name, node) != null) {
                unique.remove(name);
                ambiguous.add(name);
            }
        }
        for (int i = 0; i < node.children.size(); i++) {
            collectByName(node.children.get(i), unique, ambiguous);
        }
    }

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
        /**
         * Geometry record index to live geometry SceneNode for
         * animated slices, resolved at placement (see
         * {@link #resolveAnimatedNodes}). Null on legacy paths and
         * when nothing resolved; BulletWorld then keeps whole-body
         * posing only, as before.
         */
        final Map<Integer, SceneNode> animatedNodes;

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
            this(mesh, node, gridX, gridY, live, ref, null);
        }

        public Pending(CollisionMesh mesh, SceneNode node, int gridX, int gridY, boolean live,
                io.github.jvmmw.esm.CellRef ref, Map<Integer, SceneNode> animatedNodes) {
            this.mesh = mesh;
            this.node = node;
            this.gridX = gridX;
            this.gridY = gridY;
            this.live = live;
            this.ref = ref;
            this.animatedNodes = animatedNodes;
        }
    }
}
