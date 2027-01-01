package io.github.jvmmw.render;

import io.github.jvmmw.nif.NiAlphaProperty;
import io.github.jvmmw.nif.NiAvObject;
import io.github.jvmmw.nif.NiMaterialProperty;
import io.github.jvmmw.nif.NiNode;
import io.github.jvmmw.nif.NiSourceTexture;
import io.github.jvmmw.nif.NiStringExtraData;
import io.github.jvmmw.nif.NiSwitchNode;
import io.github.jvmmw.nif.Skinning;
import io.github.jvmmw.nif.NiSkinData;
import io.github.jvmmw.nif.NiSkinInstance;
import io.github.jvmmw.nif.SkinWeights;
import io.github.jvmmw.nif.NiSpecularProperty;
import io.github.jvmmw.nif.NiStencilProperty;
import io.github.jvmmw.nif.NiTexturingProperty;
import io.github.jvmmw.nif.NiTriBasedGeom;
import io.github.jvmmw.nif.NiTriShapeData;
import io.github.jvmmw.nif.NiVertexColorProperty;
import io.github.jvmmw.nif.NiZBufferProperty;
import io.github.jvmmw.nif.NifFile;
import io.github.jvmmw.nif.NifRecord;
import io.github.jvmmw.nif.PixelDataImage;
import io.github.jvmmw.resource.TexturePaths;
import io.github.sosgames.engine.gl.DdsImage;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.math.Matrix4;

import java.nio.ByteBuffer;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Turns a parsed .nif into a scene: one GPU mesh per triangle shape,
 * textures from the cache.
 *
 * Meshes placed in a cell skip their own Z-upâ†’Y-up rotate â€” the cell root
 * already did that once. Do not transpose the NIF rotation a second time
 * (kit pieces like cave doorways would open wall seams). Skin bind-pose
 * data is rotation, then translation, then scale â€” the other order flattens
 * people onto the ground.
 */
public final class NifSceneBuilder {
    public final StringBuilder flattenLog = new StringBuilder();

    private final NifFile nif;
    private final Path testdata;
    private final Predicate<String> exists;
    private final List<MeshGpu> gpus = new ArrayList<>();
    private List<MeshGpu> instanceGpus;
    private int whiteTex;
    private boolean bonesOnly;
    private boolean hasMarkers;
    boolean shared;
    /**
     * Attach GPU bone buffers on the NPC/player upload path. Creatures
     * never attach (they keep CPU skinning). The integrator wires the
     * {@code jvmmw.debug.gpuSkinning} property (default on) into this flag.
     */
    private boolean gpuSkinBonesEnabled = true;

    public NifSceneBuilder(NifFile nif, Path testdata, Predicate<String> exists) {
        this.nif = nif;
        this.testdata = testdata;
        this.exists = exists;
    }

    public NifFile nif() {
        return nif;
    }

    public SceneNode build() {
        return build(true);
    }

    public SceneNode build(boolean convertZUp) {
        return build(convertZUp, false);
    }

    public SceneNode buildBones() {
        return build(false, true);
    }

    public SceneNode build(boolean convertZUp, boolean bonesOnly) {
        this.bonesOnly = bonesOnly;
        this.hasMarkers = rootHasMrk();
        ensureWhite();
        flattenLog.setLength(0);
        SceneNode root = new SceneNode();
        root.name = "nif-root";
        if (convertZUp) {
            // Morrowind Z-up â†’ OpenGL Y-up
            root.local.setToRotation(1, 0, 0, -90);
        }
        for (int idx : nif.roots) {
            NifRecord rec = nif.get(idx);
            if (rec instanceof NiAvObject av) {
                root.addChild(buildAv(av, false, List.of()));
            }
        }
        Matrix4 id = new Matrix4();
        root.updateWorld(id);
        return root;
    }

    public boolean isSkeleton() {
        for (NifRecord rec : nif.records) {
            if (rec instanceof NiTriBasedGeom geom && geom.skin >= 0) {
                return true;
            }
        }
        return false;
    }

    /** Integrator gate for GPU bone buffers on the NPC/player path only. */
    public void setGpuSkinBonesEnabled(boolean enabled) {
        gpuSkinBonesEnabled = enabled;
    }

    public boolean gpuSkinBonesEnabled() {
        return gpuSkinBonesEnabled;
    }

    /**
     * NPC/player bodies and worn gear onto the posed bone tree
     * ({@code NpcMannequin} parts). Skinned meshes also get GPU bone
     * buffers when {@link #gpuSkinBonesEnabled} is set; the CPU bind-pose
     * skin still runs so the CPU path stays intact behind the flag.
     */
    public void copyMatchingSkinned(String filter, Map<String, Matrix4> boneWorld, SceneNode dest,
        List<MeshGpu> owned) {
        instanceGpus = owned;
        ensureWhite();
        try {
        List<NiTriBasedGeom> candidates = new ArrayList<>();
        List<NiTriShapeData> datas = new ArrayList<>();
        List<List<NiAvObject>> paths = new ArrayList<>();
        for (NifRecord rec : nif.records) {
            if (!(rec instanceof NiTriBasedGeom geom) || geom.skin < 0 || geom.skipMeshes || skipMwDrawable(geom.name)) {
                continue;
            }
            NifRecord dataRec = nif.get(geom.data);
            if (!(dataRec instanceof NiTriShapeData data) || data.vertices.length == 0
                || (data.triangles.length < 3 && linesIndices(geom, data) == null)) {
                continue;
            }
            candidates.add(geom);
            datas.add(data);
            paths.add(pathTo(geom));
        }
        boolean anyMatch = false;
        for (NiTriBasedGeom geom : candidates) {
            if (filterMatches(geom.name, filter)) {
                anyMatch = true;
                break;
            }
        }
        // Single-purpose part meshes (racial skin pieces) name their one or
        // two geometries after the file, not the bone, so no filter matches.
        // The file is that part, so copy what it has. Many-geometry meshes
        // (robes spanning several part types) keep the filter rule.
        boolean copyAll = !anyMatch && candidates.size() <= 2;
        // Bone-name fallback: mod meshes name geoms by file or by
        // abbreviated bone ("Tri Bip01 R UpperArm"), so the name
        // filter matches nothing and whole parts vanish. When no geom
        // name matches, take geoms whose skin bones match the part.
        boolean boneFallback = !anyMatch && !copyAll;
        for (int i = 0; i < candidates.size(); i++) {
            if (!copyAll && !filterMatches(candidates.get(i).name, filter)
                    && !(boneFallback && skinBonesMatch(candidates.get(i), filter))) {
                continue;
            }
            MeshInstance inst = uploadSkinned(candidates.get(i), datas.get(i), paths.get(i), boneWorld,
                gpuSkinBonesEnabled);
            SceneNode node = new SceneNode();
            node.name = candidates.get(i).name;
            node.meshes.add(inst);
            dest.addChild(node);
        }
        } finally {
            instanceGpus = null;
        }
    }

    /**
     * Creature NIF drawables onto an already-cloned bone tree. Skips names starting
     * {@code tri bip} ({@code SceneUtil::RemoveTriBipVisitor}). Creature meshes
     * never get GPU bone buffers — they keep CPU skinning; skinned NiLines that
     * were dropped now upload through it as GL_LINES.
     */
    public void copyCreatureGeometry(Map<String, Matrix4> boneWorld, SceneNode dest, SceneNode skeleton,
        List<MeshGpu> owned) {
        instanceGpus = owned;
        ensureWhite();
        try {
        for (NifRecord rec : nif.records) {
            if (!(rec instanceof NiTriBasedGeom geom) || geom.skipMeshes || skipMwDrawable(geom.name)) {
                continue;
            }
            if (startsWithIgnoreCase(geom.name, "tri bip")) {
                continue;
            }
            NifRecord dataRec = nif.get(geom.data);
            if (!(dataRec instanceof NiTriShapeData data) || data.vertices.length == 0) {
                continue;
            }
            short[] lines = linesIndices(geom, data);
            if (lines == null && data.triangles.length < 3) {
                continue;
            }
            List<NiAvObject> path = pathTo(geom);
            if (geom.skin >= 0) {
                MeshInstance inst = uploadSkinned(geom, data, path, boneWorld, false);
                SceneNode node = new SceneNode();
                node.name = geom.name;
                node.meshes.add(inst);
                dest.addChild(node);
                continue;
            }
            SceneNode host = findNamed(skeleton, rigidHostName(geom.name));
            if (host == null) {
                host = dest;
            }
            MeshGpu gpu = lines != null ? uploadLines((NifFile.LinesData) data, path) : upload(data, path);
            // Hang the piece under its bone with its own local transform, so
            // rigid bells and horns sit where the skeleton puts them instead
            // of at the actor origin (netch bell).
            SceneNode node = new SceneNode();
            node.name = geom.name;
            geom.transform.toMatrix(node.local);
            node.meshes.add(new MeshInstance(gpu));
            host.addChild(node);
        }
        } finally {
            instanceGpus = null;
        }
    }

    /** Bone a rigid creature piece hangs under: "Tri Netch_cowbody 0" rides the Netch_cowbody bone. */
    private static String rigidHostName(String geomName) {
        String key = geomName.toLowerCase(java.util.Locale.ROOT).trim();
        if (key.startsWith("tri ")) {
            key = key.substring(4).trim();
        }
        int sp = key.lastIndexOf(' ');
        if (sp > 0) {
            String tail = key.substring(sp + 1);
            boolean digits = !tail.isEmpty() && tail.chars().allMatch(Character::isDigit);
            if (digits) {
                key = key.substring(0, sp).trim();
            }
        }
        return key;
    }

    private static SceneNode findNamed(SceneNode node, String key) {
        if (!node.name.isEmpty() && node.name.toLowerCase(java.util.Locale.ROOT).equals(key)) {
            return node;
        }
        for (SceneNode child : node.children) {
            SceneNode found = findNamed(child, key);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    /** True when any skin bone of {@code geom} matches the part filter. */
    private boolean skinBonesMatch(NiTriBasedGeom geom, String filter) {
        if (!(nif.get(geom.skin) instanceof NiSkinInstance skin)) {
            return false;
        }
        for (int boneIdx : skin.bones) {
            if (nif.get(boneIdx) instanceof NiAvObject bone
                    && boneNameMatchesFilter(bone.name, filter)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Abbreviated bone-name match for the part filter: compacts both
     * sides (case, spaces, punctuation) and expands Right/Left side
     * words to the R/L bone infix. Upper Leg wears the Thigh bone.
     */
    public static boolean boneNameMatchesFilter(String boneName, String filter) {
        if (boneName == null || filter == null) {
            return false;
        }
        String bone = compactName(boneName);
        String want = compactName(filter
            .replaceAll("(?i)\\bright\\b", "r")
            .replaceAll("(?i)\\bleft\\b", "l"));
        if (want.isEmpty()) {
            return false;
        }
        if (bone.contains(want)) {
            return true;
        }
        String thigh = want.replace("upperleg", "thigh");
        return !thigh.equals(want) && bone.contains(thigh);
    }

    private static String compactName(String s) {
        StringBuilder out = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= 'a' && c <= 'z' || c >= '0' && c <= '9') {
                out.append(c);
            } else if (c >= 'A' && c <= 'Z') {
                out.append((char) (c + 32));
            }
        }
        return out.toString();
    }

    public static boolean filterMatches(String name, String filter) {
        if (startsWithIgnoreCase(name, filter)) {
            return true;
        }
        if (startsWithIgnoreCase(name, "tri ")) {
            return startsWithIgnoreCase(name.substring(4), filter);
        }
        return false;
    }

    private static boolean startsWithIgnoreCase(String name, String prefix) {
        return name.regionMatches(true, 0, prefix, 0, prefix.length());
    }

    /** Morrowind: skip CS marker tris when the nif root has extra {@code MRK}, plus baked {@code shadow} blobs. */
    private boolean skipMwDrawable(String name) {
        if (startsWithIgnoreCase(name, "shadow") || startsWithIgnoreCase(name, "tri shadow")) {
            return true;
        }
        return hasMarkers && startsWithIgnoreCase(name, "tri editormarker");
    }

    private boolean rootHasMrk() {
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

    public void dispose() {
        for (MeshGpu gpu : gpus) {
            gpu.dispose();
        }
        gpus.clear();
        whiteTex = 0;
    }

    private SceneNode buildAv(NiAvObject av, boolean skip, List<NiAvObject> ancestors) {
        SceneNode node = new SceneNode();
        node.name = av.name;
        node.recordIndex = av.recordIndex;
        av.transform.toMatrix(node.local);
        boolean skipHere = skip || av.skipMeshes || av instanceof NiNode n && n.rootCollision;
        node.skipMeshes = skipHere;
        List<NiAvObject> path = new ArrayList<>(ancestors);
        path.add(av);
        if (av instanceof NiTriBasedGeom geom && !skipHere && !bonesOnly && geom.skin < 0
            && !skipMwDrawable(geom.name)) {
            NifRecord dataRec = nif.get(geom.data);
            if (dataRec instanceof NiTriShapeData data && data.vertices.length > 0) {
                if (linesIndices(geom, data) != null) {
                    node.meshes.add(new MeshInstance(uploadLines((NifFile.LinesData) data, path)));
                } else if (data.triangles.length >= 3) {
                    MeshGpu gpu = upload(data, path);
                    attachMorphData(geom, data, gpu);
                    node.meshes.add(new MeshInstance(gpu));
                }
            }
        }
        if (av instanceof NiNode group) {
            // OpenMW components/nifosg/nifloader.cpp:535 @ f4bec41: a switch
            // node shows only its initial child; the rest stay off.
            if (av instanceof NiSwitchNode sw) {
                if (!group.children.isEmpty()) {
                    int pick = Math.max(0, Math.min(sw.initialIndex, group.children.size() - 1));
                    NifRecord rec = nif.get(group.children.get(pick));
                    if (rec instanceof NiAvObject child) {
                        node.addChild(buildAv(child, skipHere, path));
                    }
                }
            } else {
                for (int childIdx : group.children) {
                    NifRecord rec = nif.get(childIdx);
                    if (rec instanceof NiAvObject child) {
                        node.addChild(buildAv(child, skipHere, path));
                    }
                }
            }
        }
        return node;
    }

    /**
     * Retain NiMorphData on the gpu when the morpher controller's
     * first morph matches the base vertex count (nifloader.cpp:
     * 1646-1650 gate @ f4bec41; batch next23 slice 4).
     */
    private void attachMorphData(NiTriBasedGeom geom, NiTriShapeData data, MeshGpu gpu) {
        if (geom.controller < 0) {
            return;
        }
        NifRecord ctrlRec = nif.get(geom.controller);
        if (!(ctrlRec instanceof NifFile.MorpherControllerStub ctrl) || ctrl.dataIndex < 0) {
            return;
        }
        NifRecord dataRec = nif.get(ctrl.dataIndex);
        if (!(dataRec instanceof NifFile.MorphData morph) || morph.vertices.isEmpty()) {
            return;
        }
        if (morph.vertices.get(0).length != data.numVertices * 3) {
            return;
        }
        gpu.morphTargets = morph.vertices;
        gpu.morphKeyFrames = morph.keyFrames;
        gpu.morphRelative = morph.relativeTargets;
    }

    private MeshGpu upload(NiTriShapeData data, List<NiAvObject> path) {
        float[] interleaved = pack(data, data.vertices, data.normals);
        MeshGpu gpu = new MeshGpu(interleaved, data.triangles);
        trackGpu(gpu);
        flattenOnto(gpu, path, data.colors.length == data.numVertices * 4);
        return gpu;
    }

    /**
     * NiLines consumer (nifloader.cpp:1535-1543 @ f4bec41): one LINES
     * primitive set over NiLinesData.mLines, same vertex/material
     * flattening as triangles. ForwardRenderer draws mesh.primitive,
     * so the GL_LINES flag is the whole draw-side change.
     */
    private MeshGpu uploadLines(NifFile.LinesData data, List<NiAvObject> path) {
        float[] interleaved = pack(data, data.vertices, data.normals);
        MeshGpu gpu = new MeshGpu(interleaved, data.lines);
        gpu.primitive = GL20.GL_LINES;
        trackGpu(gpu);
        flattenOnto(gpu, path, data.colors.length == data.numVertices * 4);
        return gpu;
    }

    /**
     * Line indices when {@code geom} is NiLines over retained
     * NiLinesData with at least one derived pair (data.cpp:204-231
     * @ f4bec41); null keeps every triangle path byte-identical.
     * Package-private as the test seam (NifSceneBuilderFilterTest).
     */
    static short[] linesIndices(NiTriBasedGeom geom, NiTriShapeData data) {
        if (geom.lines && data instanceof NifFile.LinesData lines && lines.lines.length >= 2) {
            return lines.lines;
        }
        return null;
    }

    /**
     * Indices a skinned upload draws: the NiLines pairs for a NiLines
     * geom (see {@link #linesIndices}), else the triangle indices
     * unchanged. Package-private as the test seam
     * (NiLinesConsumerTest).
     */
    static short[] skinnedIndices(NiTriBasedGeom geom, NiTriShapeData data) {
        short[] lines = linesIndices(geom, data);
        return lines != null ? lines : data.triangles;
    }

    /**
     * Indices a skinned upload draws when the file is available:
     * NiLines pairs first (unchanged precedence), else partition
     * true connectivity when {@code NiSkinData.partition} resolves
     * and carries any, else {@code data.triangles} unchanged (same
     * array). Partition replacement follows nifloader.cpp:1482-1507
     * @ f4bec41 (the data-triangle fallback runs only without
     * partitions, :1509-1518); influences still come from
     * NiSkinData (:1613-1625) via {@link #attachSkinWeights}.
     * {@code trueTriangles}/{@code trueStrips} are already global
     * indices -- remapped through {@code vertexMap} at read
     * (NifFile.java:1225-1228, == data.cpp:506-521 @ f4bec41) and
     * consumed verbatim by CollisionMesh -- so they upload as-is,
     * never remapped a second time. True strips are plain per-strip
     * index lists drawn upstream as TRIANGLE_STRIP (:1498-1504);
     * MeshGpu holds one TRIANGLES buffer, so each strip converts
     * with the node.cpp:36-59 @ f4bec41 parity rule (as
     * CollisionMesh emitStrip). Package-private as the test seam.
     */
    static short[] skinnedIndices(NifFile file, NiTriBasedGeom geom, NiTriShapeData data) {
        short[] lines = linesIndices(geom, data);
        if (lines != null) {
            return lines;
        }
        short[] partitioned = partitionedIndices(skinPartitions(file, geom));
        return partitioned != null ? partitioned : data.triangles;
    }

    /**
     * Skin partition record for a skinned geometry, or null when
     * unpartitioned/unresolvable (upstream {@code getPartitions()}
     * null, node.cpp:289-291 @ f4bec41). Chain mirrors
     * CollisionMesh: geom.skin (NiSkinInstance) -&gt; instance.data
     * (NiSkinData) -&gt; NiSkinData.partition (SkinPartitionData);
     * a direct NiSkinData link is also accepted (synthetic
     * fixtures). Package-private as the test seam.
     */
    static NifFile.SkinPartitionData skinPartitions(NifFile file, NiTriBasedGeom geom) {
        if (file == null || geom == null || geom.skin < 0) {
            return null;
        }
        NiSkinData skinData;
        if (file.get(geom.skin) instanceof NiSkinInstance skin) {
            if (!(file.get(skin.data) instanceof NiSkinData data)) {
                return null;
            }
            skinData = data;
        } else if (file.get(geom.skin) instanceof NiSkinData data) {
            skinData = data;
        } else {
            return null;
        }
        if (skinData.partition < 0) {
            return null;
        }
        return file.get(skinData.partition) instanceof NifFile.SkinPartitionData partitions
            ? partitions : null;
    }

    /**
     * One TRIANGLES index list for partitioned connectivity: every
     * partition's complete true triangles (CollisionMesh order),
     * then each true strip triangulated (degenerates skipped,
     * winding alternates, node.cpp:36-59 @ f4bec41). Null when the
     * partitions carry no usable connectivity, keeping the
     * data-triangle fallback byte-identical.
     */
    static short[] partitionedIndices(NifFile.SkinPartitionData partitions) {
        if (partitions == null || partitions.partitions.isEmpty()) {
            return null;
        }
        List<Short> out = new ArrayList<>();
        for (NifFile.SkinPartitionData.Partition part : partitions.partitions) {
            if (part == null || part.trueTriangles == null) {
                continue;
            }
            int usable = part.trueTriangles.length - part.trueTriangles.length % 3;
            for (int i = 0; i < usable; i++) {
                out.add(part.trueTriangles[i]);
            }
        }
        for (NifFile.SkinPartitionData.Partition part : partitions.partitions) {
            if (part == null || part.trueStrips == null) {
                continue;
            }
            for (short[] strip : part.trueStrips) {
                if (strip == null || strip.length < 3) {
                    continue;
                }
                short b = strip[0];
                short c = strip[1];
                for (int i = 2; i < strip.length; i++) {
                    short a = b;
                    b = c;
                    c = strip[i];
                    if (a == b || b == c || a == c) {
                        continue;
                    }
                    out.add(a);
                    if ((i % 2) == 0) {
                        out.add(b);
                        out.add(c);
                    } else {
                        out.add(c);
                        out.add(b);
                    }
                }
            }
        }
        if (out.isEmpty()) {
            return null;
        }
        short[] indices = new short[out.size()];
        for (int i = 0; i < out.size(); i++) {
            indices[i] = out.get(i);
        }
        return indices;
    }

    /**
     * Skinned upload shared by NPC/player parts and creatures. The CPU
     * bind-pose skin always runs. {@code attachBones} is true only from
     * {@link #copyMatchingSkinned}; creature uploads pass false so their
     * meshes stay byte-identical on the CPU path. A NiLines geom uploads
     * its derived pairs as GL_LINES (nifloader.cpp:1535-1543 @ f4bec41);
     * upstream wraps the finished geometry in the rig afterwards
     * (:1604-1631), and both skin paths here are per-vertex, so only the
     * indices and primitive change. Partitioned skins upload their true
     * connectivity instead of data triangles (see the three-arg
     * {@link #skinnedIndices(NifFile, NiTriBasedGeom, NiTriShapeData)});
     * the single global palette cap is unchanged.
     */
    private MeshInstance uploadSkinned(NiTriBasedGeom geom, NiTriShapeData data, List<NiAvObject> path,
        Map<String, Matrix4> boneWorld, boolean attachBones) {
        float[] bindVerts = data.vertices.clone();
        float[] bindNorms = data.normals.length == data.numVertices * 3 ? data.normals.clone() : new float[0];
        float[] verts = bindVerts.clone();
        float[] norms = bindNorms.clone();
        int result = Skinning.apply(nif, geom, verts, norms.length == 0 ? null : norms, boneWorld);
        if (result < 0) {
            Gdx.app.error("NifSceneBuilder", "skin " + geom.name + " result=" + result);
        }
        float[] interleaved = pack(data, verts, norms);
        short[] lines = linesIndices(geom, data);
        MeshGpu gpu = new MeshGpu(interleaved, skinnedIndices(nif, geom, data), true);
        if (lines != null) {
            gpu.primitive = GL20.GL_LINES;
        }
        trackGpu(gpu);
        flattenOnto(gpu, path, data.colors.length == data.numVertices * 4);
        if (attachBones) {
            attachSkinWeights(gpu, geom, data);
            if (gpu.hasSkinBones()) {
                // GPU draws blend final bones over RAW bind verts;
                // the VBO above holds bind-skinned verts for CPU
                // ticks. Repack raw here (MeshInstance restores the
                // same form after any later CPU tick).
                int n = bindVerts.length / 3;
                boolean hasNorms = bindNorms.length == n * 3;
                for (int i = 0; i < n; i++) {
                    int o = i * MeshGpu.STRIDE_FLOATS;
                    interleaved[o] = bindVerts[i * 3];
                    interleaved[o + 1] = bindVerts[i * 3 + 1];
                    interleaved[o + 2] = bindVerts[i * 3 + 2];
                    if (hasNorms) {
                        interleaved[o + 3] = bindNorms[i * 3];
                        interleaved[o + 4] = bindNorms[i * 3 + 1];
                        interleaved[o + 5] = bindNorms[i * 3 + 2];
                    } else {
                        interleaved[o + 3] = 0f;
                        interleaved[o + 4] = 1f;
                        interleaved[o + 5] = 0f;
                    }
                }
                gpu.updateVertices(interleaved);
            }
        }
        MeshInstance inst = new MeshInstance(gpu);
        inst.skinNif = nif;
        inst.skinGeom = geom;
        inst.bindVerts = bindVerts;
        inst.bindNorms = bindNorms;
        inst.workVerts = verts;
        inst.workNorms = norms;
        inst.interleaved = interleaved;
        return inst;
    }

    /**
     * Extracts skin influences and uploads GPU bone buffers for an
     * NPC/player mesh. Extraction failure (missing skin data or bone-count
     * mismatch) and the 64-bone cap leave the mesh on the CPU path; see
     * {@link MeshGpu#setSkinBones}.
     */
    private void attachSkinWeights(MeshGpu gpu, NiTriBasedGeom geom, NiTriShapeData data) {
        SkinWeights weights = SkinWeights.extract(nif, geom, data.numVertices);
        if (weights != null) {
            gpu.setSkinBones(weights);
        }
    }

    private static float[] pack(NiTriShapeData data, float[] vertices, float[] normals) {
        int n = data.numVertices;
        boolean hasColors = data.colors.length == n * 4;
        float[] interleaved = new float[n * MeshGpu.STRIDE_FLOATS];
        for (int i = 0; i < n; i++) {
            int o = i * MeshGpu.STRIDE_FLOATS;
            interleaved[o] = vertices[i * 3];
            interleaved[o + 1] = vertices[i * 3 + 1];
            interleaved[o + 2] = vertices[i * 3 + 2];
            if (normals.length == n * 3) {
                interleaved[o + 3] = normals[i * 3];
                interleaved[o + 4] = normals[i * 3 + 1];
                interleaved[o + 5] = normals[i * 3 + 2];
            } else {
                interleaved[o + 4] = 1f;
            }
            if (data.uvs.length == n * 2) {
                interleaved[o + 6] = data.uvs[i * 2];
                interleaved[o + 7] = data.uvs[i * 2 + 1];
            }
            if (hasColors) {
                interleaved[o + 8] = data.colors[i * 4];
                interleaved[o + 9] = data.colors[i * 4 + 1];
                interleaved[o + 10] = data.colors[i * 4 + 2];
                interleaved[o + 11] = data.colors[i * 4 + 3];
            } else {
                interleaved[o + 8] = 1f;
                interleaved[o + 9] = 1f;
                interleaved[o + 10] = 1f;
                interleaved[o + 11] = 1f;
            }
        }
        return interleaved;
    }

    private void flattenOnto(MeshGpu mesh, List<NiAvObject> path, boolean hasColors) {
        NiTexturingProperty tex = null;
        NiZBufferProperty z = null;
        NiStencilProperty stencil = null;
        List<NifRecord> drawable = new ArrayList<>();
        for (NiAvObject node : path) {
            for (int idx : node.properties) {
                NifRecord p = nif.get(idx);
                if (p instanceof NiTexturingProperty t) {
                    tex = t;
                } else if (p instanceof NiZBufferProperty zz) {
                    z = zz;
                } else if (p instanceof NiStencilProperty st) {
                    stencil = st;
                } else if (p instanceof NiMaterialProperty || p instanceof NiVertexColorProperty
                    || p instanceof NiSpecularProperty || p instanceof NiAlphaProperty) {
                    drawable.add(p);
                }
            }
        }

        mesh.colorMode = hasColors ? MeshGpu.COLOR_AMB_DIFF : MeshGpu.COLOR_NONE;
        mesh.ambient[0] = mesh.ambient[1] = mesh.ambient[2] = 1f;
        mesh.diffuse[0] = mesh.diffuse[1] = mesh.diffuse[2] = 1f;
        mesh.emissive[0] = mesh.emissive[1] = mesh.emissive[2] = 0f;
        mesh.matAlpha = 1f;
        int lightingMode = NiVertexColorProperty.LIGHT_EMI_AMB_DIFF;
        for (NifRecord p : drawable) {
            if (p instanceof NiSpecularProperty) {
                // Morrowind forces specular off regardless of this flag.
            } else if (p instanceof NiMaterialProperty mat) {
                System.arraycopy(mat.ambient, 0, mesh.ambient, 0, 3);
                System.arraycopy(mat.diffuse, 0, mesh.diffuse, 0, 3);
                System.arraycopy(mat.emissive, 0, mesh.emissive, 0, 3);
                mesh.matAlpha = mat.alpha;
            } else if (p instanceof NiVertexColorProperty vc) {
                switch (vc.vertexMode) {
                    case NiVertexColorProperty.VERT_IGNORE -> mesh.colorMode = MeshGpu.COLOR_NONE;
                    case NiVertexColorProperty.VERT_EMISSIVE -> mesh.colorMode = MeshGpu.COLOR_EMISSION;
                    case NiVertexColorProperty.VERT_AMB_DIFF -> {
                        lightingMode = vc.lightingMode;
                        if (lightingMode == NiVertexColorProperty.LIGHT_EMISSIVE) {
                            mesh.colorMode = MeshGpu.COLOR_NONE;
                        } else {
                            mesh.colorMode = MeshGpu.COLOR_AMB_DIFF;
                        }
                    }
                    default -> {
                    }
                }
            } else if (p instanceof NiAlphaProperty a) {
                mesh.alphaBlend = a.blending();
                mesh.alphaTest = a.testing();
                mesh.noSorter = a.noSorter();
                mesh.blendSrc = glBlend(a.sourceBlend());
                mesh.blendDst = glBlend(a.destBlend());
                if (mesh.blendDst == GL20.GL_DST_ALPHA) {
                    mesh.blendDst = GL20.GL_ONE;
                }
                mesh.alphaFunc = a.testMode();
                if (mesh.alphaFunc < 0 || mesh.alphaFunc > 7) {
                    mesh.alphaFunc = 3;
                }
                mesh.alphaRef = a.threshold / 255f;
            }
        }
        if (lightingMode == NiVertexColorProperty.LIGHT_EMISSIVE) {
            mesh.diffuse[0] = mesh.diffuse[1] = mesh.diffuse[2] = 0f;
            mesh.ambient[0] = mesh.ambient[1] = mesh.ambient[2] = 0f;
        }
        if (!hasColors) {
            switch (mesh.colorMode) {
                case MeshGpu.COLOR_AMB_DIFF -> {
                    mesh.ambient[0] = mesh.ambient[1] = mesh.ambient[2] = 1f;
                    mesh.diffuse[0] = mesh.diffuse[1] = mesh.diffuse[2] = 1f;
                }
                case MeshGpu.COLOR_EMISSION -> {
                    mesh.emissive[0] = mesh.emissive[1] = mesh.emissive[2] = 1f;
                }
                default -> {
                }
            }
            mesh.colorMode = MeshGpu.COLOR_NONE;
        }

        if (z != null) {
            mesh.depthTest = z.depthTest();
            mesh.depthWrite = z.depthWrite();
        }
        boolean stencilBoth = stencil != null && stencil.drawMode == NiStencilProperty.DRAW_BOTH;
        boolean twoSided = mesh.alphaTest || mesh.alphaBlend;
        mesh.cull = !twoSided && !stencilBoth;

        bindTextures(mesh, tex);
        attachFlipTextures(mesh, tex);

        flattenLog.append(path.get(path.size() - 1).name)
            .append(" colorMode=").append(mesh.colorMode)
            .append(" hasVCol=").append(hasColors)
            .append(" dark=").append(mesh.useDark)
            .append(" detail=").append(mesh.useDetail)
            .append(" glow=").append(mesh.useGlow)
            .append(" blend=").append(mesh.alphaBlend)
            .append(" test=").append(mesh.alphaTest)
            .append(" func=").append(mesh.alphaFunc)
            .append('\n');
    }

    private void bindTextures(MeshGpu mesh, NiTexturingProperty tex) {
        mesh.baseTex = whiteTex;
        mesh.darkTex = whiteTex;
        mesh.detailTex = whiteTex;
        mesh.glowTex = whiteTex;
        mesh.textureId = whiteTex;
        if (tex == null) {
            return;
        }
        for (int i = 0; i < tex.textures.size(); i++) {
            NiTexturingProperty.TextureSlot slot = tex.textures.get(i);
            if (!slot.enabled) {
                continue;
            }
            // Stages 3, 5, and 6 are unused. Anything else is not a base, dark, detail, or glow map.
            if (i == 3 || i == 5 || i == 6 || (i != 0 && i != 1 && i != 2 && i != 4)) {
                continue;
            }
            int id = resolveSource(slot);
            int wrapS = wrapGl(slot.wrapS());
            int wrapT = wrapGl(slot.wrapT());
            switch (i) {
                case 0 -> {
                    mesh.baseTex = id;
                    mesh.textureId = id;
                    mesh.baseWrapS = wrapS;
                    mesh.baseWrapT = wrapT;
                }
                case 1 -> {
                    mesh.darkTex = id;
                    mesh.darkWrapS = wrapS;
                    mesh.darkWrapT = wrapT;
                    mesh.useDark = true;
                }
                case 2 -> {
                    mesh.detailTex = id;
                    mesh.detailWrapS = wrapS;
                    mesh.detailWrapT = wrapT;
                    mesh.useDetail = true;
                }
                case 4 -> {
                    mesh.glowTex = id;
                    mesh.glowWrapS = wrapS;
                    mesh.glowWrapT = wrapT;
                    mesh.useGlow = true;
                }
                default -> {
                }
            }
        }
    }

    private int resolveSource(NiTexturingProperty.TextureSlot slot) {
        NifRecord src = nif.get(slot.source);
        if (src instanceof NiSourceTexture st) {
            return resolveSourceTexture(st);
        }
        return whiteTex;
    }

    private int resolveSourceTexture(NiSourceTexture st) {
        if (!st.file.isEmpty()) {
            String vfs = TexturePaths.correctTexturePath(st.file, exists);
            int tex = GpuCache.texture(vfs);
            if (tex != 0) {
                return tex;
            }
        }
        // Embedded pixel data (upstream getTextureImage ->
        // handleInternalTexture, nifloader.cpp:574-575,1919 @ f4bec41).
        // The parser only sets pixelData for internal sources, so
        // external textures keep the prior white fallback above.
        if (st.pixelData >= 0) {
            int tex = embeddedTexture(st);
            if (tex != 0) {
                return tex;
            }
        }
        return whiteTex;
    }

    /**
     * NiFlipController consumer attach (nifloader.cpp:1119-1169 @
     * f4bec41): resolve the texturing property's active flip
     * controller and its source textures onto the gpu. Empty sources
     * are skipped upstream (:1152-1155); wrap modes come from the
     * diffuse slot (:1139-1148), which our per-bind baseWrapS/T
     * already reproduce. Fewer than two source records keeps the
     * bind-time diffuse texture (absent/single-source identity).
     * The texture slot the file names is ignored upstream (the
     * FlipController constructor forces diffuse,
     * nifosg/controller.cpp:548-552), so the swap only ever drives
     * baseTex here too.
     */
    private void attachFlipTextures(MeshGpu mesh, NiTexturingProperty tex) {
        NifFile.FlipControllerStub flip = flipControllerFor(nif, tex);
        if (flip == null) {
            return;
        }
        int[] ids = new int[flip.sources.size()];
        int count = 0;
        for (int idx : flip.sources) {
            if (nif.get(idx) instanceof NiSourceTexture st) {
                ids[count++] = resolveSourceTexture(st);
            }
        }
        if (count < 2) {
            return;
        }
        mesh.flip = flip;
        mesh.flipTex = count == ids.length ? ids : java.util.Arrays.copyOf(ids, count);
        // No NiFloatInterpolator record type exists locally and the
        // link is absent at VER_MW, so the delta==0 branch always
        // sees upstream's empty interpolator (default 0) today.
        mesh.flipInterp = null;
    }

    /**
     * The flip controller a texturing property swaps with, or null
     * (prior behavior). Walks the property's controller chain
     * (nifloader.cpp:1122 @ f4bec41) through retained flip {@code
     * next} links, skipping inactive controllers (:1124-1125) and
     * controllers with fewer than two source records. When several
     * qualify, the last in chain order wins, matching composite
     * updater apply order. Package-private as the test seam.
     */
    static NifFile.FlipControllerStub flipControllerFor(NifFile file, NiTexturingProperty tex) {
        if (file == null || tex == null) {
            return null;
        }
        NifFile.FlipControllerStub chosen = null;
        int guard = file.records.size() + 1;
        int idx = tex.controller;
        while (idx >= 0 && guard-- > 0) {
            NifRecord rec = file.get(idx);
            if (!(rec instanceof NifFile.FlipControllerStub flip)) {
                break;
            }
            if (flip.isActive() && sourceTextureCount(file, flip) >= 2) {
                chosen = flip;
            }
            idx = flip.next;
        }
        return chosen;
    }

    private static int sourceTextureCount(NifFile file, NifFile.FlipControllerStub flip) {
        int count = 0;
        for (int idx : flip.sources) {
            if (file.get(idx) instanceof NiSourceTexture) {
                count++;
            }
        }
        return count;
    }

    /**
     * Uploads the embedded NiPixelData behind a source texture through
     * {@link PixelDataImage}; 0 (the white fallback) when the record is
     * missing or the table is invalid.
     */
    private int embeddedTexture(NiSourceTexture st) {
        if (!(nif.get(st.pixelData) instanceof NifFile.PixelData pixel)) {
            return 0;
        }
        NifFile.PaletteData palette = nif.get(pixel.palette) instanceof NifFile.PaletteData p ? p : null;
        PixelDataImage.Image decoded = PixelDataImage.decode(pixel, palette);
        if (decoded == null) {
            return 0;
        }
        List<ByteBuffer> levels = new ArrayList<>(decoded.levels.size());
        for (byte[] level : decoded.levels) {
            ByteBuffer buf = ByteBuffer.allocateDirect(level.length);
            buf.put(level);
            buf.flip();
            levels.add(buf);
        }
        DdsImage image = new DdsImage(decoded.width, decoded.height, decoded.levels.size(),
            decoded.compressed, decoded.format, decoded.bpp, 0, 0, 0, 0, levels);
        String key = "nif-embedded:" + System.identityHashCode(nif) + ":" + st.pixelData;
        return GpuCache.textureImage(key, image);
    }

    private void trackGpu(MeshGpu gpu) {
        if (instanceGpus != null) {
            instanceGpus.add(gpu);
        } else {
            gpus.add(gpu);
        }
    }

    private static int wrapGl(boolean wrap) {
        return wrap ? GL20.GL_REPEAT : GL20.GL_CLAMP_TO_EDGE;
    }

    private static int glBlend(int mode) {
        return switch (mode) {
            case 0 -> GL20.GL_ONE;
            case 1 -> GL20.GL_ZERO;
            case 2 -> GL20.GL_SRC_COLOR;
            case 3 -> GL20.GL_ONE_MINUS_SRC_COLOR;
            case 4 -> GL20.GL_DST_COLOR;
            case 5 -> GL20.GL_ONE_MINUS_DST_COLOR;
            case 6 -> GL20.GL_SRC_ALPHA;
            case 7 -> GL20.GL_ONE_MINUS_SRC_ALPHA;
            case 8 -> GL20.GL_DST_ALPHA;
            case 9 -> GL20.GL_ONE_MINUS_DST_ALPHA;
            case 10 -> GL20.GL_SRC_ALPHA_SATURATE;
            default -> GL20.GL_SRC_ALPHA;
        };
    }

    private List<NiAvObject> pathTo(NiAvObject target) {
        List<NiAvObject> path = new ArrayList<>();
        for (int idx : nif.roots) {
            if (walkPath(idx, target, path)) {
                return path;
            }
        }
        path.add(target);
        return path;
    }

    private boolean walkPath(int idx, NiAvObject target, List<NiAvObject> path) {
        NifRecord rec = nif.get(idx);
        if (!(rec instanceof NiAvObject av)) {
            return false;
        }
        path.add(av);
        if (av == target) {
            return true;
        }
        if (av instanceof NiNode node) {
            for (int child : node.children) {
                if (walkPath(child, target, path)) {
                    return true;
                }
            }
        }
        path.remove(path.size() - 1);
        return false;
    }

    /**
     * Ancestor chain of {@code node} within {@code records}, nearest
     * parent first, derived from NiNode children links. This is the
     * same hierarchy {@link #walkPath} descends from the roots,
     * recovered here from the bare record list because particle
     * bind ({@code NifParticleRules.bind}) carries no NifFile shell
     * or root set; upstream StateSet inheritance follows this chain
     * (applyNodeProperties runs on every ancestor,
     * nifloader.cpp:788 @ f4bec41). Fail-open: a node absent from
     * the list yields an empty chain, dangling child links are
     * skipped, and a link cycle stops the walk. Package-private as
     * the test seam (ParticleAncestorTextureTest).
     */
    static List<NiAvObject> ancestorChain(List<NifRecord> records, NiAvObject node) {
        List<NiAvObject> chain = new ArrayList<>();
        if (records == null || node == null) {
            return chain;
        }
        int start = records.indexOf(node);
        if (start < 0) {
            return chain;
        }
        // Child record index -> parent NiNode record index. Parsed
        // files link each node once (upstream mParent); on a shared
        // child the first link in record order wins, deterministically.
        Map<Integer, Integer> parent = new HashMap<>();
        for (int i = 0; i < records.size(); i++) {
            if (records.get(i) instanceof NiNode group) {
                for (int child : group.children) {
                    parent.putIfAbsent(child, i);
                }
            }
        }
        java.util.Set<Integer> seen = new HashSet<>();
        seen.add(start);
        int idx = start;
        Integer up;
        while ((up = parent.get(idx)) != null && seen.add(up)) {
            if (!(records.get(up) instanceof NiAvObject av)) {
                break;
            }
            chain.add(av);
            idx = up;
        }
        return chain;
    }

    private void ensureWhite() {
        whiteTex = GpuCache.whiteId();
    }
}
